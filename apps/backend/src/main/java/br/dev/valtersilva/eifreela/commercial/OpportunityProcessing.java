package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.intelligence.ProcessingAnalysis;
import br.dev.valtersilva.eifreela.shared.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class OpportunityProcessing {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ProcessingAnalysis analysis;
    private final NotificationSettings settings;
    private final NotificationEvents events;

    OpportunityProcessing(JdbcTemplate jdbc, TransactionTemplate tx, ProcessingAnalysis analysis,
                          NotificationSettings settings, NotificationEvents events) {
        this.jdbc = jdbc; this.tx = tx; this.analysis = analysis; this.settings = settings; this.events = events;
    }

    void run() {
        // Claim individually so a later job is never leased while waiting for an earlier one.
        for (int i=0; i<8; i++) {
            Job job = tx.execute(status -> claim());
            if (job == null) return;
            try {
                ProcessingAnalysis.Result result = analysis.evaluate(job.opportunityId(),job.snapshotId());
                tx.executeWithoutResult(status -> complete(job,result));
            } catch (ApiException ex) {
                if (ex.code().equals("stale_analysis")) finish(job,"SUPERSEDED",null);
                else finish(job, job.attempts() >= 3 ? "FAILED" : "PENDING", "local_analysis_error");
            } catch (RuntimeException ex) {
                finish(job,job.attempts() >= 3 ? "FAILED" : "PENDING","local_analysis_error");
            }
        }
    }

    private Job claim() {
        jdbc.update("""
            update commercial_processing set state='FAILED',error_code='lease_expired',lease_until=null
            where state='RUNNING' and lease_until<=clock_timestamp() and attempts>=3
            """);
        return jdbc.query("""
            with chosen as (select snapshot_id from commercial_processing
                where (state='PENDING' and available_at<=clock_timestamp())
                   or (state='RUNNING' and lease_until<=clock_timestamp())
                order by available_at,snapshot_id limit 1 for update skip locked)
            update commercial_processing p set state='RUNNING',attempts=p.attempts+1,
                lease_until=clock_timestamp()+interval '2 minutes',error_code=null
            from chosen where p.snapshot_id=chosen.snapshot_id returning p.snapshot_id,p.opportunity_id,p.attempts
            """, (rs,row) -> new Job(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getInt(3)))
            .stream().findFirst().orElse(null);
    }

    private void complete(Job job, ProcessingAnalysis.Result result) {
        if (result == null) { finish(job,"SUPERSEDED",null); return; }
        var info = jdbc.queryForObject("""
            select o.archived,o.status,o.category,s.code,
                exists(select 1 from opportunity_snapshots h where h.opportunity_id=o.id and h.id<>?) as updated,
                (o.favorite or exists(select 1 from commercial_applications ca where ca.opportunity_id=o.id)) as watched
            from opportunities o join sources s on s.id=o.source_id where o.id=?
            """, (rs,row) -> new Info(rs.getBoolean("archived"),rs.getString("status"),rs.getString("category"),
                rs.getString("code"),rs.getBoolean("updated"),rs.getBoolean("watched")),job.snapshotId(),job.opportunityId());
        var config = settings.get().data();
        boolean open = info != null && !info.archived() && !"CLOSED".equals(info.status());
        boolean allowed = open && config.allowed(info.source(),info.category());
        boolean relevant = allowed && !result.blocked() && !result.pending()
            && config.relevant(result.score(),result.coverage(),result.knowledge());
        boolean review = allowed && !result.analyzedWithAi() && !result.blocked()
            && (relevant || result.score() == null || result.pending() || result.knowledge() == null
                || result.knowledge() < config.minKnowledge());
        if (finish(job,review ? "REVIEW" : "DONE",null) == 0) return;
        if (relevant && !info.updated()) add(job,NotificationEvents.Kind.RELEVANT);
        if (review) add(job,NotificationEvents.Kind.REVIEW);
        if (open && info.updated() && info.watched()) add(job,NotificationEvents.Kind.UPDATED);
    }

    private int finish(Job job,String status,String error) {
        return jdbc.update("""
            update commercial_processing set state=?,error_code=?,lease_until=null,
                available_at=case when ?='PENDING' then clock_timestamp()+attempts*interval '1 minute' else available_at end
            where snapshot_id=? and state='RUNNING' and attempts=?
            """,status,error,status,job.snapshotId(),job.attempts());
    }

    private void add(Job job,NotificationEvents.Kind kind) {
        events.add("snapshot:"+job.snapshotId()+":"+kind,kind,job.opportunityId(),null,null,null);
    }

    List<Status> list(String state,int page) {
        return jdbc.query("""
            select p.snapshot_id,p.opportunity_id,p.state,p.created_at,p.attempts,p.error_code,o.title
            from commercial_processing p join opportunities o on o.id=p.opportunity_id
            where (?::text is null or p.state=?)
            order by p.created_at desc,p.snapshot_id desc limit 31 offset ?
            """, (rs,row) -> new Status(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),
                CommercialData.instant(rs,"created_at"),rs.getInt("attempts"),rs.getString("error_code"),rs.getString("title")),
            state,state,CommercialData.offset(page,30));
    }

    private record Job(UUID snapshotId, UUID opportunityId, int attempts) {}
    private record Info(boolean archived,String status,String category,String source,boolean updated,boolean watched) {}
    record Status(UUID snapshotId,UUID opportunityId,String state,Instant createdAt,int attempts,String errorCode,String title) {}
}
