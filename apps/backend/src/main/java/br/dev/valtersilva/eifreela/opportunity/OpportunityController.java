package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.shared.ApiException;
import br.dev.valtersilva.eifreela.shared.PageView;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/opportunities")
@Transactional(readOnly = true)
class OpportunityController {
    private final OpportunityRepository opportunities;
    private final SnapshotRepository snapshots;

    OpportunityController(OpportunityRepository opportunities, SnapshotRepository snapshots) {
        this.opportunities = opportunities;
        this.snapshots = snapshots;
    }

    @GetMapping
    PageView<Opportunity.View> list(@Valid @ModelAttribute OpportunityFilters filters,
                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageView.from(opportunities.findAll(filters.specification(), filters.page(page, size)).map(Opportunity::view));
    }

    @PatchMapping(value = "/{id}/organization", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    Opportunity.View organize(@PathVariable UUID id, @RequestBody Organization input) {
        if (input.favorite() == null && input.archived() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "empty_organization", "Informe favorito ou arquivado.");
        }
        if (opportunities.organize(id, input.favorite(), input.archived()) == 0) {
            throw notFound();
        }
        return detail(id);
    }

    record Organization(Boolean favorite, Boolean archived) {}

    @GetMapping("/{id}")
    Opportunity.View detail(@PathVariable UUID id) {
        return opportunities.findById(id).orElseThrow(OpportunityController::notFound).view();
    }

    @GetMapping("/{id}/snapshots")
    PageView<OpportunitySnapshot.View> snapshots(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        if (!opportunities.existsById(id)) {
            throw notFound();
        }
        return PageView.from(snapshots.findByOpportunityId(id, PageView.request(page, size, "observedAt"))
            .map(OpportunitySnapshot::view));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "opportunity_not_found", "Oportunidade não encontrada.");
    }
}
