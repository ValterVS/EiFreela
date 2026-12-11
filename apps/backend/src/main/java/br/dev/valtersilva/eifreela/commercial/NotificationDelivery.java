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
    private static final int TELEGRAM_TEXT_LIMIT = 4096;
    private static final String DIGEST_HEADER = "Resumo do EiFreela\n\n";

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
        Batch batch = tx.execute(state -> claim(settings.lockForDelivery().data()));
        if (batch.entries().isEmpty()) return;
        if (batch.digest()) {
            tx.executeWithoutResult(state -> send(batch.entries(), true));
        } else {
            for (var entry : batch.entries()) tx.executeWithoutResult(state -> send(List.of(entry), false));
        }
    }

    private Batch claim(NotificationSettings.Data config) {
        jdbc.update("""
            update commercial_notifications set telegram_state='UNCERTAIN',lease_until=null,error_code='delivery_interrupted'
            where telegram_state='CLAIMED' and lease_until<=clock_timestamp()
            """);
        boolean digest = config.mode() == NotificationSettings.Mode.DIGEST;
        // Temporary transport loss pauses the queue. Revocation in settings cancels outstanding work.
        if (!config.telegram() || !telegram.configured()) return new Batch(digest, List.of());

        var batch = new ArrayList<NotificationEvents.Entry>();
        Instant now = clock.instant();
        Instant window = null;
        int length = digest ? DIGEST_HEADER.length() : 0;
        for (var entry : events.pending()) {
            if (!eligible(config, entry)) {
                jdbc.update("update commercial_notifications set telegram_state='SKIPPED' where id=?", entry.id());
                continue;
            }
            Instant due = dueAt(entry.createdAt(), now, config);
            if (due.isAfter(now)) {
                jdbc.update("update commercial_notifications set next_attempt=? where id=?", CommercialData.time(due), entry.id());
                continue;
            }
            if (digest) {
                Instant entryWindow = digestWindow(entry.createdAt(), config);
                if (window != null && !window.equals(entryWindow)) continue;
                length += message(entry).length() + (batch.isEmpty() ? 0 : 2);
                if (length > TELEGRAM_TEXT_LIMIT) break;
                window = entryWindow;
            }
            jdbc.update("""
                update commercial_notifications set telegram_state='CLAIMED',attempts=attempts+1,
                    lease_until=clock_timestamp()+interval '2 minutes' where id=?
                """, entry.id());
            batch.add(entry);
            if (!digest && batch.size() == 5) break;
        }
        return new Batch(digest, List.copyOf(batch));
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

    private static Instant digestWindow(Instant created, NotificationSettings.Data config) {
        ZoneId zone = ZoneId.of(config.zone());
        var day = created.atZone(zone).toLocalDate();
        Instant due = day.atTime(config.digestTime()).atZone(zone).toInstant();
        return due.isBefore(created) ? day.plusDays(1).atTime(config.digestTime()).atZone(zone).toInstant() : due;
    }

    static Instant dueAt(Instant created, Instant now, NotificationSettings.Data config) {
        ZoneId zone = ZoneId.of(config.zone());
        Instant due = config.mode() == NotificationSettings.Mode.DIGEST ? digestWindow(created, config) : created;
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

    private void send(List<NotificationEvents.Entry> batch, boolean digest) {
        // Serialize the dispatch decision with preference updates. The network request is bounded by its timeout.
        var current = settings.lockForDelivery().data();
        var sendable = new ArrayList<NotificationEvents.Entry>();
        Instant now = clock.instant();
        for (var entry : batch) {
            if (!stillClaimed(entry)) continue;
            if (!eligible(current, entry)) {
                status(entry, "SKIPPED", null, 0);
                continue;
            }
            Instant due = dueAt(entry.createdAt(), now, current);
            if (!telegram.configured() || due.isAfter(now) || digest != (current.mode() == NotificationSettings.Mode.DIGEST)) {
                release(entry, due);
                continue;
            }
            // A schedule change can move claimed entries into different digest windows.
            if (digest && !sendable.isEmpty()
                && !digestWindow(entry.createdAt(), current).equals(digestWindow(sendable.getFirst().createdAt(), current))) {
                release(entry, due);
                continue;
            }
            sendable.add(entry);
        }
        if (sendable.isEmpty()) return;
        String message = String.join("\n\n", sendable.stream().map(NotificationDelivery::message).toList());
        if (digest) message = DIGEST_HEADER + message;
        TelegramTransport.Outcome outcome;
        try { outcome = telegram.send(telegram.chat(), message); }
        catch (RuntimeException ex) { outcome = TelegramTransport.Outcome.UNCERTAIN; }
        for (var entry : sendable) {
            switch (outcome) {
                case SENT -> status(entry, "SENT", null, 0);
                case RETRY -> status(entry, entry.attempts()<2 ? "RETRY" : "FAILED", "telegram_rejected", 60*(entry.attempts()+1));
                case FAILED -> status(entry, "FAILED", "telegram_rejected", 0);
                case UNAUTHORIZED -> status(entry, "FAILED", "telegram_unauthorized", 0);
                case UNCERTAIN -> status(entry, "UNCERTAIN", "delivery_uncertain", 0);
            }
        }
    }

    private boolean stillClaimed(NotificationEvents.Entry entry) {
        return !jdbc.query("""
            select id from commercial_notifications where id=? and telegram_state='CLAIMED'
            and attempts=? and lease_until>clock_timestamp() for update
            """, (rs, row) -> rs.getObject(1), entry.id(), entry.attempts() + 1).isEmpty();
    }

    private void release(NotificationEvents.Entry entry, Instant due) {
        jdbc.update("""
            update commercial_notifications set telegram_state=?,attempts=attempts-1,lease_until=null,next_attempt=?
            where id=? and telegram_state='CLAIMED' and attempts=?
            """, entry.telegramState(), CommercialData.time(due), entry.id(), entry.attempts() + 1);
    }

    private record Batch(boolean digest, List<NotificationEvents.Entry> entries) {}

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
