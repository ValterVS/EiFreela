package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.source.Source;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OpportunityRepository extends JpaRepository<Opportunity, UUID> {
    Optional<Opportunity> findBySourceAndExternalId(Source source, String externalId);
    Optional<Opportunity> findBySourceAndNormalizedUrl(Source source, String normalizedUrl);

    @Override
    @EntityGraph(attributePaths = "source")
    Page<Opportunity> findAll(Pageable pageable);
}
