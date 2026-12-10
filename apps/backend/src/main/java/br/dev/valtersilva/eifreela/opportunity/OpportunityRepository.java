package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.source.Source;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;

public interface OpportunityRepository extends JpaRepository<Opportunity, UUID>, JpaSpecificationExecutor<Opportunity> {
    Optional<Opportunity> findBySourceAndExternalId(Source source, String externalId);
    Optional<Opportunity> findBySourceAndNormalizedUrl(Source source, String normalizedUrl);

    @Override
    @EntityGraph(attributePaths = "source")
    Page<Opportunity> findAll(Specification<Opportunity> filters, Pageable pageable);

    @Modifying
    @Query("""
        update Opportunity o set o.favorite = coalesce(:favorite, o.favorite),
            o.archived = coalesce(:archived, o.archived) where o.id = :id
        """)
    int organize(UUID id, Boolean favorite, Boolean archived);
}
