package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.source.Source;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "import_records")
class ImportRecord {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Source source;
    @Enumerated(EnumType.STRING)
    private ImportMethod method;
    private Instant importedAt;
    @Enumerated(EnumType.STRING)
    private Outcome outcome;
    private int receivedCount;
    private int newCount;
    private int updatedCount;
    private int duplicateCount;
    private String errorCode;

    protected ImportRecord() {}

    ImportRecord(Source source, ImportMethod method, Instant importedAt, Outcome outcome, String errorCode) {
        this.id = UUID.randomUUID();
        this.source = source;
        this.method = method;
        this.importedAt = importedAt;
        this.outcome = outcome;
        this.receivedCount = 1;
        this.newCount = outcome == Outcome.CREATED ? 1 : 0;
        this.updatedCount = outcome == Outcome.UPDATED ? 1 : 0;
        this.duplicateCount = outcome == Outcome.DUPLICATE ? 1 : 0;
        this.errorCode = errorCode;
    }

    UUID id() {
        return id;
    }

    enum Outcome { CREATED, UPDATED, DUPLICATE, FAILED }
}
