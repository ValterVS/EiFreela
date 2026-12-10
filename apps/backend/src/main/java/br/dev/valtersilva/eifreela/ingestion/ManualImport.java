package br.dev.valtersilva.eifreela.ingestion;

import br.dev.valtersilva.eifreela.opportunity.OpportunityData;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

public record ManualImport(
    @NotBlank @Size(max = 24) @Pattern(regexp = "[a-zA-Z0-9-]+") String sourceCode,
    @Size(max = 120) String externalId,
    @NotBlank @Size(max = 1500) String originalUrl,
    @NotBlank @Size(max = 200) String title,
    @NotBlank @Size(max = 12000) String description,
    @Size(max = 120) String category,
    Instant publishedAt,
    OpportunityData.Status status,
    @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal budgetMin,
    @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal budgetMax,
    @Pattern(regexp = "[a-zA-Z]{3}") String currency,
    @Size(max = 120) String deadline,
    @PositiveOrZero Integer proposalCount,
    @Size(max = 80) String experienceLevel
) {
    ImportCandidate normalize() {
        return new ImportCandidate(
            sourceCode.strip().toLowerCase(Locale.ROOT),
            ImportMethod.MANUAL,
            optional(externalId),
            originalUrl.strip(),
            new OpportunityData(title.strip(), description.strip(), optional(category), publishedAt, status,
                budgetMin, budgetMax, currency == null ? null : currency.toUpperCase(Locale.ROOT),
                optional(deadline), proposalCount, optional(experienceLevel))
        );
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
