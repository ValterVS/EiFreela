package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.ingestion.ImportRecord.Outcome;
import br.dev.valtersilva.eifreela.opportunity.Opportunity;
import br.dev.valtersilva.eifreela.opportunity.OpportunityData;
import br.dev.valtersilva.eifreela.opportunity.OpportunityRepository;
import br.dev.valtersilva.eifreela.opportunity.OpportunitySnapshot;
import br.dev.valtersilva.eifreela.opportunity.SnapshotRepository;
import br.dev.valtersilva.eifreela.shared.ApiException;
import br.dev.valtersilva.eifreela.shared.WebUrl;
import br.dev.valtersilva.eifreela.source.Source;
import br.dev.valtersilva.eifreela.source.SourceRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ImportService {
    private final SourceRepository sources;
    private final OpportunityRepository opportunities;
    private final SnapshotRepository snapshots;
    private final ImportRecordRepository records;
    private final Clock clock;

    ImportService(SourceRepository sources, OpportunityRepository opportunities, SnapshotRepository snapshots,
                  ImportRecordRepository records, Clock clock) {
        this.sources = sources;
        this.opportunities = opportunities;
        this.snapshots = snapshots;
        this.records = records;
        this.clock = clock;
    }

    @Transactional
    public Result ingest(ImportCandidate candidate) {
        // Both identity lookups and writes must share the same lock for a source.
        Source source = sources.lockByCode(candidate.sourceCode()).orElseThrow(() ->
            new ApiException(HttpStatus.BAD_REQUEST, "unknown_source", "Selecione uma origem válida."));
        source.requireAllowed(candidate.method());
        String normalizedUrl = WebUrl.normalize(candidate.originalUrl(), source.view().baseUrl());
        validateText(candidate);
        validateCurrency(candidate.data().currency());
        Opportunity existing = findExisting(source, candidate.externalId(), normalizedUrl);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        OpportunityData data = candidate.data();
        if (existing != null) {
            validateCurrencyChange(existing.data(), data);
            data = existing.data().merge(data);
        }
        validateBudget(data);

        Opportunity opportunity;
        Outcome outcome;
        if (existing == null) {
            opportunity = opportunities.save(new Opportunity(source, candidate.externalId(), candidate.originalUrl(),
                normalizedUrl, data, now));
            outcome = Outcome.CREATED;
        } else {
            opportunity = existing;
            String externalId = candidate.externalId() == null ? existing.externalId() : candidate.externalId();
            boolean changed = existing.observe(externalId, candidate.originalUrl(), normalizedUrl, data, now);
            outcome = changed ? Outcome.UPDATED : Outcome.DUPLICATE;
        }
        if (outcome != Outcome.DUPLICATE) {
            snapshots.save(new OpportunitySnapshot(opportunity));
        }
        ImportRecord record = records.save(new ImportRecord(source, candidate.method(), now, outcome, null));
        return new Result(record.id(), outcome, opportunity.view());
    }

    @Transactional
    public Opportunity.View edit(UUID id, ImportCandidate candidate, Instant expectedUpdate) {
        Source source = sources.lockByCode(candidate.sourceCode()).orElseThrow(() ->
            new ApiException(HttpStatus.BAD_REQUEST, "unknown_source", "Selecione uma origem válida."));
        Opportunity opportunity = opportunities.findById(id).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "opportunity_not_found", "Oportunidade não encontrada."));
        var current = opportunity.view();
        if (!current.sourceCode().equals(source.code())) {
            throw new ApiException(HttpStatus.CONFLICT, "source_mismatch", "A origem de uma oportunidade não pode mudar.");
        }
        if (!current.updatedAt().equals(expectedUpdate)) {
            throw new ApiException(HttpStatus.CONFLICT, "stale_revision", "A oportunidade mudou. Recarregue antes de salvar.");
        }
        String url = WebUrl.normalize(candidate.originalUrl(), source.view().baseUrl());
        validateText(candidate);
        validateCurrency(candidate.data().currency());
        validateBudget(candidate.data());
        boolean urlConflict = opportunities.findBySourceAndNormalizedUrl(source, url)
            .filter(found -> !found.id().equals(id)).isPresent();
        boolean idConflict = candidate.externalId() != null
            && opportunities.findBySourceAndExternalId(source, candidate.externalId())
                .filter(found -> !found.id().equals(id)).isPresent();
        if (urlConflict || idConflict) {
            throw new ApiException(HttpStatus.CONFLICT, "identity_conflict", "O identificador ou o link pertence a outra oportunidade.");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (opportunity.edit(candidate.externalId(), candidate.originalUrl(), url, candidate.data(), now)) {
            snapshots.save(new OpportunitySnapshot(opportunity, now));
        }
        return opportunity.view();
    }

    private static void validateBudget(OpportunityData data) {
        if (!data.validBudget()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_budget", "O orçamento mínimo deve ser menor ou igual ao máximo.");
        }
    }

    private static void validateText(ImportCandidate candidate) {
        OpportunityData data = candidate.data();
        boolean invalid = Stream.of(candidate.externalId(), data.title(), data.description(), data.category(),
                data.deadline(), data.experienceLevel())
            .anyMatch(value -> value != null && value.indexOf(0) >= 0);
        if (invalid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_text", "O texto contém um caractere inválido.");
        }
    }

    private static void validateCurrencyChange(OpportunityData current, OpportunityData incoming) {
        boolean changed = current.currency() != null && incoming.currency() != null
            && !current.currency().equals(incoming.currency());
        if (changed && ((current.budgetMin() != null && incoming.budgetMin() == null)
            || (current.budgetMax() != null && incoming.budgetMax() == null))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "currency_budget_mismatch",
                "Ao mudar a moeda, informe todos os valores de orçamento já conhecidos.");
        }
    }

    private static void validateCurrency(String code) {
        if (code != null) {
            try {
                Currency.getInstance(code);
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_currency", "Informe um código de moeda ISO 4217 válido.");
            }
        }
    }

    private Opportunity findExisting(Source source, String externalId, String url) {
        Opportunity byId = externalId == null ? null : opportunities.findBySourceAndExternalId(source, externalId).orElse(null);
        Opportunity byUrl = opportunities.findBySourceAndNormalizedUrl(source, url).orElse(null);
        if (byUrl == null) {
            return byId;
        }
        if ((byId != null && !byId.id().equals(byUrl.id()))
            || (externalId != null && byUrl.externalId() != null && !externalId.equals(byUrl.externalId()))) {
            throw new ApiException(HttpStatus.CONFLICT, "identity_conflict", "O identificador e o link entram em conflito com dados existentes.");
        }
        return byUrl;
    }

    record Result(UUID importId, Outcome outcome, Opportunity.View opportunity) {}
}
