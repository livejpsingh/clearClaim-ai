package local.clearclaim.observability;

import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import local.clearclaim.repository.EventOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DaprEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(DaprEventPublisher.class);
    private final EventOutboxRepository outbox;
    private final ObjectMapper mapper;

    public DaprEventPublisher(EventOutboxRepository outbox, ObjectMapper mapper) {
        this.outbox = outbox;
        this.mapper = mapper;
    }

    public void publish(String eventType, Map<String, ?> fields) {
        var event = new java.util.LinkedHashMap<String, Object>();
        fields.forEach(event::put);
        var eventId = UUID.randomUUID();
        event.put("eventId", eventId.toString());
        try {
            outbox.enqueue(eventId, eventType, mapper.writeValueAsString(event));
            log.info("Domain event queued for Dapr publication: {}", eventType);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize domain event", ex);
        }
    }
}
