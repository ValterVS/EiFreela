package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.source.Source;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "opportunities")
public class Opportunity {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Source source;
    private String externalId;
    private String originalUrl;
    private String normalizedUrl;
    @Embedded
    private OpportunityData data;
    private Instant firstObservedAt;
    private Instant lastObservedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private boolean favorite;
    private boolean archived;

    @org.hibernate.annotations.Formula("(select m.score from latest_matching m where m.opportunity_id = id and not m.stale)")
    private Integer matchingScore;
    @org.hibernate.annotations.Formula("(select m.coverage from latest_matching m where m.opportunity_id = id and not m.stale)")
    private Integer matchingCoverage;
    @org.hibernate.annotations.Formula("(select m.stale from latest_matching m where m.opportunity_id = id)")
    private Boolean matchingStale;

    protected Opportunity() {}

    public Opportunity(Source source, String externalId, String originalUrl, String normalizedUrl,
                       OpportunityData data, Instant observedAt) {
        this.id = UUID.randomUUID();
        this.source = source;
        this.externalId = externalId;
        this.originalUrl = originalUrl;
        this.normalizedUrl = normalizedUrl;
        this.data = data;
        this.firstObservedAt = observedAt;
        this.lastObservedAt = observedAt;
        this.createdAt = observedAt;
        this.updatedAt = observedAt;
    }

    public boolean observe(String externalId, String originalUrl, String normalizedUrl, OpportunityData merged, Instant now) {
        Instant observation = now.isBefore(lastObservedAt) ? lastObservedAt : now;
        lastObservedAt = observation;
        boolean urlChanged = !this.normalizedUrl.equals(normalizedUrl);
        boolean changed = urlChanged || !Objects.equals(this.externalId, externalId) || !this.data.equals(merged);
        if (changed) {
            if (urlChanged) {
                this.originalUrl = originalUrl;
                this.normalizedUrl = normalizedUrl;
            }
            this.externalId = externalId;
            this.data = merged;
            this.updatedAt = observation;
        }
        return changed;
    }

    public boolean edit(String externalId, String originalUrl, String normalizedUrl, OpportunityData replacement, Instant now) {
        Instant previousObservation = lastObservedAt;
        boolean changed = observe(externalId, originalUrl, normalizedUrl, replacement, now);
        lastObservedAt = previousObservation;
        if (!this.originalUrl.equals(originalUrl)) {
            this.originalUrl = originalUrl;
            updatedAt = now;
            return true;
        }
        return changed;
    }

    public UUID id() {
        return id;
    }

    public String externalId() {
        return externalId;
    }

    public OpportunityData data() {
        return data;
    }

    public Instant lastObservedAt() {
        return lastObservedAt;
    }

    public State state() {
        return new State(externalId, originalUrl, normalizedUrl, data);
    }

    public View view() {
        return new View(id, source.code(), externalId, originalUrl, normalizedUrl, data, firstObservedAt,
            lastObservedAt, createdAt, updatedAt, favorite, archived, matchingScore, matchingCoverage, matchingStale);
    }

    public record State(String externalId, String originalUrl, String normalizedUrl, OpportunityData data) {}

    public record View(UUID id, String sourceCode, String externalId, String originalUrl, String normalizedUrl,
                       OpportunityData data, Instant firstObservedAt, Instant lastObservedAt,
                       Instant createdAt, Instant updatedAt, boolean favorite, boolean archived, Integer matchingScore, Integer matchingCoverage, Boolean matchingStale) {}
}
