package local.clearclaim.repository;

import java.util.List;
import java.util.UUID;
import local.clearclaim.domain.OutboxEvent;

public interface EventOutboxRepository {
    void enqueue(UUID id, String eventType, String payload);
    List<OutboxEvent> lockPending(int limit);
    void markPublished(UUID id);
    void markFailed(UUID id, String error);
}
