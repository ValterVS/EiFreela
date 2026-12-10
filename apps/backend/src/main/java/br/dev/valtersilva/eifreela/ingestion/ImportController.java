package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.ingestion.ImportRecord.Outcome;
import br.dev.valtersilva.eifreela.shared.ApiException;
import br.dev.valtersilva.eifreela.source.SourceRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import br.dev.valtersilva.eifreela.opportunity.Opportunity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import java.net.URI;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ImportController {
    private static final Logger LOG = LoggerFactory.getLogger(ImportController.class);

    private final ImportService service;
    private final SourceRepository sources;
    private final ImportRecordRepository records;
    private final Clock clock;

    ImportController(ImportService service, SourceRepository sources, ImportRecordRepository records, Clock clock) {
        this.service = service;
        this.sources = sources;
        this.records = records;
        this.clock = clock;
    }

    @PostMapping(value = "/api/v1/opportunities/import", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ImportService.Result> manual(@Valid @RequestBody ManualImport request) {
        ImportCandidate candidate = request.normalize();
        ImportService.Result result;
        try {
            result = service.ingest(candidate);
        } catch (ApiException ex) {
            auditFailure(candidate, ex.code());
            throw ex;
        } catch (DataAccessException | TransactionException ex) {
            auditFailure(candidate, "persistence_error");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "persistence_error", "A importação está indisponível no momento.");
        }

        if (result.outcome() == Outcome.CREATED) {
            return ResponseEntity.created(URI.create("/api/v1/opportunities/" + result.opportunity().id())).body(result);
        }
        return ResponseEntity.ok(result);
    }

    @PutMapping(value = "/api/v1/opportunities/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    Opportunity.View edit(@PathVariable UUID id, @Valid @RequestBody ManualEdit edit) {
        return service.edit(id, edit.data().normalize(), edit.expectedUpdate());
    }

    record ManualEdit(@NotNull Instant expectedUpdate, @NotNull @Valid ManualImport data) {}

    private void auditFailure(ImportCandidate candidate, String code) {
        // This is outside the ingestion transaction, which has already rolled back.
        try {
            sources.findByCode(candidate.sourceCode()).ifPresent(source ->
                records.save(new ImportRecord(source, candidate.method(), clock.instant(), Outcome.FAILED, code)));
        } catch (DataAccessException | TransactionException ex) {
            LOG.warn("Could not persist import failure audit");
        }
    }
}
