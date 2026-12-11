package br.dev.valtersilva.eifreela.commercial;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class NotificationSettings {
    private final JdbcTemplate jdbc;
    private final CommercialData json;

    NotificationSettings(JdbcTemplate jdbc, CommercialData json) { this.jdbc = jdbc; this.json = json; }

    View get() {
        return read("");
    }

    View lockForDelivery() {
        return read(" for share");
    }

    private View read(String lock) {
        return jdbc.queryForObject("select revision, data::text from commercial_settings where id = 1" + lock,
            (rs, row) -> new View(rs.getLong("revision"), json.read(rs.getString("data"), Data.class)));
    }

    @Transactional
    public View update(Update update) {
        var data = update.data();
        try { ZoneId.of(data.zone()); }
        catch (java.time.DateTimeException ex) {
            throw CommercialData.error(HttpStatus.BAD_REQUEST, "invalid_zone", "Informe um fuso horário IANA válido.");
        }
        var current = get();
        if (jdbc.update("update commercial_settings set revision = revision + 1, data = ?::jsonb where id = 1 and revision = ?",
            json.json(data), update.revision()) != 1) {
            throw CommercialData.error(HttpStatus.CONFLICT, "stale_revision", "As preferências mudaram. Recarregue a tela.");
        }
        if (current.data().telegram() != data.telegram()) {
            jdbc.update("""
                update commercial_notifications set telegram_state='SKIPPED',lease_until=null
                where telegram_state in ('PENDING','RETRY','CLAIMED')
                """);
        } else if (!sameSchedule(current.data(), data)) {
            // Pending events can be reconsidered immediately; keep backoff on failed attempts.
            jdbc.update("update commercial_notifications set next_attempt=clock_timestamp() where telegram_state='PENDING'");
        }
        return get();
    }

    private static boolean sameSchedule(Data first, Data next) {
        return first.mode() == next.mode() && first.zone().equals(next.zone())
            && first.quietStart().equals(next.quietStart()) && first.quietEnd().equals(next.quietEnd())
            && first.digestTime().equals(next.digestTime());
    }

    enum Mode { IMMEDIATE, DIGEST }
    record Data(boolean telegram, boolean summaries, @NotNull @Min(0) @Max(100) Integer minScore,
                @NotNull @Min(0) @Max(100) Integer minCoverage, @NotNull @Min(0) @Max(100) Integer minKnowledge,
                @NotNull @Size(max=20) List<@NotBlank @Size(max=24) String> sources,
                @NotNull @Size(max=20) List<@NotBlank @Size(max=120) String> categories,
                @NotNull Mode mode, @NotBlank @Size(max=80) String zone, @NotNull LocalTime quietStart,
                @NotNull LocalTime quietEnd, @NotNull LocalTime digestTime) {
        boolean allowed(String source, String category) {
            return (sources.isEmpty() || sources.contains(source))
                && (categories.isEmpty() || category != null && categories.stream().anyMatch(category::equalsIgnoreCase));
        }
        boolean relevant(Integer score, Integer coverage, Integer knowledge) {
            return score != null && coverage != null && knowledge != null && score >= minScore
                && coverage >= minCoverage && knowledge >= minKnowledge;
        }
    }
    record View(long revision, Data data) {}
    record Update(@NotNull @Min(0) Long revision, @NotNull @Valid Data data) {}
}
