package br.dev.valtersilva.eifreela.source;

import br.dev.valtersilva.eifreela.ingestion.ImportMethod;
import br.dev.valtersilva.eifreela.shared.ApiException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;

@Entity
@Table(name = "sources")
public class Source {
    @Id
    private UUID id;
    private String code;
    private String name;
    private String baseUrl;
    @Enumerated(EnumType.STRING)
    private Type type;
    @Enumerated(EnumType.STRING)
    private Feasibility feasibility;
    @Enumerated(EnumType.STRING)
    private OperationalStatus operationalStatus;
    private Instant createdAt;
    private Instant updatedAt;

    protected Source() {}

    public String code() {
        return code;
    }

    public void requireAllowed(ImportMethod method) {
        if (method == ImportMethod.AUTOMATED &&
            (operationalStatus != OperationalStatus.AUTOMATED || feasibility != Feasibility.APPROVED)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "automation_disabled", "A captura automática está desabilitada.");
        }
    }

    public View view() {
        return new View(code, name, baseUrl, type, feasibility, operationalStatus, createdAt, updatedAt);
    }

    public enum Type { PLATFORM, MANUAL }
    public enum Feasibility { APPROVED, APPROVED_WITH_RESERVATIONS, BLOCKED, UNVERIFIED }
    public enum OperationalStatus { MANUAL_ONLY, AUTOMATED }

    public record View(String code, String name, String baseUrl, Type type, Feasibility feasibility,
                       OperationalStatus operationalStatus, Instant createdAt, Instant updatedAt) {}
}
