package br.dev.valtersilva.eifreela.intelligence;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
class IntelligenceController {
    private final IntelligenceSettings settings;
    private final AiOperations ai;
    private final Analyses analyses;
    private final Proposals proposals;
    private final ProposalExamples examples;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    IntelligenceController(IntelligenceSettings settings, AiOperations ai, Analyses analyses, Proposals proposals, ProposalExamples examples,
                           org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.settings = settings;
        this.ai = ai;
        this.analyses = analyses;
        this.proposals = proposals;
        this.examples = examples;
        this.jdbc = jdbc;
    }

    @GetMapping("/intelligence/settings")
    IntelligenceSettings.View settings() { return settings.get(); }

    @PutMapping(value = "/intelligence/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    IntelligenceSettings.View settings(@Valid @RequestBody IntelligenceSettings.Update request) { return settings.save(request); }

    @GetMapping("/intelligence/usage")
    AiOperations.Usage usage() { return ai.usage(); }

    @GetMapping("/opportunities/{id}/analysis")
    Analyses.Workspace analysis(@PathVariable UUID id) { return analyses.view(id); }

    @GetMapping("/opportunities/{id}/analysis/history")
    List<Analyses.History> history(@PathVariable UUID id) { return analyses.history(id); }

    @PostMapping(value = "/opportunities/{id}/analysis", consumes = MediaType.APPLICATION_JSON_VALUE)
    AnalysisResponse run(@PathVariable UUID id, @Valid @RequestBody Analyses.Run request) {
        var analysis = analyses.run(id, request);
        if (request.useAi()) jdbc.update("""
            update commercial_processing set state='PENDING',lease_until=null,error_code=null,
                available_at=clock_timestamp()
            where opportunity_id=? and snapshot_id=? and state<>'SUPERSEDED'
            """, id, analysis.snapshotId());
        return new AnalysisResponse(analysis, proposals.auto(id, request, analysis));
    }

    @PutMapping(value = "/opportunities/{id}/analysis/{analysis}/commercial", consumes = MediaType.APPLICATION_JSON_VALUE)
    Analyses.Workspace commercial(@PathVariable UUID id, @PathVariable UUID analysis, @Valid @RequestBody Analyses.Adjustment request) {
        return analyses.adjust(id, analysis, request);
    }

    @GetMapping("/proposals")
    Proposals.Page proposals(@RequestParam(required = false) Proposals.State status, @RequestParam(defaultValue = "0") int page) {
        return proposals.list(status, page);
    }

    @GetMapping("/proposals/{id}")
    Proposals.View proposal(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page) { return proposals.view(id, page); }

    @PostMapping(value = "/opportunities/{id}/proposals", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Proposals.View create(@PathVariable UUID id, @Valid @RequestBody Proposals.Content request) { return proposals.create(id, request); }

    @PostMapping(value = "/opportunities/{id}/proposals/generate", consumes = MediaType.APPLICATION_JSON_VALUE)
    Proposals.View generate(@PathVariable UUID id, @Valid @RequestBody Proposals.Generate request) { return proposals.generate(id, request); }

    @PatchMapping(value = "/proposals/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    Proposals.View update(@PathVariable UUID id, @Valid @RequestBody Proposals.Edit request) { return proposals.update(id, request); }

    @GetMapping("/intelligence/examples")
    List<ProposalExamples.View> examples() { return examples.list(); }

    @PostMapping(value = "/intelligence/examples", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ProposalExamples.View example(@Valid @RequestBody ProposalExamples.Data request) { return examples.create(request); }

    @PutMapping(value = "/intelligence/examples/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ProposalExamples.View example(@PathVariable UUID id, @Valid @RequestBody ProposalExamples.Update request) { return examples.update(id, request); }

    @DeleteMapping("/intelligence/examples/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @RequestParam int revision) { examples.remove(id, revision); }

    record AnalysisResponse(Analyses.Workspace analysis, Proposals.GenerateResult automatic) {}
}
