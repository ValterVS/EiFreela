package br.dev.valtersilva.eifreela.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.valtersilva.eifreela.opportunity.OpportunityData;
import br.dev.valtersilva.eifreela.shared.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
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
    @Autowired DataSource dataSource;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE commercial_notifications, commercial_application_events, commercial_applications, commercial_processing, proposal_versions, proposals, intelligence_analyses, opportunity_snapshots, import_records, opportunities");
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

    @Test
    void searchesFiltersAndOrganizesStoredOpportunities() throws Exception {
        Map<String, Object> entry = input("https://example.invalid/finance");
        entry.put("title", "Integração fiscal");
        entry.put("description", "Processamento de notas sintéticas.");
        entry.put("category", "Backend");
        entry.put("status", "OPEN");
        entry.put("publishedAt", "2025-03-01T12:00:00Z");
        entry.put("budgetMin", 400);
        entry.put("budgetMax", 800);
        entry.put("currency", "BRL");
        String id = create(entry);
        create(input("https://example.invalid/no-data"));

        mvc.perform(get(API).param("order", "PUBLISHED"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(get(API).param("q", "NOTAS").param("source", "manual").param("category", "backend")
                .param("minBudget", "500").param("maxBudget", "600").param("currency", "BRL").param("status", "OPEN"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(get(API).param("minBudget", "1000")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(API).param("q", "%")).andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(patch(API + "/" + id + "/organization").contentType("application/json").content("{\"favorite\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.favorite").value(true));
        mvc.perform(get(API).param("favorite", "true")).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/overview")).andExpect(status().isOk())
            .andExpect(jsonPath("$.counts.total").value(2)).andExpect(jsonPath("$.counts.open").value(1))
            .andExpect(jsonPath("$.counts.favorites").value(1));
        mvc.perform(patch(API + "/" + id + "/organization").contentType("application/json").content("{\"archived\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.favorite").value(true));
        mvc.perform(get(API)).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(API).param("archived", "true")).andExpect(jsonPath("$.items[0].id").value(id));
        assertThat(snapshots(id).path("totalElements").asInt()).isEqualTo(1);
    }

    @Test
    void editsByIdentityAndKeepsObservationAndHistory() throws Exception {
        Map<String, Object> entry = input("https://example.invalid/edit");
        entry.put("budgetMin", 100);
        String id = create(entry);
        JsonNode current = body(mvc.perform(get(API + "/" + id)).andExpect(status().isOk()));
        entry.remove("budgetMin");
        entry.put("description", "Descrição editada.");
        Map<String, Object> change = Map.of("expectedUpdate", current.path("updatedAt").asText(), "data", entry);
        JsonNode edited = body(mvc.perform(put(API + "/" + id).contentType("application/json")
            .content(json.writeValueAsBytes(change))).andExpect(status().isOk()));
        assertThat(edited.path("lastObservedAt")).isEqualTo(current.path("lastObservedAt"));
        assertThat(edited.at("/data/budgetMin").isNull()).isTrue();
        assertThat(snapshots(id).path("totalElements").asInt()).isEqualTo(2);
        mvc.perform(put(API + "/" + id).contentType("application/json").content(json.writeValueAsBytes(change)))
            .andExpect(status().isConflict());
        send(entry).andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("DUPLICATE"));
        assertThat(snapshots(id).path("totalElements").asInt()).isEqualTo(2);
    }

    @Test
    void profileSeedAndEditsKeepUnconfirmedSkillsAndRejectStaleSaves() throws Exception {
        ObjectNode initial = (ObjectNode) body(mvc.perform(get("/api/v1/profile")).andExpect(status().isOk()));
        assertThat(initial.at("/data/name").asText()).isEqualTo("Valter da Silva");
        assertThat(initial.at("/data/skills/0/level").asText(null)).isNull();
        ObjectNode data = (ObjectNode) initial.path("data");
        data.put("name", "Perfil sintético");
        data.put("weeklyHours", 16);
        data.putArray("skills").addObject().put("name", "  Java   Web  ").put("level", "LEARNING");
        data.putArray("languages").addObject().put("name", "Idioma de teste").put("level", "Básico");
        mvc.perform(put("/api/v1/profile").contentType("application/json").content(json.writeValueAsBytes(initial)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1))
            .andExpect(jsonPath("$.data.skills[0].name").value("Java Web"));
        mvc.perform(get("/api/v1/profile")).andExpect(jsonPath("$.data.weeklyHours").value(16))
            .andExpect(jsonPath("$.data.languages[0].level").value("Básico"));
        mvc.perform(put("/api/v1/profile").contentType("application/json").content(json.writeValueAsBytes(initial)))
            .andExpect(status().isConflict());
    }

    @Test
    void portfolioKeepsPlannedAndImplementedWorkSeparate() throws Exception {
        String path = "/api/v1/profile/projects";
        var data = new LinkedHashMap<String, Object>(Map.of(
            "name", "Portfólio sintético", "summary", "Projeto de teste",
            "technologies", java.util.List.of("Java"), "plannedFeatures", "Funcionalidade sem implementação"));
        JsonNode created = body(mvc.perform(post(path).contentType("application/json")
            .content(json.writeValueAsBytes(data))).andExpect(status().isCreated()));
        assertThat(created.at("/data/implementedFeatures").isNull()).isTrue();
        assertThat(created.at("/data/status").isNull()).isTrue();
        String id = created.path("id").asText();
        data.put("implementedFeatures", "Tela de teste");
        var edited = body(mvc.perform(put(path + "/" + id).contentType("application/json")
            .content(json.writeValueAsBytes(Map.of("revision", created.path("revision").asLong(), "data", data))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.plannedFeatures").value("Funcionalidade sem implementação")));
        mvc.perform(get(path)).andExpect(jsonPath("$.items[0].data.implementedFeatures").value("Tela de teste"));
        mvc.perform(delete(path + "/" + id).param("revision", edited.path("revision").asText())).andExpect(status().isNoContent());
        mvc.perform(get(path)).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void rejectsCrossSiteOriginsAndUntrustedHosts() throws Exception {
        mvc.perform(get(API).header("Host", "example.invalid")).andExpect(status().isForbidden());
        mvc.perform(get(API).header("Sec-Fetch-Site", "cross-site")).andExpect(status().isForbidden());
        mvc.perform(post(API + "/import").header("Origin", "https://example.invalid")
            .contentType("application/json").content(json.writeValueAsBytes(input("https://example.invalid/rejected"))))
            .andExpect(status().isForbidden());
        mvc.perform(get(API).header("Host", "127.0.0.1:8080").header("Origin", "http://127.0.0.1:3000"))
            .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select count(*) from opportunities", Integer.class)).isZero();
    }

    @Test
    void migrationPreservesExistingRowsAndSeedsOnlyOnce() {
        var old = Flyway.configure().dataSource(dataSource).schemas("stage_one_fixture").target("1").load();
        old.migrate();
        String id = "40000000-0000-4000-8000-000000000002";
        jdbc.update("""
            insert into stage_one_fixture.opportunities (id, source_id, original_url, normalized_url, title, description,
                first_observed_at, last_observed_at, created_at, updated_at)
            values (?::uuid, '00000000-0000-4000-8000-000000000003', 'https://example.invalid/v1',
                'https://example.invalid/v1', 'Projeto da etapa anterior', 'Texto sintético', now(), now(), now(), now())
            """, id);
        jdbc.update("""
            insert into stage_one_fixture.opportunity_snapshots (id, opportunity_id, observed_at, state)
            values (gen_random_uuid(), ?::uuid, now(), '{"saved":true}')
            """, id);
        jdbc.update("""
            insert into stage_one_fixture.import_records (id, source_id, method, imported_at, outcome,
                received_count, new_count, updated_count, duplicate_count)
            values (gen_random_uuid(), '00000000-0000-4000-8000-000000000003', 'MANUAL', now(), 'CREATED', 1, 1, 0, 0)
            """);
        var upgraded = Flyway.configure().dataSource(dataSource).schemas("stage_one_fixture").target("2").load();
        upgraded.migrate();
        assertThat(jdbc.queryForMap("select title, favorite, archived from stage_one_fixture.opportunities where id = ?::uuid", id))
            .containsEntry("title", "Projeto da etapa anterior").containsEntry("favorite", false).containsEntry("archived", false);
        assertThat(jdbc.queryForObject("select count(*) from stage_one_fixture.opportunity_snapshots", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from stage_one_fixture.import_records", Integer.class)).isEqualTo(1);
        jdbc.update("""
            update stage_one_fixture.professional_profile
            set data = jsonb_set(data, '{name}', '"Perfil já editado"')
            where id = 1
            """);
        upgraded.migrate();
        assertThat(jdbc.queryForObject("select data->>'name' from stage_one_fixture.professional_profile", String.class))
            .isEqualTo("Perfil já editado");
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
