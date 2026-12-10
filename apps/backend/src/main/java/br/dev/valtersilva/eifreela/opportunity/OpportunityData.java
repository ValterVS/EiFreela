package br.dev.valtersilva.eifreela.opportunity;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Embeddable
public record OpportunityData(
    String title, String description, String category, Instant publishedAt,
    @Enumerated(EnumType.STRING) Status status,
    BigDecimal budgetMin, BigDecimal budgetMax, String currency,
    String deadline, Integer proposalCount, String experienceLevel
) {
    public enum Status { OPEN, CLOSED, UNKNOWN }

    public OpportunityData {
        publishedAt = publishedAt == null ? null : publishedAt.truncatedTo(ChronoUnit.MICROS);
        budgetMin = budgetMin == null ? null : budgetMin.setScale(2);
        budgetMax = budgetMax == null ? null : budgetMax.setScale(2);
    }

    public OpportunityData merge(OpportunityData incoming) {
        return new OpportunityData(incoming.title, incoming.description, fallback(incoming.category, category),
            fallback(incoming.publishedAt, publishedAt), fallback(incoming.status, status),
            fallback(incoming.budgetMin, budgetMin), fallback(incoming.budgetMax, budgetMax),
            fallback(incoming.currency, currency), fallback(incoming.deadline, deadline),
            fallback(incoming.proposalCount, proposalCount), fallback(incoming.experienceLevel, experienceLevel));
    }

    public boolean validBudget() {
        return budgetMin == null || budgetMax == null || budgetMin.compareTo(budgetMax) <= 0;
    }

    private static <T> T fallback(T incoming, T current) {
        return incoming == null ? current : incoming;
    }
}
