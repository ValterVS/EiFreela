package br.dev.valtersilva.eifreela.opportunity;

import br.dev.valtersilva.eifreela.shared.PageView;
import br.dev.valtersilva.eifreela.source.Source;
import br.dev.valtersilva.eifreela.source.SourceRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OverviewController {
    private final JdbcTemplate jdbc;
    private final OpportunityRepository opportunities;
    private final SourceRepository sources;

    OverviewController(JdbcTemplate jdbc, OpportunityRepository opportunities, SourceRepository sources) {
        this.jdbc = jdbc;
        this.opportunities = opportunities;
        this.sources = sources;
    }

    @GetMapping("/api/v1/overview")
    @Transactional(readOnly = true)
    Overview view() {
        Counts counts = jdbc.queryForObject("""
            select count(*) as total,
                   count(*) filter (where status = 'OPEN' and not archived) as open,
                   count(*) filter (where favorite and not archived) as favorites
            from opportunities
            """, (rs, row) -> new Counts(rs.getLong("total"), rs.getLong("open"), rs.getLong("favorites")));
        var distribution = jdbc.query("""
            select s.code, count(o.id) as total from sources s left join opportunities o on o.source_id = s.id
            group by s.code order by s.code
            """, (rs, row) -> new SourceCount(rs.getString("code"), rs.getLong("total")));
        var recent = opportunities.findAll(PageView.request(0, 6, "createdAt")).map(Opportunity::view).getContent();
        return new Overview(counts, distribution, recent, sources.findAllByOrderByCode().stream().map(Source::view).toList());
    }

    record Counts(long total, long open, long favorites) {}
    record SourceCount(String code, long total) {}
    record Overview(Counts counts, List<SourceCount> distribution, List<Opportunity.View> recent, List<Source.View> sources) {}
}
