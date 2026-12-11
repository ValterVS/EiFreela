package br.dev.valtersilva.eifreela.intelligence;

import static br.dev.valtersilva.eifreela.intelligence.IntelligenceSettings.problem;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
class Analyses {
    private final JdbcTemplate jdbc;
    private final IntelligenceSettings json;
    private final AiOperations ai;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    Analyses(JdbcTemplate jdbc, IntelligenceSettings json, AiOperations ai,
             org.springframework.transaction.support.TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.json = json;
        this.ai = ai;
        this.tx = tx;
    }

    Context context(UUID id) {
        return jdbc.query("""
            select s.id as snapshot_id, s.state::text as snapshot, o.archived, src.code as source_code,
                   p.revision as profile_revision, p.data::text as profile, cfg.criteria_revision, cfg.portfolio_revision,
                   cfg.data::text as settings,
                   (select jsonb_agg(jsonb_build_object('id', item.id, 'data', item.data) order by item.id)::text
                    from portfolio_projects item) as projects
            from opportunities o join sources src on src.id = o.source_id
            join lateral (select id, state from opportunity_snapshots where opportunity_id = o.id
                          order by observed_at desc, id desc limit 1) s on true
            cross join professional_profile p cross join intelligence_settings cfg where o.id = ?
            """, (rs, row) -> new Context(id, rs.getObject("snapshot_id", UUID.class), json.tree(rs.getString("snapshot")),
                rs.getBoolean("archived"), rs.getString("source_code"), rs.getLong("profile_revision"),
                json.tree(rs.getString("profile")), rs.getLong("criteria_revision"), rs.getLong("portfolio_revision"),
                json.fromTree(json.tree(rs.getString("settings")), IntelligenceSettings.Settings.class),
                projects(json.tree(rs.getString("projects")))), id)
            .stream().findFirst().orElseThrow(() -> problem(HttpStatus.NOT_FOUND, "opportunity_not_found", "Oportunidade não encontrada."));
    }

    private static List<Matching.Project> projects(JsonNode nodes) {
        var projects = new ArrayList<Matching.Project>();
        if (nodes != null) for (JsonNode row : nodes) {
            JsonNode data = row.path("data");
            projects.add(new Matching.Project(UUID.fromString(row.path("id").asText()), data.path("name").asText(),
                data.path("summary").asText(), Matching.strings(data.path("technologies")), text(data, "status"),
                text(data, "implementedFeatures"), text(data, "evidence")));
        }
        return projects;
    }

    Workspace view(UUID id) {
        Context context = context(id);
        var latest = jdbc.query("""
            select a.id, a.created_at, a.snapshot_id, a.mode, a.algorithm, a.result::text, a.adjustment::text, m.stale
            from latest_matching m join intelligence_analyses a on a.id = m.id where m.opportunity_id = ?
            """, (rs, row) -> new Saved(rs.getObject("id", UUID.class), rs.getObject("snapshot_id", UUID.class),
                rs.getTimestamp("created_at").toInstant(), rs.getString("mode"), rs.getString("algorithm"),
                json.fromTree(json.tree(rs.getString("result")), Output.class),
                rs.getString("adjustment") == null ? null : json.fromTree(json.tree(rs.getString("adjustment")), Adjustment.class),
                rs.getBoolean("stale")), id).stream().findFirst().orElse(null);
        return new Workspace(context.snapshotId(), latest,
            latest == null ? null : commercial(latest.output(), latest.adjustment()), ai.available("EXTRACTION"), ai.available("PROPOSAL"));
    }

    Workspace run(UUID id, Run request) { return run(id,request,false); }

