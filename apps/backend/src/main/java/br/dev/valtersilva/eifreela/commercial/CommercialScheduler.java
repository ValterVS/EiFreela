package br.dev.valtersilva.eifreela.commercial;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name="commercial.scheduler.enabled",havingValue="true",matchIfMissing=true)
class CommercialScheduler {
    private final OpportunityProcessing processing;
    private final Applications applications;
    private final NotificationDelivery delivery;

    CommercialScheduler(OpportunityProcessing processing,Applications applications,NotificationDelivery delivery) {
        this.processing=processing; this.applications=applications; this.delivery=delivery;
    }

    @Scheduled(fixedDelay=10_000,initialDelay=3_000)
    void process() { processing.run(); }

    @Scheduled(fixedDelay=30_000,initialDelay=5_000)
    void reminders() { applications.remind(); }

    @Scheduled(fixedDelay=15_000,initialDelay=6_000)
    void deliver() { delivery.run(); }
}
