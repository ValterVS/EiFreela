package br.dev.valtersilva.eifreela.profile;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "portfolio_projects")
class PortfolioProject {
    @Id
    private UUID id;
    @Version
    private Long revision;
    @JdbcTypeCode(SqlTypes.JSON)
    private Data data;
    private Instant createdAt;
    private Instant updatedAt;

    protected PortfolioProject() {}

    PortfolioProject(Data data, Instant now) {
        id = UUID.randomUUID();
        this.data = data;
        createdAt = now;
        updatedAt = now;
    }

    void replace(Data updated, Instant now) {
        data = updated;
        updatedAt = now.isBefore(updatedAt) ? updatedAt : now;
    }

    View view() { return new View(id, revision, data, createdAt, updatedAt); }

    record View(UUID id, long revision, Data data, Instant createdAt, Instant updatedAt) {}

    record Data(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 350) String summary,
        @Size(max = 6000) String description,
        Status status,
        @NotNull @Size(max = 50) List<@NotBlank @Size(max = 100) String> technologies,
        @Size(max = 4000) String implementedFeatures,
        @Size(max = 4000) String plannedFeatures,
        @Size(max = 1500) String github,
        @Size(max = 1500) String demo,
        @Size(max = 4000) String evidence,
        @Size(max = 3000) String notes
    ) {}

    enum Status { PLANNED, IN_PROGRESS, COMPLETED, PAUSED }
}