    Workspace run(UUID id, Run request, boolean scheduled) {
        Context context = context(id);
        if (request.snapshotId() != null && !request.snapshotId().equals(context.snapshotId())) throw stale();
        Extraction.Result extraction = Extraction.local();
        String mode = "LOCAL";
        String fingerprint = AiOperations.digest(json.write(List.of(context.identity(), Matching.VERSION, mode)));
        if (request.useAi()) {
            if (!request.authorized() || !context.snapshotId().equals(request.snapshotId())) {
                throw problem(HttpStatus.BAD_REQUEST, "ai_consent", "Confirme a autorização para o trecho da versão atual.");
            }
            String excerpt = Extraction.authorizedExcerpt(context.original(), request.excerpt());
            var plan = ai.plan("EXTRACTION", "extraction_v1", Extraction.INSTRUCTIONS, Map.of("excerpt", excerpt),
                Extraction.schema(json), List.of(context.id(), context.snapshotId(), context.profileRevision()));
            fingerprint = AiOperations.digest("analysis:" + plan.key() + ":" + Matching.VERSION);
            var completed = ai.run(plan, response -> Extraction.validate(response, excerpt, json));
            extraction = Extraction.validate(completed.document(), excerpt, json);
            mode = "AI";
        }
        var matching = Matching.evaluate(context.original(), text(context.data(), "category"), context.profile(),
            context.projects(), context.settings().weights(), extraction);
        var output = new Output(extraction, matching, Matching.money(context.profile().path("hourlyRate")),
            Matching.money(context.profile().path("minimumBudget")), integer(context.profile(), "weeklyHours"),
            Matching.money(context.data().path("budgetMin")), Matching.money(context.data().path("budgetMax")),
            text(context.data(), "currency"), integer(context.data(), "proposalCount"));
        String cacheKey = fingerprint;
        String analysisMode = mode;
        return tx.execute(transaction -> {
            jdbc.query("select id from opportunities where id=? for update", rs -> null, id);
            if (!context.identity().equals(context(id).identity())) throw stale();
            if (scheduled) {
                Workspace latest = view(id);
                if (latest.latest() != null && !latest.latest().stale()) return latest;
            }
            jdbc.update("""
            insert into intelligence_analyses (id, opportunity_id, snapshot_id, profile_revision, portfolio_revision,
                criteria_revision, fingerprint, mode, algorithm, score, coverage, result)
            values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
            on conflict (fingerprint) do update set selected_at = clock_timestamp()
            """, UUID.randomUUID(), id, context.snapshotId(), context.profileRevision(), context.portfolioRevision(),
            context.criteriaRevision(), cacheKey, analysisMode, Matching.VERSION, matching.score(), matching.coverage(), json.write(output));
            return view(id);
        });
    }

    Workspace adjust(UUID id, UUID analysis, Adjustment input) {
        if (!Extraction.range(input.minHours(), input.maxHours(), 2000)
            || !Extraction.range(input.minDays(), input.maxDays(), 730)) {
            throw problem(HttpStatus.BAD_REQUEST, "invalid_estimate", "Informe faixas completas com mínimo menor ou igual ao máximo.");
        }
        int changed = jdbc.update("""
            update intelligence_analyses set adjustment = ?::jsonb where id = ? and opportunity_id = ?
                and exists (select 1 from latest_matching where id = ? and not stale)
            """, json.write(input), analysis, id, analysis);
        if (changed != 1) throw stale();
        return view(id);
    }

    List<History> history(UUID id) {
        context(id);
        return jdbc.query("""
            select id, snapshot_id, mode, algorithm, score, coverage, created_at
            from intelligence_analyses where opportunity_id = ? order by created_at desc, id desc limit 30
            """, (rs, row) -> new History(rs.getObject("id", UUID.class), rs.getObject("snapshot_id", UUID.class),
                rs.getString("mode"), rs.getString("algorithm"), rs.getObject("score", Integer.class),
                rs.getInt("coverage"), rs.getTimestamp("created_at").toInstant()), id);
    }

