package local.clearclaim.api.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record ClaimDetailDto(
    String id, String patient, LocalDate date, String payer, String provider,
    String status, String risk, int score, String summary, String note,
    List<Map<String, Object>> codes, List<String> gaps, List<Map<String, Object>> checks
) {}
