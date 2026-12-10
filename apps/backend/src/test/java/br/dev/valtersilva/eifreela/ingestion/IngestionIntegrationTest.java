package br.dev.valtersilva.eifreela.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.valtersilva.eifreela.opportunity.OpportunityData;
import br.dev.valtersilva.eifreela.shared.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
class IngestionIntegrationTest {
    private static final String API = "/api/v1/opportunities";
    private static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-bookworm");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DB.start();
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired ImportService service;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE opportunity_snapshots, import_records, opportunities");
    }

    @Test
    void createsAndFindsOpportunityWithoutFetchingUrl() throws Exception {
        Map<String, Object> input = input("https://offline-example.invalid/project");
        JsonNode created = body(send(input).andExpect(status().isCreated()).andExpect(header().exists("Location")));
        String id = created.at("/opportunity/id").asText();
        assertThat(created.path("outcome").asText()).isEqualTo("CREATED");
        mvc.perform(get(API + "/" + id)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value(input.get("title")))
            .andExpect(jsonPath("$.data.budgetMin").isEmpty())
            .andExpect(jsonPath("$.data.proposalCount").isEmpty())
            .andExpect(jsonPath("$.data.publishedAt").isEmpty());
        assertThat(jdbc.queryForObject("select new_count from import_records", Integer.class)).isEqualTo(1);
        assertThat(snapshots(id).path("totalElements").asInt()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"description", "title"})
    void rejectsInvalidRequiredText(String field) throws Exception {
        Map<String, Object> input = input("https://example.invalid/project");
        input.put(field, "  ");
        send(input).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("validation_error"))
            .andExpect(jsonPath("$.fields." + field).exists());
    }

    @Test
    void rejectsUnsafeLinkAndAuditsSanitizedFailure() throws Exception {
        send(input("https://user:private@example.invalid/project"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_url"));
        assertThat(jdbc.queryForObject("select error_code from import_records", String.class)).isEqualTo("invalid_url");
        assertThat(jdbc.queryForObject("select count(*) from opportunities", Integer.class)).isZero();
    }

    @Test
    void deduplicatesExternalIdAcrossUrlChangesAndPreservesKnownValues() throws Exception {
        Map<String, Object> input = input("https://example.invalid/old");
        input.put("externalId", "id-123");
        input.put("budgetMin", 220);
        input.put("budgetMax", 400);
        input.put("currency", "brl");
        input.put("status", "OPEN");
        input.put("publishedAt", "2025-02-01T12:00:00Z");
        String id = create(input);
        Map<String, Object> update = input("https://example.invalid/new");
        update.put("externalId", "id-123");
        update.put("description", "Descrição revisada.");
        update.put("status", "CLOSED");
        JsonNode updated = body(send(update).andExpect(status().isOk()));
        assertThat(updated.path("outcome").asText()).isEqualTo("UPDATED");
        assertThat(updated.at("/opportunity/id").asText()).isEqualTo(id);
        assertThat(updated.at("/opportunity/data/budgetMin").decimalValue()).isEqualByComparingTo("220");
        assertThat(updated.at("/opportunity/data/status").asText()).isEqualTo("CLOSED");
        JsonNode history = snapshots(id);
        assertThat(history.path("totalElements").intValue()).isEqualTo(2);
        assertThat(history.at("/items/0/state/data/description").asText()).isEqualTo("Descrição revisada.");
        assertThat(history.at("/items/1/state/data/status").asText()).isEqualTo("OPEN");
        assertThat(history.at("/items/0/state/data/publishedAt").asText())
            .isEqualTo("2025-02-01T12:00:00Z")
            .isNotEqualTo(history.at("/items/0/observedAt").asText());
    }

    @Test
    void deduplicatesNormalizedUrlAndIgnoresEquivalentReimports() throws Exception {
        Map<String, Object> input = input("https://EXAMPLE.invalid:443/project?item=7&utm_source=mail#top");
        input.put("budgetMax", 400);
        String id = create(input);
        Map<String, Object> repeat = input("https://example.invalid/project?item=7&fbclid=test");
        repeat.put("budgetMax", new java.math.BigDecimal("400.00"));
        send(repeat).andExpect(status().isOk())
            .andExpect(jsonPath("$.outcome").value("DUPLICATE"))
            .andExpect(jsonPath("$.opportunity.id").value(id));
        assertThat(snapshots(id).path("totalElements").intValue()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select sum(duplicate_count) from import_records", Integer.class)).isEqualTo(1);
    }

    @Test
    void checksMergedBudgetAndSnapshotsAChangedAmount() throws Exception {
        Map<String, Object> entry = input("https://example.invalid/budget");
        entry.put("budgetMin", 220);
        entry.put("budgetMax", 400);
        entry.put("currency", "BRL");
        String id = create(entry);
        Map<String, Object> update = input("https://example.invalid/budget");
        update.put("budgetMax", 100);
        send(update).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_budget"));
        update.put("budgetMax", 480);
        send(update).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("UPDATED"));
        JsonNode history = snapshots(id);
        assertThat(history.path("totalElements").intValue()).isEqualTo(2);
        assertThat(history.at("/items/0/state/data/budgetMax").decimalValue()).isEqualByComparingTo("480");
    }

    @Test
    void conflictingIdentitiesNeverMerge() throws Exception {
        Map<String, Object> one = input("https://example.invalid/first");
        one.put("externalId", "first");
        create(one);
        Map<String, Object> two = input("https://example.invalid/second");
        two.put("externalId", "second");
        create(two);
        two.put("externalId", "first");
        send(two).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("identity_conflict"));
        assertThat(jdbc.queryForObject("select count(*) from opportunities", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from opportunity_snapshots", Integer.class)).isEqualTo(2);
    }

    @Test
    void keepsSourcesSeparateEvenWithSameExternalIdAndUrl() throws Exception {
        Map<String, Object> input = input("https://www.workana.com/job/example");
        input.put("externalId", "id-123");
        String first = create(input);
        input.put("sourceCode", "workana");
        assertThat(create(input)).isNotEqualTo(first);
    }

    @Test
    void concurrentImportCreatesOneOpportunityAndOneSnapshot() throws Exception {
        Map<String, Object> entry = input("https://example.invalid/concurrent");
        try (var pool = Executors.newFixedThreadPool(4)) {
            var calls = new ArrayList<Callable<String>>();
            for (int i = 0; i < 8; i++) {
                calls.add(() -> body(send(entry)).path("outcome").asText());
            }
            var results = new ArrayList<String>();
            for (var future : pool.invokeAll(calls)) {
                results.add(future.get());
            }
            assertThat(results).containsOnly("CREATED", "DUPLICATE").containsOnlyOnce("CREATED");
        }
        assertThat(jdbc.queryForObject("select count(*) from opportunity_snapshots", Integer.class)).isEqualTo(1);
    }

    @Test
    void validatesPaginationAndResources() throws Exception {
        create(input("https://example.invalid/1"));
        create(input("https://example.invalid/2"));
        mvc.perform(get(API).param("size", "1").param("page", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get(API).param("size", "101")).andExpect(status().isBadRequest());
        String missing = API + "/" + UUID.randomUUID();
        mvc.perform(get(missing)).andExpect(status().isNotFound());
        mvc.perform(get(missing + "/snapshots")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/sources")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"99freelas", "workana", "manual"})
    void blocksUnapprovedAutomation(String source) {
        var candidate = new ImportCandidate(source, ImportMethod.AUTOMATED, null, "https://example.invalid/project",
            new OpportunityData("Synthetic project", "Synthetic description", null, null,
                null, null, null, null, null, null, null));
        assertThatThrownBy(() -> service.ingest(candidate)).isInstanceOfSatisfying(ApiException.class,
            ex -> assertThat(ex.code()).isEqualTo("automation_disabled"));
    }

    private ResultActions send(Map<String, Object> input) throws Exception {
        return mvc.perform(post(API + "/import").contentType("application/json").content(json.writeValueAsBytes(input)));
    }

    private String create(Map<String, Object> input) throws Exception {
        return body(send(input).andExpect(status().isCreated())).at("/opportunity/id").asText();
    }

    private JsonNode snapshots(String id) throws Exception {
        return body(mvc.perform(get(API + "/" + id + "/snapshots")).andExpect(status().isOk()));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static Map<String, Object> input(String url) {
        return new LinkedHashMap<>(Map.of("sourceCode", "manual", "originalUrl", url,
            "title", "Projeto sintético", "description", "Descrição sintética."));
    }
}
