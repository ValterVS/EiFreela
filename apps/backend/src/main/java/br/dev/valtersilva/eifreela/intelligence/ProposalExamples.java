package br.dev.valtersilva.eifreela.intelligence;

import static br.dev.valtersilva.eifreela.intelligence.IntelligenceSettings.problem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class ProposalExamples {
    private final JdbcTemplate jdbc;
    private final IntelligenceSettings json;

    ProposalExamples(JdbcTemplate jdbc, IntelligenceSettings json) { this.jdbc = jdbc; this.json = json; }

    List<View> list() {
        return jdbc.query("select id, revision, data::text from proposal_examples order by data->>'title', id", (rs, row) ->
            new View(rs.getObject("id", UUID.class), rs.getInt("revision"),
                json.fromTree(json.tree(rs.getString("data")), Data.class)));
    }

    synchronized View create(Data data) {
        UUID id = UUID.randomUUID();
        int rows = jdbc.update("""
            insert into proposal_examples (id, data)
            select ?, ?::jsonb where (select count(*) from proposal_examples) < 100
            """, id, json.write(data));
        if (rows != 1) throw problem(HttpStatus.BAD_REQUEST, "example_limit", "O limite local é de 100 exemplos.");
        return new View(id, 0, data);
    }

    View update(UUID id, Update request) {
        int changed = jdbc.update("update proposal_examples set revision = revision + 1, data = ?::jsonb where id = ? and revision = ?",
            json.write(request.data()), id, request.revision());
        if (changed != 1) throw conflict();
        return new View(id, request.revision() + 1, request.data());
    }

    void remove(UUID id, int revision) {
        if (jdbc.update("delete from proposal_examples where id = ? and revision = ?", id, revision) != 1) throw conflict();
    }

    List<String> select(IntelligenceSettings.Language language, List<String> technologies) {
        return list().stream().filter(example -> example.data().approved() && example.data().language() == language)
            .sorted(Comparator.<View>comparingInt(example -> relevance(example.data(), technologies)).reversed()
                .thenComparing(example -> !example.data().preferred()))
            .limit(2).map(example -> Extraction.redact(example.data().text()).strip()).filter(text -> !text.isEmpty())
            .map(text -> text.substring(0, Math.min(1200, text.length()))).toList();
    }

    private static int relevance(Data example, List<String> technologies) {
        return (int) technologies.stream().filter(technology -> Matching.mentions(example.tags(), technology)).count();
    }

    private static RuntimeException conflict() {
        return problem(HttpStatus.CONFLICT, "stale_revision", "O exemplo mudou ou foi removido. Recarregue a página.");
    }

    record Data(@NotBlank @Size(max = 150) String title, @NotBlank @Size(max = 4000) String text,
                @NotNull IntelligenceSettings.Language language, @Size(max = 250) String tags,
                boolean approved, boolean preferred) {}
    record Update(@NotNull @PositiveOrZero Integer revision, @NotNull @Valid Data data) {}
    record View(UUID id, int revision, Data data) {}
}
