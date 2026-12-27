package local.clearclaim.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record ReviewAuditRecord(
    long id,
    String reviewer,
    String action,
    List<Map<String, Object>> originalCodes,
    List<Map<String, Object>> finalCodes,
    String comment,
    OffsetDateTime createdAt
) {}
