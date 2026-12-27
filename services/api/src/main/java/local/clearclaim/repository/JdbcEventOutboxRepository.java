package local.clearclaim.repository;

import java.util.List;
import java.util.UUID;
import local.clearclaim.domain.OutboxEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcEventOutboxRepository implements EventOutboxRepository {
    private final JdbcTemplate jdbc;
    public JdbcEventOutboxRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public void enqueue(UUID id, String eventType, String payload) {
        jdbc.update("insert into event_outbox(event_id, event_type, payload) values (?, ?, ?::jsonb)", id, eventType, payload);
    }

    @Override
    public List<OutboxEvent> lockPending(int limit) {
        return jdbc.query("select event_id, event_type, payload::text from event_outbox where published_at is null order by created_at limit ? for update skip locked",
            (rs, row) -> new OutboxEvent(rs.getObject("event_id", UUID.class), rs.getString("event_type"), rs.getString("payload")), limit);
    }

    @Override
    public void markPublished(UUID id) {
        jdbc.update("update event_outbox set published_at=now(), publish_attempts=publish_attempts+1, last_error=null where event_id=?", id);
    }

    @Override
    public void markFailed(UUID id, String error) {
        jdbc.update("update event_outbox set publish_attempts=publish_attempts+1, last_error=? where event_id=?", error, id);
    }
}
