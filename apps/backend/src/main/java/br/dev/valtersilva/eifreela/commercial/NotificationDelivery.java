package br.dev.valtersilva.eifreela.commercial;

import br.dev.valtersilva.eifreela.intelligence.ProcessingAnalysis;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
class NotificationDelivery {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final NotificationEvents events;
    private final NotificationSettings settings;
    private final TelegramTransport telegram;
    private final Clock clock;

    NotificationDelivery(JdbcTemplate jdbc,TransactionTemplate tx,NotificationEvents events,NotificationSettings settings,
                         TelegramTransport telegram,Clock clock) {
        this.jdbc=jdbc; this.tx=tx; this.events=events; this.settings=settings; this.telegram=telegram; this.clock=clock;
    }

    boolean configured() { return telegram.configured(); }

    void run() {
        var config=settings.get().data();
        List<NotificationEvents.Entry> batch=tx.execute(state -> claim(config));
        if (batch.isEmpty()) return;
        if (config.mode()==NotificationSettings.Mode.DIGEST) send(batch,true);
        else batch.forEach(entry -> send(List.of(entry),false));
    }

    private List<NotificationEvents.Entry> claim(NotificationSettings.Data config) {
        jdbc.update("""
            update commercial_notifications set telegram_state='UNCERTAIN',lease_until=null,error_code='delivery_interrupted'
            where telegram_state='CLAIMED' and lease_until<=clock_timestamp()
            """);
        var batch=new ArrayList<NotificationEvents.Entry>();
        Instant now=clock.instant();
        for (var entry : events.pending()) {
            if (!telegram.configured() || !eligible(config,entry)) {
                jdbc.update("update commercial_notifications set telegram_state='SKIPPED' where id=?",entry.id());
                continue;
            }
            Instant due=dueAt(entry.createdAt(),now,config);
            if (due.isAfter(now)) {
                jdbc.update("update commercial_notifications set next_attempt=? where id=?",CommercialData.time(due),entry.id());
                continue;
            }
            jdbc.update("""
                update commercial_notifications set telegram_state='CLAIMED',attempts=attempts+1,
                    lease_until=clock_timestamp()+interval '2 minutes' where id=?
                """,entry.id());
            batch.add(entry);
            if (batch.size()==5) break;
        }
        return batch;
    }

    static boolean eligible(NotificationSettings.Data config,NotificationEvents.Entry event) {
        if (!config.telegram() || !config.allowed(event.sourceCode(),event.category())) return false;
        if (event.kind()==NotificationEvents.Kind.SUMMARY) return config.summaries();
        if (event.kind()==NotificationEvents.Kind.RELEVANT) {
            return event.blockers()!=null && event.blockers()==0 && event.pending()!=null && event.pending()==0
                && config.relevant(event.score(),event.coverage(),event.knowledge());
        }
        return true;
    }

    static Instant dueAt(Instant created,Instant now,NotificationSettings.Data config) {
        ZoneId zone=ZoneId.of(config.zone());
        var start=created.atZone(zone);
        Instant due=created;
        if (config.mode()==NotificationSettings.Mode.DIGEST) {
            due=start.toLocalDate().atTime(config.digestTime()).atZone(zone).toInstant();
            if (due.isBefore(created)) due=start.toLocalDate().plusDays(1).atTime(config.digestTime()).atZone(zone).toInstant();
        }
        if (now.isAfter(due)) due=now;
        var local=due.atZone(zone);
        LocalTime time=local.toLocalTime();
        LocalTime quietStart=config.quietStart();
        LocalTime quietEnd=config.quietEnd();
        boolean overnight=quietStart.isAfter(quietEnd);
        boolean quiet=overnight ? !time.isBefore(quietStart) || time.isBefore(quietEnd)
            : !quietStart.equals(quietEnd) && !time.isBefore(quietStart) && time.isBefore(quietEnd);
        if (!quiet) return due;
        var day=overnight && !time.isBefore(quietStart) ? local.toLocalDate().plusDays(1) : local.toLocalDate();
        return day.atTime(quietEnd).atZone(zone).toInstant();
    }

