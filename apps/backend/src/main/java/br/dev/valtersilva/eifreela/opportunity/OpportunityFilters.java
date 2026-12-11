package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.shared.ApiException;
import br.dev.valtersilva.eifreela.shared.PageView;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

record OpportunityFilters(
    @Size(max = 200) String q, @Size(max = 24) String source, @Size(max = 120) String category,
    OpportunityData.Status status, @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal minBudget,
    @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal maxBudget, Boolean archived, Boolean favorite,
    @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{3}") String currency, Order order,
    @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(100) Integer minMatch,
    @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(100) Integer minCoverage
) {
    enum Order { OBSERVED, PUBLISHED, UPDATED, MATCHING }

    PageRequest page(int page, int size) {
        String attribute = switch (order == null ? Order.OBSERVED : order) {
            case OBSERVED -> "lastObservedAt";
            case PUBLISHED -> "data.publishedAt";
            case UPDATED -> "updatedAt";
            case MATCHING -> "matchingScore";
        };
        var validated = PageView.request(page, size, attribute);
        return order == Order.PUBLISHED || order == Order.MATCHING ? PageRequest.of(page, size) : validated;
    }

    Specification<Opportunity> specification() {
        if (minBudget != null && maxBudget != null && minBudget.compareTo(maxBudget) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_budget", "O orçamento mínimo deve ser menor ou igual ao máximo.");
        }
        return (root, query, cb) -> {
            var data = root.get("data");
            var terms = new ArrayList<Predicate>();
            terms.add(cb.equal(root.get("archived"), Boolean.TRUE.equals(archived)));
            if (favorite != null) terms.add(cb.equal(root.get("favorite"), favorite));
            if (source != null && !source.isBlank()) terms.add(cb.equal(root.get("source").get("code"), source.strip()));
            if (category != null && !category.isBlank()) {
                terms.add(cb.equal(cb.lower(data.get("category")), category.strip().toLowerCase(Locale.ROOT)));
            }
            if (status != null) terms.add(status == OpportunityData.Status.UNKNOWN
                ? cb.or(cb.isNull(data.get("status")), cb.equal(data.get("status"), status))
                : cb.equal(data.get("status"), status));
            if (q != null && !q.isBlank()) {
                String escaped = q.strip().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
                String pattern = "%" + escaped + "%";
                terms.add(cb.or(cb.like(cb.lower(data.get("title")), pattern, '!'),
                    cb.like(cb.lower(data.get("description")), pattern, '!')));
            }
            if (minBudget != null) terms.add(cb.ge(cb.coalesce(data.get("budgetMax"), data.get("budgetMin")), minBudget));
            if (maxBudget != null) terms.add(cb.le(cb.coalesce(data.get("budgetMin"), data.get("budgetMax")), maxBudget));
            if (currency != null) terms.add(cb.equal(data.get("currency"), currency));
            if (order == Order.PUBLISHED && query != null && query.getResultType() != Long.class) {
                var date = data.<java.time.Instant>get("publishedAt");
                query.orderBy(cb.asc(cb.<Integer>selectCase().when(cb.isNull(date), 1).otherwise(0)),
                    cb.desc(date), cb.asc(root.get("id")));
            }
            if (minMatch != null) terms.add(cb.ge(root.get("matchingScore"), minMatch));
            if (minCoverage != null) terms.add(cb.ge(root.get("matchingCoverage"), minCoverage));
            if (order == Order.MATCHING && query != null && query.getResultType() != Long.class) {
                var score = root.<Integer>get("matchingScore");
                query.orderBy(cb.asc(cb.<Integer>selectCase().when(cb.isNull(score), 1).otherwise(0)),
                    cb.desc(score), cb.desc(root.get("matchingCoverage")), cb.asc(root.get("id")));
            }
            return cb.and(terms.toArray(Predicate[]::new));
        };
    }
}
