package br.dev.valtersilva.eifreela.profile;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
class ProfessionalProfile {
    @Id
    private Integer id;
    @Version
    private long revision;
    @JdbcTypeCode(SqlTypes.JSON)
    private Data data;

    protected ProfessionalProfile() {}

    View view() { return new View(revision, data); }
    void replace(Data updated) { data = updated; }

    record View(long revision, Data data) {}

    record Data(
        @NotBlank @Size(max = 160) String name,
        @Size(max = 4000) String summary,
        @Size(max = 1500) String github,
        @Size(max = 1500) String website,
        @NotNull @Size(max = 20) List<@NotNull @Valid Language> languages,
        @Min(0) @Max(168) Integer weeklyHours,
        @Size(max = 2000) String workPreferences,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal minimumBudget,
        @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal hourlyRate,
        @NotNull @Size(max = 50) List<@NotBlank @Size(max = 100) String> preferredTechnologies,
        @NotNull @Size(max = 50) List<@NotBlank @Size(max = 100) String> avoidedTechnologies,
        @NotNull @Size(max = 50) List<@NotBlank @Size(max = 100) String> categories,
        @NotNull @Size(max = 80) List<@NotNull @Valid Skill> skills
    ) {}

    record Language(@NotBlank @Size(max = 100) String name, @NotBlank @Size(max = 80) String level) {}

    record Skill(@NotBlank @Size(max = 100) String name, @Size(max = 100) String category,
                 Level level, Evidence evidence, @Size(max = 600) String notes, Preference preference) {}

    enum Level { LEARNING, BASIC, INTERMEDIATE, ADVANCED, EXPERT }
    enum Evidence { SELF_REPORTED, VERIFIED }
    enum Preference { PREFER, NEUTRAL, AVOID }
}
