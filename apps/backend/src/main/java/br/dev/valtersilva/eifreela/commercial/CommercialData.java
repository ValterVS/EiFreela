package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.shared.ApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class CommercialData {
    private final ObjectMapper mapper;
    CommercialData(ObjectMapper mapper) { this.mapper = mapper; }

    String json(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Cannot serialize commercial data"); }
    }

    <T> T read(String value, Class<T> type) {
        try { return value == null ? null : mapper.readValue(value, type); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Cannot read commercial data"); }
    }

    JsonNode tree(String value) { return read(value, JsonNode.class); }
    static java.sql.Timestamp time(Instant value) { return value == null ? null : java.sql.Timestamp.from(value); }
    static Instant instant(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
    static ApiException error(HttpStatus code, String key, String message) { return new ApiException(code, key, message); }
    static int offset(int page, int size) {
        if (page < 0 || page > 10_000) throw error(HttpStatus.BAD_REQUEST, "invalid_page", "Página inválida.");
        return page * size;
    }
}
