package br.dev.valtersilva.eifreela.profile;

import br.dev.valtersilva.eifreela.shared.ApiException;
import br.dev.valtersilva.eifreela.shared.PageView;
import br.dev.valtersilva.eifreela.shared.WebUrl;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.net.URI;
import java.text.Normalizer;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/profile")
@Transactional
class ProfileController {
    private final EntityManager entities;
    private final PortfolioRepository projects;
    private final Clock clock;

    ProfileController(EntityManager entities, PortfolioRepository projects, Clock clock) {
        this.entities = entities;
        this.projects = projects;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    ProfessionalProfile.View get() {
        return entities.find(ProfessionalProfile.class, 1).view();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ProfessionalProfile.View update(@Valid @RequestBody ProfileUpdate update) {
        ProfessionalProfile profile = entities.find(ProfessionalProfile.class, 1);
        checkRevision(update.revision(), profile.view().revision());
        var data = update.data();
        checkLink(data.github(), "https://github.com");
        checkLink(data.website(), null);
        List<ProfessionalProfile.Skill> skills = normalizeSkills(data.skills());
        profile.replace(new ProfessionalProfile.Data(data.name().strip(), data.summary(), data.github(), data.website(),
            data.languages(), data.weeklyHours(), data.workPreferences(), data.minimumBudget(), data.hourlyRate(),
            data.preferredTechnologies(), data.avoidedTechnologies(), data.categories(), skills));
        entities.flush();
        return profile.view();
    }

    @GetMapping("/projects")
    @Transactional(readOnly = true)
    PageView<PortfolioProject.View> projects(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return PageView.from(projects.findAll(PageView.request(page, size, "updatedAt")).map(PortfolioProject::view));
    }

    @PostMapping(value = "/projects", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<PortfolioProject.View> create(@Valid @RequestBody PortfolioProject.Data data) {
        validateProject(data);
        var view = projects.saveAndFlush(new PortfolioProject(data, clock.instant())).view();
        return ResponseEntity.created(URI.create("/api/v1/profile/projects/" + view.id())).body(view);
    }

    @PutMapping(value = "/projects/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    PortfolioProject.View edit(@PathVariable UUID id, @Valid @RequestBody ProjectUpdate update) {
        var project = project(id);
        checkRevision(update.revision(), project.view().revision());
        validateProject(update.data());
        project.replace(update.data(), clock.instant());
        entities.flush();
        return project.view();
    }

    @DeleteMapping("/projects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id, @RequestParam long revision) {
        var project = project(id);
        checkRevision(revision, project.view().revision());
        projects.delete(project);
    }

    private PortfolioProject project(UUID id) {
        return projects.findById(id).orElseThrow(() ->
            new ApiException(HttpStatus.NOT_FOUND, "project_not_found", "Projeto não encontrado."));
    }

    private static void validateProject(PortfolioProject.Data data) {
        checkLink(data.github(), "https://github.com");
        checkLink(data.demo(), null);
    }

    private static void checkLink(String value, String base) {
        if (value != null) {
            WebUrl.normalize(value, base);
        }
    }

    private static void checkRevision(long received, long current) {
        if (received != current) {
            throw new ApiException(HttpStatus.CONFLICT, "stale_revision", "Os dados mudaram. Recarregue antes de salvar.");
        }
    }

    private static List<ProfessionalProfile.Skill> normalizeSkills(List<ProfessionalProfile.Skill> skills) {
        var names = new HashSet<String>();
        return skills.stream().map(skill -> {
            String name = Normalizer.normalize(skill.name(), Normalizer.Form.NFC).strip().replaceAll("(?U)\\s+", " ");
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "duplicate_skill", "Cada competência deve ter um nome único.");
            }
            return new ProfessionalProfile.Skill(name, skill.category(), skill.level(), skill.evidence(),
                skill.notes(), skill.preference());
        }).toList();
    }

    record ProfileUpdate(@NotNull @PositiveOrZero Long revision, @NotNull @Valid ProfessionalProfile.Data data) {}
    record ProjectUpdate(@NotNull @PositiveOrZero Long revision, @NotNull @Valid PortfolioProject.Data data) {}
}

interface PortfolioRepository extends JpaRepository<PortfolioProject, UUID> {}
