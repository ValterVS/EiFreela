package br.dev.valtersilva.eifreela.opportunity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "opportunity_snapshots")
public class OpportunitySnapshot {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Opportunity opportunity;
    private Instant observedAt;
    @JdbcTypeCode(SqlTypes.JSON)
    private Opportunity.State state;

    protected OpportunitySnapshot() {}

    public OpportunitySnapshot(Opportunity opportunity) {
        this(opportunity, opportunity.lastObservedAt());
    }

    public OpportunitySnapshot(Opportunity opportunity, Instant recordedAt) {
        this.id = UUID.randomUUID();
        this.opportunity = opportunity;
        this.observedAt = recordedAt;
        this.state = opportunity.state();
    }

    public View view() {
        return new View(id, observedAt, state);
    }

    public record View(UUID id, Instant observedAt, Opportunity.State state) {}
}
