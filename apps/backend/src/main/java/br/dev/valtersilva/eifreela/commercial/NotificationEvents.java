package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.shared.WebUrl;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class NotificationEvents {
    private static final String FIELDS = """
        select n.id,n.kind,n.opportunity_id,n.application_id,n.proposal_id,n.detail,n.created_at,n.read_at,
               n.telegram_state,n.attempts,n.error_code,o.title,o.category,o.original_url,src.code as source_code,
               src.name as source_name,o.budget_min,o.budget_max,o.currency,o.proposal_count,
               case when m.stale then null else m.score end as score,
               case when m.stale then null else m.coverage end as coverage,
               case when m.stale then null else (a.result#>>'{matching,requirementKnowledge}')::integer end as knowledge,
               case when m.stale then null else a.result#>>'{matching,related,0,name}' end as reference,
               case when m.stale then null else jsonb_array_length(a.result#>'{matching,blockers}') end as blockers,
               case when m.stale then null else jsonb_array_length(a.result#>'{matching,pending}') end as pending_requirements,
               case when m.stale then 'STALE' else a.mode end as analysis,
               (select p.status from proposals p where p.opportunity_id=o.id order by p.updated_at desc,p.id limit 1) as proposal_state
        from commercial_notifications n join opportunities o on o.id=n.opportunity_id
        join sources src on src.id=o.source_id left join latest_matching m on m.opportunity_id=o.id
        left join intelligence_analyses a on a.id=m.id
        """;
    private final JdbcTemplate jdbc;

    NotificationEvents(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    void add(String identity, Kind kind, UUID opportunity, UUID application, UUID proposal, String detail) {
        jdbc.update("""
            insert into commercial_notifications (fingerprint,kind,opportunity_id,application_id,proposal_id,detail)
            values (?, ?, ?, ?, ?, ?) on conflict (fingerprint) do nothing
            """, identity, kind.name(), opportunity, application, proposal, detail);
    }

    List<Entry> list(boolean unread, int page) {
        return jdbc.query(FIELDS + " where (not ? or n.read_at is null) order by n.created_at desc,n.id desc limit 31 offset ?",
            this::map, unread, CommercialData.offset(page,30));
    }

    void read(UUID id) {
        if (jdbc.update("update commercial_notifications set read_at=coalesce(read_at,clock_timestamp()) where id=?", id) == 0) {
            throw CommercialData.error(HttpStatus.NOT_FOUND, "notification_not_found", "Notificação não encontrada.");
        }
    }

    List<Entry> pending() {
        return jdbc.query(FIELDS + """
            where n.telegram_state in ('PENDING','RETRY') and n.next_attempt<=clock_timestamp()
            order by n.next_attempt,n.id limit 40 for update of n skip locked
            """, this::map);
    }

    private Entry map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        String link = shareableLink(rs.getString("original_url"));
        return new Entry(rs.getObject("id",UUID.class),Kind.valueOf(rs.getString("kind")),
            rs.getObject("opportunity_id",UUID.class),rs.getObject("application_id",UUID.class),rs.getObject("proposal_id",UUID.class),
            rs.getString("detail"), CommercialData.instant(rs,"created_at"), CommercialData.instant(rs,"read_at"),
            rs.getString("telegram_state"),rs.getInt("attempts"),rs.getString("error_code"),rs.getString("title"),
            rs.getString("source_code"),rs.getString("source_name"),rs.getString("category"),link,
            rs.getBigDecimal("budget_min"),rs.getBigDecimal("budget_max"),rs.getString("currency"),
            rs.getObject("proposal_count", Integer.class),rs.getObject("score",Integer.class),rs.getObject("coverage",Integer.class),
            rs.getObject("knowledge",Integer.class),rs.getString("reference"),rs.getObject("blockers",Integer.class),
            rs.getObject("pending_requirements",Integer.class),rs.getString("analysis"),rs.getString("proposal_state"));
    }

    static String shareableLink(String original) {
        if (original == null) return null;
        try {
            String normalized = WebUrl.normalize(original, null);
            var uri = java.net.URI.create(normalized);
            String host = uri.getHost().replaceFirst("\\.+$", "");
            if (!host.contains(".") || host.matches("[0-9.]+") || host.endsWith(".localhost")
                || host.endsWith(".local") || host.endsWith(".localdomain")) return null;
            if (sensitiveParameters(uri.getRawQuery()) || sensitiveParameters(uri.getRawFragment())) return null;
            return normalized;
        } catch (IllegalArgumentException | br.dev.valtersilva.eifreela.shared.ApiException ex) {
            return null;
        }
    }

    private static boolean sensitiveParameters(String value) {
        if (value == null) return false;
        String decoded = java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8);
        return java.util.regex.Pattern.compile(
            "(?i)(?:^|[?&;])(?:token|key|password|auth|session|email|access[_-]token|api[_-]key|session[_-]key|signature|sig)=")
            .matcher(decoded).find();
    }

    enum Kind {
        RELEVANT("Oportunidade relevante"), REVIEW("Revisão pendente"), UPDATED("Oportunidade acompanhada atualizada"),
        PROPOSAL("Proposta preparada"), NEGOTIATION("Negociação pendente"), REMINDER("Lembrete comercial"), SUMMARY("Resumo autorizado");
        final String label;
        Kind(String label) { this.label = label; }
    }

    record Entry(UUID id, Kind kind, UUID opportunityId, UUID applicationId, UUID proposalId, String detail,
                 Instant createdAt, Instant readAt, String telegramState, int attempts, String errorCode,
                 String title, String sourceCode, String source, String category, String originalUrl,
                 BigDecimal budgetMin, BigDecimal budgetMax, String currency, Integer competition, Integer score,
                 Integer coverage, Integer knowledge, String reference, Integer blockers, Integer pending, String analysis,
                 String proposalState) {}
}