    private void send(List<NotificationEvents.Entry> batch,boolean digest) {
        var current=settings.get().data();
        var sendable=batch.stream().filter(e -> telegram.configured() && eligible(current,e)).toList();
        batch.stream().filter(e -> !sendable.contains(e)).forEach(e -> status(e,"SKIPPED",null,0));
        if (sendable.isEmpty()) return;
        String message=String.join("\n\n",sendable.stream().map(NotificationDelivery::message).toList());
        if (digest) message="Resumo do EiFreela\n\n"+message;
        TelegramTransport.Outcome outcome;
        try { outcome=telegram.send(telegram.chat(),message); }
        catch (RuntimeException ex) { outcome=TelegramTransport.Outcome.UNCERTAIN; }
        for (var entry : sendable) {
            switch (outcome) {
                case SENT -> status(entry,"SENT",null,0);
                case RETRY -> status(entry,entry.attempts()<2 ? "RETRY" : "FAILED","telegram_rejected",60*(entry.attempts()+1));
                case FAILED -> status(entry,"FAILED","telegram_rejected",0);
                case UNAUTHORIZED -> status(entry,"FAILED","telegram_unauthorized",0);
                case UNCERTAIN -> status(entry,"UNCERTAIN","delivery_uncertain",0);
            }
        }
    }

    private void status(NotificationEvents.Entry entry,String state,String code,int delay) {
        jdbc.update("""
            update commercial_notifications set telegram_state=?,error_code=?,lease_until=null,next_attempt=?
            where id=? and telegram_state='CLAIMED' and attempts=?
            """,state,code,CommercialData.time(clock.instant().plusSeconds(delay)),entry.id(),entry.attempts()+1);
    }

    static String message(NotificationEvents.Entry event) {
        var lines=new ArrayList<String>();
        lines.add(event.kind().label+" · "+clip(ProcessingAnalysis.safeNotificationText(event.title()),115));
        lines.add(event.source());
        if (event.score()!=null) lines.add("Compatibilidade "+event.score()+"/100 · cobertura "+event.coverage()+"%");
        if (event.competition()!=null) lines.add("Propostas observadas: "+event.competition());
        if (event.budgetMin()!=null || event.budgetMax()!=null) {
            String range=event.budgetMin()==null ? "até "+event.budgetMax() : event.budgetMax()==null ? "a partir de "+event.budgetMin()
                : event.budgetMin()+" a "+event.budgetMax();
            lines.add("Orçamento anunciado: "+range+(event.currency()==null ? "" : " "+event.currency()));
        }
        if (event.reference()!=null) lines.add("Referência: "+clip(ProcessingAnalysis.safeNotificationText(event.reference()),70));
        if (event.analysis()!=null) lines.add("Análise: "+switch(event.analysis()) {
            case "LOCAL" -> "local"; case "AI" -> "com IA"; default -> "desatualizada";
        });
        if (event.proposalState()!=null) lines.add("Proposta: "+switch(event.proposalState()) {
            case "APPROVED" -> "aprovada internamente"; case "ARCHIVED" -> "arquivada"; default -> "rascunho";
        });
        if (event.kind()==NotificationEvents.Kind.SUMMARY && event.detail()!=null) {
            lines.add(clip(ProcessingAnalysis.safeNotificationText(event.detail()),240));
        }
        if (event.originalUrl()!=null && event.originalUrl().length()<=360) lines.add(event.originalUrl());
        return clip(String.join("\n",lines),740);
    }

    private static String clip(String value,int max) {
        return value.length()<=max ? value : value.substring(0,value.offsetByCodePoints(0,Math.min(max-1,value.codePointCount(0,value.length()))))+"…";
    }
}
