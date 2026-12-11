package br.dev.valtersilva.eifreela.commercial;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class Applications {
    private final JdbcTemplate jdbc;
    private final CommercialData json;
    private final NotificationEvents events;

    Applications(JdbcTemplate jdbc,CommercialData json,NotificationEvents events) {
        this.jdbc=jdbc; this.json=json; this.events=events;
    }

    @Transactional
    public Entry create(UUID opportunity) {
        UUID id=UUID.randomUUID();
        Data data=new Data(null,null,null,null,null,null,null,null,null);
        int inserted=jdbc.update("""
            insert into commercial_applications(id,opportunity_id,revision,state,data)
            select ?,id,1,'SAVED',?::jsonb from opportunities where id=?
            on conflict(opportunity_id) do nothing
            """,id,json.json(data),opportunity);
        if (inserted==0) return forOpportunity(opportunity);
        record(id,1,State.SAVED,true,data);
        return get(id);
    }

    @Transactional
    public Entry update(UUID id,Change update) {
        var current=jdbc.query("""
            select revision,state,opportunity_id from commercial_applications where id=? for update
            """,(rs,row) -> new Current(rs.getInt(1),State.valueOf(rs.getString(2)),rs.getObject(3,UUID.class)),id)
            .stream().findFirst().orElseThrow(Applications::missing);
        if (current.revision()!=update.revision()) throw CommercialData.error(HttpStatus.CONFLICT,"stale_revision","A candidatura mudou. Recarregue a página.");
        State next=update.state();
        if (!allowed(current.state(),next)) throw CommercialData.error(HttpStatus.CONFLICT,"invalid_transition","Registre as etapas comerciais em ordem.");
        if (current.state()!=next && next==State.PROPOSAL_SENT && !update.confirmSent()) {
            throw CommercialData.error(HttpStatus.BAD_REQUEST,"confirm_sent","Confirme que a proposta foi enviada manualmente na plataforma.");
        }
        Data data=update.data();
        checkData(current.opportunityId(),data);
        int revision=current.revision()+1;
        jdbc.update("""
            update commercial_applications set revision=?,state=?,proposal_id=?,proposal_revision=?,reminder_at=?,
                data=?::jsonb,updated_at=clock_timestamp() where id=?
            """,revision,next.name(),data.proposal()==null ? null : data.proposal().id(),
            data.proposal()==null ? null : data.proposal().revision(),CommercialData.time(data.reminder()),
            json.json(data),id);
        record(id,revision,next,next!=current.state(),data);
        if (next==State.NEGOTIATING && next!=current.state()) {
            events.add("negotiation:"+id+":"+revision,NotificationEvents.Kind.NEGOTIATION,current.opportunityId(),id,null,null);
        }
        return get(id);
    }

    static boolean allowed(State current,State next) {
        if (current==next) return true;
        if (Set.of(State.COMPLETED,State.LOST,State.DISCARDED).contains(current)) return false;
        if (next==State.LOST || next==State.DISCARDED) return true;
        return next.ordinal()==current.ordinal()+1 ||
            (current==State.CLIENT_RESPONDED && next==State.HIRED) ||
            (current==State.SAVED && next==State.PROPOSAL_PREPARED);
    }

    private void checkData(UUID opportunity,Data data) {
        if (data.offered()!=null || data.negotiated()!=null || data.contracted()!=null) {
            try {
                if (data.currency()==null) throw new IllegalArgumentException();
                Currency.getInstance(data.currency());
            } catch (IllegalArgumentException ex) {
                throw CommercialData.error(HttpStatus.BAD_REQUEST,"invalid_currency","Informe a moeda ISO dos valores registrados.");
            }
        }
        if (data.proposal()!=null) {
            Boolean match=jdbc.queryForObject("""
                select exists(select 1 from proposal_versions v join proposals p on p.id=v.proposal_id
                    where p.opportunity_id=? and v.proposal_id=? and v.revision=?)
                """,Boolean.class,opportunity,data.proposal().id(),data.proposal().revision());
            if (!Boolean.TRUE.equals(match)) throw CommercialData.error(HttpStatus.BAD_REQUEST,"invalid_proposal","Selecione uma versão da mesma oportunidade.");
        }
    }

    private void record(UUID id,int revision,State state,boolean transition,Data data) {
        jdbc.update("""
            insert into commercial_application_events(application_id,revision,state,transition,data) values (?,?,?,?,?::jsonb)
            """,id,revision,state.name(),transition,json.json(data));
    }

    private static final String SELECT="""
        select a.id,a.opportunity_id,a.revision,a.state,a.updated_at,a.data::text,o.title,s.code as source
        from commercial_applications a join opportunities o on o.id=a.opportunity_id join sources s on s.id=o.source_id
        """;

    List<Entry> list(State state,int page) {
        return jdbc.query(SELECT+"""
            where (?::text is null or a.state=?) order by a.updated_at desc,a.id limit 31 offset ?
            """,this::map,state==null?null:state.name(),state==null?null:state.name(),CommercialData.offset(page,30));
    }

    Entry get(UUID id) {
        return jdbc.query(SELECT+" where a.id=?", this::map,id).stream().findFirst().orElseThrow(Applications::missing);
    }

    Entry forOpportunity(UUID opportunity) {
        return jdbc.query(SELECT+" where a.opportunity_id=?", this::map,opportunity).stream().findFirst().orElseThrow(Applications::missing);
    }

    private Entry map(java.sql.ResultSet rs,int row) throws java.sql.SQLException {
        return new Entry(rs.getObject("id",UUID.class),rs.getObject("opportunity_id",UUID.class),rs.getInt("revision"),
            State.valueOf(rs.getString("state")),rs.getString("title"),rs.getString("source"),
            CommercialData.instant(rs,"updated_at"),json.read(rs.getString("data"),Data.class));
    }

    List<History> history(UUID id,int page) {
        get(id);
        return jdbc.query("""
            select revision,state,transition,recorded_at,data::text
            from commercial_application_events where application_id=? order by revision desc limit 31 offset ?
            """,(rs,row) -> new History(rs.getInt(1),State.valueOf(rs.getString(2)),rs.getBoolean(3),
            CommercialData.instant(rs,"recorded_at"),json.read(rs.getString("data"),Data.class)),id,CommercialData.offset(page,30));
    }

    List<Version> proposalVersions(UUID application) {
        var entry=get(application);
        return jdbc.query("""
            select p.id,v.revision,v.status,v.kind,v.created_at from proposals p join proposal_versions v on p.id=v.proposal_id
            where p.opportunity_id=? order by v.created_at desc,p.id,v.revision desc limit 100
            """,(rs,row) -> new Version(rs.getObject(1,UUID.class),rs.getInt(2),rs.getString(3),rs.getString(4),
            CommercialData.instant(rs,"created_at")),entry.opportunityId());
    }

    @Transactional
    public void remind() {
        var due=jdbc.query("""
            select id,opportunity_id,reminder_at from commercial_applications
            where reminder_at<=clock_timestamp() and state not in ('LOST','DISCARDED','COMPLETED')
            and reminder_dispatched_for is distinct from reminder_at
            order by reminder_at limit 60 for update skip locked
            """,(rs,row) -> new Reminder(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),CommercialData.instant(rs,"reminder_at")));
        due.forEach(reminder -> {
            events.add("reminder:"+reminder.id()+":"+reminder.time(),NotificationEvents.Kind.REMINDER,
                reminder.opportunity(),reminder.id(),null,null);
            jdbc.update("update commercial_applications set reminder_dispatched_for=? where id=?",
                CommercialData.time(reminder.time()),reminder.id());
        });
    }

    private static RuntimeException missing() { return CommercialData.error(HttpStatus.NOT_FOUND,"application_not_found","Candidatura não encontrada."); }
    enum State { SAVED,ANALYZING,PROPOSAL_PREPARED,PROPOSAL_SENT,CLIENT_RESPONDED,NEGOTIATING,HIRED,IN_PROGRESS,COMPLETED,LOST,DISCARDED }
    record ProposalLink(@NotNull UUID id,@NotNull @Min(1) Integer revision) {}
    record Data(@Valid ProposalLink proposal,@PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal offered,
                @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal negotiated,
                @PositiveOrZero @Digits(integer=12,fraction=2) BigDecimal contracted,@Pattern(regexp="[A-Z]{3}") String currency,
                @Min(1) @Max(3650) Integer days,@Size(max=6000) String notes,@Size(max=300) String nextStep,
                @Size(max=400) String lossReason,Instant reminder) {
        Data(ProposalLink proposal,BigDecimal offered,BigDecimal negotiated,BigDecimal contracted,String currency,
             Integer days,String notes,String nextStep,String lossReason) {
            this(proposal,offered,negotiated,contracted,currency,days,notes,nextStep,lossReason,null);
        }
    }
    record Change(@NotNull @Min(1) Integer revision,@NotNull State state,boolean confirmSent,@NotNull @Valid Data data) {}
    record Current(int revision,State state,UUID opportunityId) {}
    record Reminder(UUID id,UUID opportunity,Instant time) {}
    record Entry(UUID id,UUID opportunityId,int revision,State state,String title,String source,Instant updatedAt,Data data) {}
    record History(int revision,State state,boolean transition,Instant at,Data data) {}
    record Version(UUID proposalId,int revision,String status,String kind,Instant at) {}
}
