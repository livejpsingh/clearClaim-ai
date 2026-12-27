package local.clearclaim.domain;

import java.util.UUID;

public record OutboxEvent(UUID id, String eventType, String payload) {}
