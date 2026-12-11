package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.intelligence.ProcessingAnalysis;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/commercial")
class CommercialController {
    private final Applications applications;
    private final CommercialInsights insights;
    private final NotificationSettings settings;
    private final NotificationEvents events;
    private final NotificationDelivery delivery;
    private final OpportunityProcessing processing;
    private final JdbcTemplate jdbc;

    CommercialController(Applications applications,CommercialInsights insights,NotificationSettings settings,
                         NotificationEvents events,NotificationDelivery delivery,OpportunityProcessing processing,JdbcTemplate jdbc) {
        this.applications=applications; this.insights=insights; this.settings=settings; this.events=events;
        this.delivery=delivery; this.processing=processing; this.jdbc=jdbc;
    }

    @GetMapping("/applications")
    Page<Applications.Entry> applications(@RequestParam(required=false) Applications.State state,@RequestParam(defaultValue="0") int page) {
        return Page.of(applications.list(state,page),page);
    }

    @GetMapping("/applications/opportunity/{opportunity}")
    Applications.Entry byOpportunity(@PathVariable UUID opportunity) { return applications.forOpportunity(opportunity); }

    @PostMapping("/applications/opportunity/{opportunity}")
    Applications.Entry create(@PathVariable UUID opportunity) { return applications.create(opportunity); }

    @GetMapping("/applications/{id}")
    Applications.Entry application(@PathVariable UUID id) { return applications.get(id); }

    @PutMapping(value="/applications/{id}",consumes=MediaType.APPLICATION_JSON_VALUE)
    Applications.Entry update(@PathVariable UUID id,@Valid @RequestBody Applications.Change request) { return applications.update(id,request); }

    @GetMapping("/applications/{id}/history")
    Page<Applications.History> history(@PathVariable UUID id,@RequestParam(defaultValue="0") int page) {
        return Page.of(applications.history(id,page),page);
    }

    @GetMapping("/applications/{id}/proposal-versions")
    List<Applications.Version> versions(@PathVariable UUID id) { return applications.proposalVersions(id); }

    @GetMapping("/indicators")
    CommercialInsights.Indicators indicators(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
                                             @RequestParam(required=false) String source) { return insights.indicators(from,to,source); }

    @GetMapping("/market")
    CommercialInsights.Market market(@RequestParam(required=false) LocalDate from,@RequestParam(required=false) LocalDate to,
                                      @RequestParam(required=false) String source) { return insights.market(from,to,source); }

    @GetMapping("/notifications")
    Page<NotificationEvents.Entry> notifications(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="false") boolean unread) {
        return Page.of(events.list(unread,page),page);
    }

    @PatchMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable UUID id) { events.read(id); }

    @GetMapping("/processing")
    Page<OpportunityProcessing.Status> processing(@RequestParam(required=false) String state,@RequestParam(defaultValue="0") int page) {
        return Page.of(processing.list(state,page),page);
    }

    @GetMapping("/settings")
    Preferences settings() { return new Preferences(delivery.configured(),settings.get()); }

    @PutMapping(value="/settings",consumes=MediaType.APPLICATION_JSON_VALUE)
    Preferences store(@Valid @RequestBody NotificationSettings.Update data) {
        return new Preferences(delivery.configured(),settings.update(data));
    }

    @PostMapping(value="/summaries",consumes=MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void summary(@Valid @RequestBody Summary request) {
        var config=settings.get().data();
        if (!request.authorized() || !config.telegram() || !config.summaries() || !delivery.configured()) {
            throw CommercialData.error(HttpStatus.BAD_REQUEST,"telegram_summary_disabled","Habilite o Telegram e autorize o resumo revisado.");
        }
        String detail=ProcessingAnalysis.safeNotificationText(request.text()).strip();
        if (detail.isBlank()) throw CommercialData.error(HttpStatus.BAD_REQUEST,"invalid_summary","Informe um resumo válido.");
        UUID opportunity=jdbc.query("""
            select p.opportunity_id from proposals p join proposal_versions v on v.proposal_id=p.id
            where p.id=? and v.revision=? and p.revision=v.revision and p.status='APPROVED'
            """,(rs,row) -> rs.getObject(1,UUID.class),request.proposalId(),request.revision()).stream().findFirst()
            .orElseThrow(() -> CommercialData.error(HttpStatus.CONFLICT,"invalid_proposal","Selecione a versão aprovada atual."));
        events.add("summary:"+request.proposalId()+":"+request.revision(),NotificationEvents.Kind.SUMMARY,opportunity,null,request.proposalId(),detail);
    }

    record Summary(@NotNull UUID proposalId,@NotNull @Min(1) Integer revision,@NotBlank @Size(max=240) String text,boolean authorized) {}
    record Preferences(boolean telegramConfigured,NotificationSettings.View preferences) {}
    record Page<T>(List<T> items,int page,boolean more) {
        static <T> Page<T> of(List<T> rows,int page) { return new Page<>(rows.stream().limit(30).toList(),page,rows.size()>30); }
    }
}
