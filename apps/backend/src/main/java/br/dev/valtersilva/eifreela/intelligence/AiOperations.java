package br.dev.valtersilva.eifreela.intelligence;

import static br.dev.valtersilva.eifreela.intelligence.IntelligenceSettings.problem;

import br.dev.valtersilva.eifreela.shared.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class AiOperations {
    private final AiProvider provider;
    private final AiConfiguration config;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final IntelligenceSettings json;
    private final Clock clock;

    AiOperations(AiProvider provider, AiConfiguration config, JdbcTemplate jdbc, TransactionTemplate tx,
                 IntelligenceSettings json, Clock clock) {
        this.provider = provider;
        this.config = config;
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
    }

    boolean available(String operation) {
        return provider.available() && !config.model(operation).isBlank();
    }

    RequestPlan plan(String operation, String version, String instructions, Object data, JsonNode schema, Object identity) {
        String model = config.model(operation);
        var request = new AiProvider.Request(model, version, instructions, json.write(data), schema, config.outputLimit());
        String key = digest(json.write(List.of(identity, OpenAiResponses.body(request))));
        return new RequestPlan(key, operation, request);
    }

    Completed run(RequestPlan plan, Consumer<JsonNode> validate) {
        if (!available(plan.operation())) {
            throw problem(HttpStatus.SERVICE_UNAVAILABLE, "ai_not_configured", "Configure a chave e o modelo no backend para usar IA.");
        }
        BigDecimal inputPrice = config.price(plan.operation(), true);
        BigDecimal outputPrice = config.price(plan.operation(), false);
        int reservation = json.write(OpenAiResponses.body(plan.request())).getBytes(StandardCharsets.UTF_8).length
            + 512 + plan.request().maxOutputTokens();
        Ticket ticket = tx.execute(status -> reserve(plan, reservation));
        if (ticket.cached() != null) return new Completed(ticket.id(), ticket.cached());
        AiProvider.Result response = null;
        JsonNode result = null;
        String failure = null;
        try {
            response = provider.respond(plan.request());
            validate.accept(response.document());
            result = response.document();
        } catch (ApiException ex) {
            failure = ex.code();
            throw ex;
        } catch (RuntimeException ex) {
            failure = "provider_unavailable";
            throw problem(HttpStatus.BAD_GATEWAY, failure, "A operação de IA não pôde ser concluída.");
        } finally {
            Integer input = response == null ? null : response.inputTokens();
            Integer output = response == null ? null : response.outputTokens();
            BigDecimal cost = inputPrice == null || outputPrice == null || input == null || output == null ? null
                : inputPrice.multiply(BigDecimal.valueOf(input)).add(outputPrice.multiply(BigDecimal.valueOf(output))).movePointLeft(6);
            jdbc.update("""
                update ai_operations set status = ?, finished_at = ?, input_tokens = ?, output_tokens = ?,
                    estimated_cost = ?, error_code = ?, result = ?::jsonb where id = ? and status = 'RUNNING'
                """, failure == null ? "SUCCEEDED" : "FAILED", timestamp(clock.instant()), input, output, cost,
                failure, result == null ? null : json.write(result), ticket.id());
        }
        return new Completed(ticket.id(), result);
    }

    private Ticket reserve(RequestPlan plan, int requested) {
        Instant now = clock.instant();
        jdbc.query("select pg_advisory_xact_lock(675187301)", rs -> null);
        jdbc.update("""
            update ai_operations set status = 'FAILED', error_code = 'operation_expired', finished_at = ?
            where status = 'RUNNING' and expires_at <= ?
            """, timestamp(now), timestamp(now));
        var matches = jdbc.query("""
            select id, status, result from ai_operations where fingerprint = ? and status in ('RUNNING','SUCCEEDED')
            """, (rs, row) -> new Ticket(rs.getObject("id", UUID.class), json.tree(rs.getString("result"))), plan.key());
        if (!matches.isEmpty()) {
            var found = matches.getFirst();
            if (found.cached() != null) return found;
            throw problem(HttpStatus.CONFLICT, "operation_running", "Já existe uma operação equivalente em andamento.");
        }
        long day = usedSince(now.truncatedTo(ChronoUnit.DAYS));
        long month = usedSince(now.atOffset(ZoneOffset.UTC).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS).toInstant());
        if (requested > config.operationLimit() || day + requested > config.dailyLimit() || month + requested > config.monthlyLimit()) {
            throw problem(HttpStatus.TOO_MANY_REQUESTS, "ai_limit", "O limite de tokens por operação, dia ou mês foi atingido.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
            insert into ai_operations (id, fingerprint, operation, model, status, started_at, expires_at, reserved_tokens)
            values (?, ?, ?, ?, 'RUNNING', ?, ?, ?)
            """, id, plan.key(), plan.operation(), plan.request().model(), timestamp(now),
            timestamp(now.plus(config.timeout().multipliedBy(2)).plusSeconds(20)), requested);
        return new Ticket(id, null);
    }

    private long usedSince(Instant start) {
        return jdbc.queryForObject("""
            select coalesce(sum(case when input_tokens is not null and output_tokens is not null
                then input_tokens::bigint + output_tokens else reserved_tokens end), 0)
            from ai_operations where started_at >= ?
            """, Long.class, timestamp(start));
    }

    Usage usage() {
        Instant now = clock.instant();
        return new Usage(available("EXTRACTION"), available("PROPOSAL"), config.model("EXTRACTION"), config.model("PROPOSAL"),
            config.operationLimit(), config.dailyLimit(), config.monthlyLimit(), usedSince(now.truncatedTo(ChronoUnit.DAYS)),
            usedSince(now.atOffset(ZoneOffset.UTC).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS).toInstant()),
            jdbc.query("""
                select id, operation, model, case when status = 'RUNNING' and expires_at <= now() then 'FAILED' else status end as state,
                       started_at, input_tokens, output_tokens, estimated_cost,
                       case when status = 'RUNNING' and expires_at <= now() then 'operation_expired' else error_code end as error_code
                from ai_operations order by started_at desc, id limit 20
                """, (rs, row) -> new Event(rs.getObject("id", UUID.class), rs.getString("operation"), rs.getString("model"),
                    rs.getString("state"), rs.getTimestamp("started_at").toInstant(), rs.getObject("input_tokens", Integer.class),
                    rs.getObject("output_tokens", Integer.class), rs.getBigDecimal("estimated_cost"), rs.getString("error_code"))));
    }

    static java.sql.Timestamp timestamp(Instant time) { return java.sql.Timestamp.from(time); }

    static String digest(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 unavailable"); }
    }

    record RequestPlan(String key, String operation, AiProvider.Request request) {}
    record Completed(UUID id, JsonNode document) {}
    private record Ticket(UUID id, JsonNode cached) {}
    record Event(UUID id, String operation, String model, String status, Instant startedAt, Integer inputTokens, Integer outputTokens,
                 BigDecimal estimatedCost, String errorCode) {}
    record Usage(boolean extractionAvailable, boolean proposalsAvailable, String extractionModel, String proposalModel,
                 int operationLimit, int dailyLimit, int monthlyLimit, long dailyUsed, long monthlyUsed, List<Event> recent) {}
}
