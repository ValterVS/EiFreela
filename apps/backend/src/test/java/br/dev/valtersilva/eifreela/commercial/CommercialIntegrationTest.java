package br.dev.valtersilva.eifreela.commercial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Import(CommercialIntegrationTest.Provider.class)
class CommercialIntegrationTest {
    private static final PostgreSQLContainer DB=new PostgreSQLContainer("postgres:17-bookworm");
    private static final String API="/api/v1/commercial";
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DB.start();
        properties.add("spring.datasource.url",DB::getJdbcUrl);
        properties.add("spring.datasource.username",DB::getUsername);
        properties.add("spring.datasource.password",DB::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired OpportunityProcessing processing;
    @Autowired NotificationEvents events;
    @Autowired NotificationDelivery delivery;
    @Autowired Applications applications;
    @Autowired FakeTelegram telegram;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    @Autowired NotificationSettings notificationSettings;

    @BeforeEach
    void reset() {
        jdbc.execute("""
            truncate commercial_notifications,commercial_application_events,commercial_applications,commercial_processing,
                proposal_versions,proposals,intelligence_analyses,ai_operations,opportunity_snapshots,import_records,opportunities
            """);
        jdbc.update("""
            update commercial_settings set revision=0,data=data||'{"telegram":false,"summaries":false,
                "mode":"IMMEDIATE","quietStart":"00:00","quietEnd":"00:00","minScore":75,"minCoverage":70,"minKnowledge":75}'::jsonb
            """);
        telegram.reset();
    }

    @Test
    void processesOnlyDistinctSnapshotsAndPersistsHumanReview() throws Exception {
        String id=create("enqueue","Projeto n8n","Obrigatório: n8n e experiência com Supabase.");
        create("enqueue","Projeto n8n","Obrigatório: n8n e experiência com Supabase.");
        processing.run();
        processing.run();
        mvc.perform(get(API+"/processing")).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].state").value("REVIEW"));
        mvc.perform(get(API+"/notifications")).andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].telegramState").value("SKIPPED"));
        mvc.perform(get("/api/v1/opportunities/"+id+"/analysis")).andExpect(jsonPath("$.latest.algorithm").value("matching-v2"));
        assertThat(jdbc.queryForObject("select count(*) from ai_operations",Integer.class)).isZero();
        assertThat(telegram.calls).isZero();
    }

    @Test
    void distinguishesManualSendingAndPreservesHistoryAndCurrencies() throws Exception {
        var first=create("crm1","Candidatura sintética","projeto de API");
        var second=create("crm2","Outra candidatura","projeto de webhook");
        var initial=body(mvc.perform(post(API+"/applications/opportunity/"+first)).andExpect(status().isOk()));
        String id=initial.path("id").asText();
        var proposal=body(mvc.perform(post("/api/v1/opportunities/"+first+"/proposals").contentType("application/json")
            .content("{\"text\":\"Proposta sintética\",\"language\":\"PT_BR\"}")).andExpect(status().isCreated()));
        mvc.perform(patch("/api/v1/proposals/"+proposal.path("id").asText()).contentType("application/json")
            .content("{\"revision\":1,\"action\":\"APPROVE\"}")).andExpect(status().isOk());
        mvc.perform(get(API+"/indicators")).andExpect(jsonPath("$.totals.prepared").value(1))
            .andExpect(jsonPath("$.totals.sent").value(0)).andExpect(jsonPath("$.totals.responseRate").isEmpty());
        change(id,1,"PROPOSAL_PREPARED",false,Map.of()).andExpect(status().isOk());
        change(id,2,"PROPOSAL_SENT",false,Map.of()).andExpect(status().isBadRequest());
        change(id,2,"PROPOSAL_SENT",true,Map.of("proposal",Map.of("id",proposal.path("id").asText(),"revision",2)))
            .andExpect(status().isOk());
        change(id,2,"PROPOSAL_SENT",true,Map.of()).andExpect(status().isConflict());
        change(id,3,"CLIENT_RESPONDED",false,Map.of()).andExpect(status().isOk());
        change(id,4,"HIRED",false,Map.of("contracted",1000,"currency","BRL")).andExpect(status().isOk());
        mvc.perform(get(API+"/applications/"+id+"/history")).andExpect(jsonPath("$.items.length()").value(5))
            .andExpect(jsonPath("$.items[2].data.proposal.revision").value(2));
        String secondId=body(mvc.perform(post(API+"/applications/opportunity/"+second))).path("id").asText();
        change(secondId,1,"PROPOSAL_PREPARED",false,Map.of()).andExpect(status().isOk());
        change(secondId,2,"PROPOSAL_SENT",true,Map.of()).andExpect(status().isOk());
        change(secondId,3,"CLIENT_RESPONDED",false,Map.of()).andExpect(status().isOk());
        change(secondId,4,"HIRED",false,Map.of("contracted",200,"currency","USD")).andExpect(status().isOk());
        mvc.perform(get(API+"/indicators")).andExpect(status().isOk()).andExpect(jsonPath("$.totals.hired").value(2))
            .andExpect(jsonPath("$.totals.responseRate").value(100)).andExpect(jsonPath("$.contracts[0].currency").value("BRL"))
            .andExpect(jsonPath("$.contracts[1].total").value(200));
    }

    @Test
    void persistsOneReminderAndRetriesOnlyDefiniteRejections() throws Exception {
        String opportunity=create("reminder","Lembrete sintético","Java");
        var created=applications.create(UUID.fromString(opportunity));
        var reminder=Instant.now().minusSeconds(60);
        change(created.id().toString(),1,"SAVED",false,Map.of("reminder",reminder.toString())).andExpect(status().isOk());
        jdbc.update("update commercial_settings set data=jsonb_set(data,'{telegram}','true')");
        telegram.enabled=true;
        telegram.outcome=TelegramTransport.Outcome.RETRY;
        applications.remind();
        applications.remind();
        delivery.run();
        delivery.run();
        assertThat(telegram.calls).isOne();
        assertThat(telegram.text).contains("Lembrete comercial","https://example.invalid/reminder").doesNotContain("Java");
        mvc.perform(get(API+"/notifications")).andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].telegramState").value("RETRY"));
        jdbc.update("update commercial_notifications set next_attempt=clock_timestamp()-interval '1 second'");
        telegram.outcome=TelegramTransport.Outcome.SENT;
        delivery.run();
        delivery.run();
        assertThat(telegram.calls).isEqualTo(2);
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications",String.class)).isEqualTo("SENT");
    }

    @Test
    void ineligibleTelegramNotificationsAndUncertainDeliveryAreNotResubmitted() throws Exception {
        UUID id=UUID.fromString(create("telegram","Telegram sintético","React"));
        jdbc.update("update commercial_settings set data=jsonb_set(data,'{telegram}','true')");
        telegram.enabled=true;
        telegram.outcome=TelegramTransport.Outcome.UNCERTAIN;
        events.add("not-eligible",NotificationEvents.Kind.RELEVANT,id,null,null,null);
        events.add("manual-review",NotificationEvents.Kind.REVIEW,id,null,null,null);
        delivery.run();
        delivery.run();
        assertThat(telegram.calls).isOne();
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications where fingerprint='not-eligible'",String.class)).isEqualTo("SKIPPED");
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications where fingerprint='manual-review'",String.class)).isEqualTo("UNCERTAIN");
    }

    @Test
    void retainsPendingEventsUntilTransportRecoversAndCancelsOnRevocation() throws Exception {
        UUID id = UUID.fromString(create("transport-recovery","Transporte sintético","Java"));
        jdbc.update("update commercial_settings set data=jsonb_set(data,'{telegram}','true')");
        events.add("recoverable",NotificationEvents.Kind.REVIEW,id,null,null,null);

        delivery.run();
        assertThat(telegram.calls).isZero();
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications",String.class)).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select attempts from commercial_notifications",Integer.class)).isZero();

        telegram.enabled = true;
        delivery.run();
        assertThat(telegram.calls).isOne();
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications",String.class)).isEqualTo("SENT");

        events.add("revoked",NotificationEvents.Kind.REVIEW,id,null,null,null);
        var settings = body(mvc.perform(get(API+"/settings"))).path("preferences");
        var data = (com.fasterxml.jackson.databind.node.ObjectNode) settings.path("data");
        data.put("telegram", false);
        mvc.perform(put(API+"/settings").contentType("application/json").content(json.writeValueAsBytes(settings)))
            .andExpect(status().isOk());
        delivery.run();
        assertThat(telegram.calls).isOne();
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications where fingerprint='revoked'",String.class))
            .isEqualTo("SKIPPED");
    }

    @Test
    void quietWindowIsRecheckedAfterClaimWithoutSpendingAnAttempt() throws Exception {
        UUID id = UUID.fromString(create("quiet-recheck","Horário sintético","Java"));
        jdbc.update("""
            update commercial_settings set data=data||'{"telegram":true,"quietStart":"22:00","quietEnd":"08:00"}'::jsonb
            """);
        telegram.enabled = true;
        events.add("quiet-recheck",NotificationEvents.Kind.REVIEW,id,null,null,null);
        jdbc.update("update commercial_notifications set created_at='2025-06-02 00:30:00+00'");
        var clock = new java.time.Clock() {
            private int reads;
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() {
                return Instant.parse(reads++ == 0 ? "2025-06-02T00:59:59Z" : "2025-06-02T01:00:00Z");
            }
        };
        var worker = new NotificationDelivery(jdbc,transactions,events,notificationSettings,telegram,clock);
        worker.run();
        assertThat(telegram.calls).isZero();
        assertThat(jdbc.queryForObject("select telegram_state from commercial_notifications",String.class)).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select attempts from commercial_notifications",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select next_attempt from commercial_notifications",java.sql.Timestamp.class).toInstant())
            .isEqualTo(Instant.parse("2025-06-02T11:00:00Z"));
    }

    @Test
    void dailyDigestGroupsMoreThanFiveShortEventsWithinTheTransportLimit() throws Exception {
        UUID id = UUID.fromString(create("digest","Resumo sintético","Java"));
        jdbc.update("""
            update commercial_settings set data=data||'{"telegram":true,"mode":"DIGEST","digestTime":"00:00"}'::jsonb
            """);
        telegram.enabled = true;
        for (int i=0; i<7; i++) events.add("digest-"+i,NotificationEvents.Kind.REVIEW,id,null,null,null);
        jdbc.update("update commercial_notifications set created_at='2025-06-02 12:00:00+00'");
        delivery.run();
        assertThat(telegram.calls).isOne();
        assertThat(telegram.text).startsWith("Resumo do EiFreela").hasSizeLessThanOrEqualTo(4096);
        assertThat(jdbc.queryForObject("select count(*) from commercial_notifications where telegram_state='SENT'",Integer.class))
            .isEqualTo(7);
    }

    @Test
    void aggregatesOnlyObservedListingsAndShowsEvidenceForMissingSkills() throws Exception {
        create("market1","Primeira integração n8n","Obrigatório: n8n e webhook.");
        create("market1","Primeira integração n8n","Obrigatório: n8n e webhook.");
        mvc.perform(get(API+"/market")).andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.insufficient").value(true))
            .andExpect(jsonPath("$.recommendations.length()").value(0));
        create("market2","Segunda integração n8n","Obrigatório: n8n; experiência com Supabase.");
        create("market3","Terceira integração n8n","Obrigatório: n8n.");
        mvc.perform(get(API+"/market")).andExpect(status().isOk()).andExpect(jsonPath("$.size").value(3))
            .andExpect(jsonPath("$.missing.budget").value(3)).andExpect(jsonPath("$.recommendations[0].topic").value("n8n"))
            .andExpect(jsonPath("$.recommendations[0].evidence.length()").value(3));
    }

    @Test
    void migrationV4KeepsExistingDataAndMarksOlderScoresStale() {
        Flyway.configure().dataSource(dataSource).schemas("v3_commercial_fixture").target("3").load().migrate();
        UUID id=UUID.randomUUID(), snapshot=UUID.randomUUID();
        jdbc.update("""
            insert into v3_commercial_fixture.opportunities(id,source_id,title,description,original_url,normalized_url,
                first_observed_at,last_observed_at,created_at,updated_at)
            values (?,'00000000-0000-4000-8000-000000000003','Sintético V3','Java','https://example.invalid/v3','https://example.invalid/v3',now(),now(),now(),now())
            """,id);
        jdbc.update("insert into v3_commercial_fixture.opportunity_snapshots(id,opportunity_id,observed_at,state) values (?,?,now(),'{}')",snapshot,id);
        jdbc.update("""
            insert into v3_commercial_fixture.intelligence_analyses
                (id,opportunity_id,snapshot_id,profile_revision,portfolio_revision,criteria_revision,fingerprint,mode,algorithm,score,coverage,result)
            values (gen_random_uuid(),?,?,0,0,0,'synthetic','LOCAL','matching-v1',80,30,'{}')
            """,id,snapshot);
        Flyway.configure().dataSource(dataSource).schemas("v3_commercial_fixture").load().migrate();
        assertThat(jdbc.queryForObject("select stale from v3_commercial_fixture.latest_matching where opportunity_id=?",Boolean.class,id)).isTrue();
        assertThat(jdbc.queryForObject("select score from v3_commercial_fixture.intelligence_analyses",Integer.class)).isEqualTo(80);
        assertThat(jdbc.queryForObject("select count(*) from v3_commercial_fixture.commercial_processing",Integer.class)).isZero();
    }

    private String create(String key,String title,String description) throws Exception {
        return body(mvc.perform(post("/api/v1/opportunities/import").contentType("application/json").content(json.writeValueAsBytes(Map.of(
            "sourceCode","manual","title",title,"description",description,"originalUrl","https://example.invalid/"+key)))))
            .at("/opportunity/id").asText();
    }
    private ResultActions change(String id,int rev,String state,boolean sent,Map<String,Object> data) throws Exception {
        return mvc.perform(put(API+"/applications/"+id).contentType("application/json").content(json.writeValueAsBytes(Map.of(
            "revision",rev,"state",state,"confirmSent",sent,"data",data))));
    }
    private JsonNode body(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsByteArray());
    }
    @TestConfiguration
    static class Provider { @Bean @Primary FakeTelegram testTelegram(){return new FakeTelegram();} }
    static class FakeTelegram implements TelegramTransport {
        boolean enabled;
        int calls;
        String text;
        Outcome outcome;
        void reset(){enabled=false;calls=0;text=null;outcome=Outcome.SENT;}
        public boolean configured(){return enabled;}
        public String chat(){return "8123";}
        public Outcome send(String destination,String text){
            if(!chat().equals(destination))return Outcome.UNAUTHORIZED;
            this.text=text;calls++;return outcome;
        }
    }
}
