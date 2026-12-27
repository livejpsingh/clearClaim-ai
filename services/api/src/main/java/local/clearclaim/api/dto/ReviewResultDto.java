package local.clearclaim.api.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public record ReviewResultDto(String claimId, String action, String reviewer,
                              List<Map<String, Object>> finalCodes, OffsetDateTime recordedAt) {}
