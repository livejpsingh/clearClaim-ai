package local.clearclaim.observability;

import local.clearclaim.integration.DaprServiceClient;
import local.clearclaim.repository.EventOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private final EventOutboxRepository outbox;
    private final DaprServiceClient dapr;

    public OutboxDispatcher(EventOutboxRepository outbox, DaprServiceClient dapr) {
        this.outbox = outbox;
        this.dapr = dapr;
    }

    @Scheduled(fixedDelayString = "${app.outbox.dispatch-delay-ms:3000}")
    @Transactional
    public void dispatch() {
        for (var event : outbox.lockPending(50)) {
            try {
                dapr.publishEvent(event.eventType(), event.payload());
                outbox.markPublished(event.id());
            } catch (Exception ex) {
                outbox.markFailed(event.id(), ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
                log.warn("Outbox event {} remains pending after publish failure", event.id(), ex);
            }
        }
    }
}