    private static Commercial commercial(Output output, Adjustment adjustment) {
        Extraction.Estimate guess = output.extraction().estimate();
        Integer lowHours = adjustment != null && adjustment.minHours() != null ? adjustment.minHours() : guess == null ? null : guess.minHours();
        Integer highHours = adjustment != null && adjustment.maxHours() != null ? adjustment.maxHours() : guess == null ? null : guess.maxHours();
        Integer lowDays = adjustment != null && adjustment.minDays() != null ? adjustment.minDays() : guess == null ? null : guess.minDays();
        Integer highDays = adjustment != null && adjustment.maxDays() != null ? adjustment.maxDays() : guess == null ? null : guess.maxDays();
        if (lowDays == null && lowHours != null && output.weeklyHours() != null && output.weeklyHours() > 0) {
            lowDays = (lowHours * 7 + output.weeklyHours() - 1) / output.weeklyHours();
            highDays = (highHours * 7 + output.weeklyHours() - 1) / output.weeklyHours();
        }
        BigDecimal min = Matching.amount(output.hourlyRate(), output.minimumBudget(), lowHours);
        BigDecimal max = Matching.amount(output.hourlyRate(), output.minimumBudget(), highHours);
        String attraction = output.announcedMax() == null || output.minimumBudget() == null || !"BRL".equals(output.announcedCurrency())
            ? "Não avaliável com os valores conhecidos." : output.announcedMax().compareTo(output.minimumBudget()) < 0
            ? "O teto anunciado está abaixo do mínimo do perfil." : "O teto anunciado alcança o mínimo do perfil.";
        return new Commercial(lowHours, highHours, lowDays, highDays, min, max,
            adjustment == null ? null : adjustment.offerValue(), adjustment == null ? null : adjustment.offerDays(),
            guess == null ? null : guess.complexity(), guess == null ? null : guess.externalMin(), guess == null ? null : guess.externalMax(),
            guess == null ? null : guess.externalCurrency(), attraction, lowHours == null
                ? "Esclareça escopo, entregáveis e critérios de aceite antes de estimar esforço." : "Revise o escopo antes de confirmar valor e prazo.");
    }

    private static Integer integer(JsonNode data, String key) { return data.path(key).isInt() ? data.path(key).asInt() : null; }
    static String text(JsonNode data, String key) { return data.path(key).isTextual() ? data.path(key).asText() : null; }
    static RuntimeException stale() { return problem(HttpStatus.CONFLICT, "stale_analysis", "A oportunidade, o perfil ou os critérios mudaram. Refaça a análise."); }

    record Context(UUID id, UUID snapshotId, JsonNode snapshot, boolean archived, String sourceCode,
                   long profileRevision, JsonNode profile, long criteriaRevision, long portfolioRevision,
                   IntelligenceSettings.Settings settings, List<Matching.Project> projects) {
        JsonNode data() { return snapshot.path("data"); }
        String original() { return data().path("title").asText() + "\n" + data().path("description").asText(); }
        List<Object> identity() { return List.of(id, snapshotId, profileRevision, criteriaRevision, portfolioRevision); }
    }
    record Run(boolean useAi, boolean authorized, UUID snapshotId, @Size(max = 12_000) String excerpt, boolean allowAutomaticDraft) {}
    record Adjustment(@Min(1) @Max(2000) Integer minHours, @Min(1) @Max(2000) Integer maxHours,
                      @Min(1) @Max(730) Integer minDays, @Min(1) @Max(730) Integer maxDays,
                      @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal offerValue, @Min(1) @Max(730) Integer offerDays) {}
    record Output(Extraction.Result extraction, Matching.Result matching, BigDecimal hourlyRate, BigDecimal minimumBudget,
                  Integer weeklyHours, BigDecimal announcedMin, BigDecimal announcedMax, String announcedCurrency, Integer competition) {}
    record Commercial(Integer minHours, Integer maxHours, Integer minDays, Integer maxDays, BigDecimal suggestedMin,
                      BigDecimal suggestedMax, BigDecimal offerValue, Integer offerDays, Extraction.Complexity complexity,
                      BigDecimal externalMin, BigDecimal externalMax, String externalCurrency, String attractiveness, String nextStep) {}
    record Saved(UUID id, UUID snapshotId, Instant createdAt, String mode, String algorithm, Output output, Adjustment adjustment, boolean stale) {}
    record Workspace(UUID snapshotId, Saved latest, Commercial commercial, boolean extractionAvailable, boolean proposalsAvailable) {}
    record History(UUID id, UUID snapshotId, String mode, String algorithm, Integer score, int coverage, Instant createdAt) {}
}
