package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.intelligence.TechnologyCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class CommercialInsights {
    private static final int MAX_SAMPLE=5000;
    private static final String COHORT="""
        with cohort as (
            select o.id,o.category,s.code as source,
                   (m.score is not null and not m.stale) as evaluated,
                   coalesce(m.score>=? and m.coverage>=?
                     and (a.result#>>'{matching,requirementKnowledge}')::integer>=?
                     and jsonb_array_length(a.result#>'{matching,blockers}')=0
                     and jsonb_array_length(a.result#>'{matching,pending}')=0 and not m.stale,false) as compatible
            from opportunities o join sources s on s.id=o.source_id
            left join latest_matching m on m.opportunity_id=o.id
            left join intelligence_analyses a on a.id=m.id
            where o.first_observed_at>=? and o.first_observed_at<? and (?::text is null or s.code=?)
        ), status as (
            select c.*, coalesce(e.sent,false) as sent, coalesce(e.responded,false) as responded,
                coalesce(e.hired,false) as hired, coalesce(e.completed,false) as completed,
                last.state='NEGOTIATING' as negotiating,
                last.data->>'currency' as currency,(last.data->>'contracted')::numeric as amount,
                exists(select 1 from proposals p join proposal_versions v on v.proposal_id=p.id and v.revision=1
                    where p.opportunity_id=c.id and v.created_at<?) as prepared
            from cohort c left join commercial_applications ca on ca.opportunity_id=c.id
            left join lateral (select bool_or(state='PROPOSAL_SENT') as sent,bool_or(state='CLIENT_RESPONDED') as responded,
                bool_or(state='HIRED') as hired,bool_or(state='COMPLETED') as completed
                from commercial_application_events where application_id=ca.id and transition and recorded_at<?) e on true
            left join lateral (select state,data from commercial_application_events where application_id=ca.id and recorded_at<?
                order by revision desc limit 1) last on true
        )
        """;
    private final JdbcTemplate jdbc;
    private final CommercialData json;
    private final NotificationSettings settings;
    private final java.time.Clock clock;

    CommercialInsights(JdbcTemplate jdbc,CommercialData json,NotificationSettings settings,java.time.Clock clock) {
        this.jdbc=jdbc; this.json=json; this.settings=settings; this.clock=clock;
    }

    @Transactional(readOnly=true)
    public Indicators indicators(LocalDate from,LocalDate to,String source) {
        var config=settings.get().data();
        Period period=period(from,to,config.zone());
        Object[] args={config.minScore(),config.minCoverage(),config.minKnowledge(),period.start(),period.end(),source,source,
            period.end(),period.end(),period.end()};
        var groups=jdbc.query(COHORT+"""
            select case when grouping(source)=0 then 'SOURCE' when grouping(category)=0 then 'CATEGORY' else 'TOTAL' end as group_type,
                   case when grouping(source)=0 then source else category end as label,
                   count(*) as observed,count(*) filter(where evaluated) as evaluated,count(*) filter(where compatible) as compatible,
                   count(*) filter(where prepared) as prepared,count(*) filter(where sent) as sent,
                   count(*) filter(where responded) as responded,count(*) filter(where negotiating) as negotiating,
                   count(*) filter(where hired) as hired,count(*) filter(where completed) as completed,
                   count(*) filter(where hired and (amount is null or currency is null)) as missing_value
            from status group by grouping sets ((),(source),(category))
            order by group_type,observed desc,label
            """,(rs,row) -> new Funnel(rs.getString("group_type"),rs.getString("label"),rs.getLong("observed"),
                rs.getLong("compatible"),rs.getLong("evaluated"),rs.getLong("prepared"),rs.getLong("sent"),rs.getLong("responded"),
                rs.getLong("negotiating"),rs.getLong("hired"),rs.getLong("completed"),rs.getLong("missing_value")),args);
        var contracts=jdbc.query(COHORT+"""
            select currency,count(*) as projects,sum(amount) as total,round(avg(amount),2) as average
            from status where hired and amount is not null and currency is not null group by currency order by currency
            """,(rs,row) -> new Money(rs.getString(1),rs.getLong(2),rs.getBigDecimal(3),rs.getBigDecimal(4)),args);
        var total=groups.stream().filter(entry -> entry.type().equals("TOTAL")).findFirst().orElseThrow();
        return new Indicators(period.from(),period.to(),total,contracts,
            groups.stream().filter(group -> group.type().equals("SOURCE")).toList(),
            groups.stream().filter(group -> group.type().equals("CATEGORY") && group.label()!=null && group.observed()>=3).toList());
    }

    @Transactional(readOnly=true)
    public Market market(LocalDate from,LocalDate to,String source) {
        var period=period(from,to,settings.get().data().zone());
        var raw=jdbc.query("""
            select o.id,o.title,o.description,o.category,s.code,o.budget_min,o.budget_max,o.currency,o.proposal_count,o.first_observed_at
            from opportunities o join sources s on s.id=o.source_id
            where o.first_observed_at>=? and o.first_observed_at<? and (?::text is null or s.code=?)
            order by o.first_observed_at desc,o.id limit 5001
            """,(rs,row) -> new Observation(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getBigDecimal(6),rs.getBigDecimal(7),rs.getString(8),rs.getObject(9,Integer.class),
                CommercialData.instant(rs,"first_observed_at").atZone(period.zone()).toLocalDate()),period.start(),period.end(),source,source);
        var sample=raw.stream().limit(MAX_SAMPLE).toList();
        var technologies=new LinkedHashMap<String,Signal>();
        var required=new LinkedHashMap<String,Signal>();
        var codes=new TreeMap<String,Integer>();
        var categories=new TreeMap<String,Integer>();
        var months=new TreeMap<String,Integer>();
        var budgets=new TreeMap<String,List<BigDecimal>>();
        var competition=new ArrayList<Integer>();
        int withoutBudget=0,withoutCurrency=0,withoutCategory=0,withoutTech=0,mandatoryItems=0;
        for (var observation: sample) {
            codes.merge(observation.source(),1,Integer::sum);
            months.merge(YearMonth.from(observation.day()).toString(),1,Integer::sum);
            if (observation.category()==null || observation.category().isBlank()) withoutCategory++;
            else categories.merge(observation.category(),1,Integer::sum);
            if (observation.min()==null && observation.max()==null) withoutBudget++;
            else if (observation.currency()==null) withoutCurrency++;
            else {
                var amounts=budgets.computeIfAbsent(observation.currency(),ignored -> new ArrayList<>());
                amounts.add(observation.min()!=null?observation.min():observation.max());
                amounts.add(observation.max()!=null?observation.max():observation.min());
            }
            if (observation.competition()!=null) competition.add(observation.competition());
            List<String> terms=TechnologyCatalog.observed(observation.title()+"\n"+observation.description());
            if (terms.isEmpty()) withoutTech++;
            for (String tech:terms) add(technologies,tech,observation,"Menção no anúncio");
            var perListing=new LinkedHashSet<>(TechnologyCatalog.requirements(observation.description()));
            mandatoryItems+=perListing.size();
            for (String requirement:perListing) add(required,TechnologyCatalog.key(requirement),observation,requirement);
        }
        List<Recommendation> recommendations=sample.size()<3 ? List.of() : recommendations(technologies,required,mandatoryItems);
        var budgetRanges=budgets.entrySet().stream().map(entry -> new Budget(entry.getKey(),entry.getValue().size()/2,
            entry.getValue().stream().min(BigDecimal::compareTo).orElseThrow(),entry.getValue().stream().max(BigDecimal::compareTo).orElseThrow())).toList();
        var competitionSummary=competition.isEmpty()?null:new Competition(competition.size(),
            competition.stream().mapToInt(Integer::intValue).min().orElseThrow(),
            competition.stream().mapToInt(Integer::intValue).max().orElseThrow(),
            BigDecimal.valueOf(competition.stream().mapToLong(Integer::longValue).sum()).divide(BigDecimal.valueOf(competition.size()),2,RoundingMode.HALF_UP));
        return new Market(period.from(),period.to(),sample.size(),raw.size()>MAX_SAMPLE,sample.size()<10,
            technologies.values().stream().sorted(Signal.ORDER).limit(15).map(Signal::view).toList(),
            counts(categories),counts(codes),budgetRanges,competitionSummary,
            sample.size()>=10 && months.size()>1?countsByTime(months):List.of(),
            new Missing(withoutBudget,withoutCurrency,sample.size()-competition.size(),withoutCategory,withoutTech),mandatoryItems,recommendations);
    }

    private List<Recommendation> recommendations(Map<String,Signal> technologies,Map<String,Signal> required,int mandatoryItems) {
        JsonNode profile=json.tree(jdbc.queryForObject("select data::text from professional_profile where id=1",String.class));
        var levels=new LinkedHashMap<String,String>();
        for (JsonNode skill:profile.path("skills")) levels.put(TechnologyCatalog.key(skill.path("name").asText()),skill.path("level").asText(""));
        var projects=jdbc.query("select data::text from portfolio_projects order by id limit 250",(rs,row) -> json.tree(rs.getString(1)));
        var result=new ArrayList<Recommendation>();
        for(var entry: technologies.values().stream().filter(signal -> signal.count>=2).sorted(Signal.ORDER).toList()) {
            String key=TechnologyCatalog.key(entry.name);
            String level=levels.get(key);
            List<String> related=projects.stream().filter(p -> p.path("status").isTextual() && !p.path("status").asText().equals("PLANNED")
                && !p.path("implementedFeatures").asText("").isBlank() && !p.path("evidence").asText("").isBlank())
                .filter(p -> {
                    for(JsonNode tech:p.path("technologies")) if (TechnologyCatalog.key(tech.asText()).equals(key)) return true;
                    return false;
                }).map(p -> p.path("name").asText()).limit(4).toList();
            boolean gap=level==null || level.isBlank() || level.equals("LEARNING");
            if (!gap && related.isEmpty()) continue;
            int requirements=gap?required.values().stream().filter(s -> TechnologyCatalog.mentions(s.name,entry.name))
                .mapToInt(s -> s.count).sum():0;
            String action=level==null?"Registrar competência ou confirmar experiência"
                : level.isBlank()?"Confirmar nível de domínio":level.equals("LEARNING")?"Desenvolver a competência e registrar evidências"
                :"Destacar funcionalidades implementadas nas propostas";
            result.add(new Recommendation(entry.name,action,entry.count,requirements,
                requirements==0||mandatoryItems==0?null:percentage(requirements,mandatoryItems),related,entry.examples));
            if(result.size()==8)break;
        }
        if(result.size()<8) required.values().stream().filter(signal -> signal.count>=2)
            .filter(signal -> technologies.values().stream().noneMatch(tech -> TechnologyCatalog.mentions(signal.name,tech.name)))
            .sorted(Signal.ORDER).limit(8-result.size()).forEach(signal -> result.add(new Recommendation(signal.name,
                "Confirmar requisito recorrente e registrar evidência quando aplicável",signal.count,signal.count,null,List.of(),signal.examples)));
        return result;
    }

    private Period period(LocalDate from,LocalDate to,String name) {
        ZoneId zone=ZoneId.of(name);
        LocalDate end=to==null?LocalDate.now(clock.withZone(zone)):to;
        LocalDate begin=from==null?end.minusDays(29):from;
        if(begin.isAfter(end) || java.time.temporal.ChronoUnit.DAYS.between(begin,end)>3660 || end.getYear()>9998 || begin.getYear()<1900) {
            throw CommercialData.error(HttpStatus.BAD_REQUEST,"invalid_period","Escolha um período válido de até dez anos.");
        }
        return new Period(begin,end,zone,CommercialData.time(begin.atStartOfDay(zone).toInstant()),
            CommercialData.time(end.plusDays(1).atStartOfDay(zone).toInstant()));
    }

    private static void add(Map<String,Signal> values,String key,Observation item,String note) {
        Signal signal=values.computeIfAbsent(key,ignored -> new Signal(key));
        signal.count++;
        if (signal.examples.size()<4) signal.examples.add(new Evidence(item.id(),item.title(),note));
    }
    private static List<Count> counts(Map<String,Integer> values) {
        return values.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .limit(15).map(e->new Count(e.getKey(),e.getValue())).toList();
    }
    private static List<Count> countsByTime(Map<String,Integer> values) {
        return values.entrySet().stream().map(e->new Count(e.getKey(),e.getValue())).toList();
    }
    static BigDecimal percentage(long part,long total) {
        return total==0?null:BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(total),1,RoundingMode.HALF_UP);
    }

    private record Period(LocalDate from,LocalDate to,ZoneId zone,java.sql.Timestamp start,java.sql.Timestamp end) {}
    private record Observation(UUID id,String title,String description,String category,String source,BigDecimal min,BigDecimal max,
                               String currency,Integer competition,LocalDate day) {}
    private static final class Signal {
        static final Comparator<Signal> ORDER=Comparator.<Signal>comparingInt(s->s.count).reversed().thenComparing(s->s.name);
        final String name;
        final List<Evidence> examples=new ArrayList<>();
        int count;
        Signal(String name){this.name=name;}
        Occurrence view(){return new Occurrence(name,count,examples);}
    }
    record Funnel(String type,String label,long observed,long compatible,long evaluated,long prepared,long sent,long responded,long negotiating,
                  long hired,long completed,long missingValue) {
        @com.fasterxml.jackson.annotation.JsonProperty public BigDecimal responseRate(){return percentage(responded,sent);}
        @com.fasterxml.jackson.annotation.JsonProperty public BigDecimal hireRate(){return percentage(hired,sent);}
    }
    record Money(String currency,long projects,BigDecimal total,BigDecimal average) {}
    record Indicators(LocalDate from,LocalDate to,Funnel totals,List<Money> contracts,List<Funnel> sources,List<Funnel> categories) {}
    record Evidence(UUID id,String title,String note) {}
    record Occurrence(String name,int count,List<Evidence> evidence) {}
    record Count(String name,int count) {}
    record Budget(String currency,int known,BigDecimal min,BigDecimal max) {}
    record Competition(int known,int min,int max,BigDecimal average) {}
    record Missing(int budget,int currency,int competition,int category,int technology) {}
    record Recommendation(String topic,String action,int observed,int mandatory,BigDecimal potentialCoverage,List<String> projects,List<Evidence> evidence) {}
    record Market(LocalDate from,LocalDate to,int size,boolean truncated,boolean insufficient,List<Occurrence> technologies,
                  List<Count> categories,List<Count> sources,List<Budget> budgets,Competition competition,List<Count> months,
                  Missing missing,int mandatoryItems,List<Recommendation> recommendations) {}
}
