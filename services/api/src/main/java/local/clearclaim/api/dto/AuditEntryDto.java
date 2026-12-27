package local.clearclaim.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record AuditEntryDto(long id, String reviewer, String action,
                            List<Map<String, Object>> originalCodes,
                            List<Map<String, Object>> finalCodes,
                            String comment, OffsetDateTime createdAt) {}
