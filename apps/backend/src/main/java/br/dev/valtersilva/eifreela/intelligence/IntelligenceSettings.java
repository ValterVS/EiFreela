package br.dev.valtersilva.eifreela.intelligence;

import br.dev.valtersilva.eifreela.shared.ApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class IntelligenceSettings {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    IntelligenceSettings(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    View get() {
        return jdbc.queryForObject("select * from intelligence_settings where id = 1", (rs, row) ->
            new View(rs.getLong("revision"), rs.getLong("criteria_revision"), rs.getLong("portfolio_revision"),
                fromTree(tree(rs.getString("data")), Settings.class)));
    }

    View save(Update update) {
        Settings data = update.data();
        data.weights().validate();
        int changed = jdbc.update("""
            update intelligence_settings set revision = revision + 1, data = ?::jsonb,
                criteria_revision = criteria_revision + case when data->'weights' = (?::jsonb)->'weights' then 0 else 1 end
            where id = 1 and revision = ?
            """, write(data), write(data), update.revision());
        if (changed != 1) throw problem(HttpStatus.CONFLICT, "stale_revision", "As configurações mudaram. Recarregue a página.");
        return get();
    }

    String write(Object data) {
        try { return mapper.writeValueAsString(data); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not serialize workspace data"); }
    }

    JsonNode tree(String data) {
        if (data == null) return null;
        try { return mapper.readTree(data); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not read workspace data"); }
    }

    <T> T fromTree(JsonNode node, Class<T> type) {
        try { return mapper.treeToValue(node, type); }
        catch (JsonProcessingException ex) { throw invalidOutput(); }
    }

    static ApiException problem(HttpStatus status, String code, String message) {
        return new ApiException(status, code, message);
    }

    static ApiException invalidOutput() {
        return problem(HttpStatus.BAD_GATEWAY, "invalid_ai_output", "O provedor retornou uma resposta inválida ou sem evidência suficiente.");
    }

    record View(long revision, long criteriaRevision, long portfolioRevision, Settings data) {}
    record Update(@NotNull @PositiveOrZero Long revision, @NotNull @Valid Settings data) {}
    record Settings(@NotNull @Valid Weights weights, @NotNull @Valid Style style, boolean autoDraft,
                    @NotNull @Min(0) @Max(100) Integer minScore, @NotNull @Min(0) @Max(100) Integer minCoverage) {}

    record Weights(@NotNull @Min(0) @Max(100) Integer technology, @NotNull @Min(0) @Max(100) Integer mandatory,
                   @NotNull @Min(0) @Max(100) Integer portfolio, @NotNull @Min(0) @Max(100) Integer complexity,
                   @NotNull @Min(0) @Max(100) Integer availability, @NotNull @Min(0) @Max(100) Integer preferences) {
        void validate() {
            if (technology + mandatory + portfolio + complexity + availability + preferences != 100) {
                throw problem(HttpStatus.BAD_REQUEST, "invalid_weights", "A soma dos pesos deve ser 100.");
            }
        }
    }

    enum Language { PT_BR, EN }
    enum Length { SHORT, MEDIUM }
    record Style(@NotNull Language language, @NotBlank @Size(max = 160) String tone, @NotNull Length length,
                 @NotBlank @Size(max = 150) String greeting, boolean portfolio, boolean links, boolean values,
                 boolean deadlines, @Size(max = 400) String avoid, @Size(max = 1200) String notes) {}
}
