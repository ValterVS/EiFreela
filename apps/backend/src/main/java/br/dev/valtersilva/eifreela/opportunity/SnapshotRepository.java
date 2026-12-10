package br.dev.valtersilva.eifreela.opportunity;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SnapshotRepository extends JpaRepository<OpportunitySnapshot, UUID> {
    Page<OpportunitySnapshot> findByOpportunityId(UUID opportunityId, Pageable pageable);
}
