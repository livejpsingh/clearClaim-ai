package local.clearclaim.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record ClaimRecord(
    String id,
    String patient,
    LocalDate date,
    String payer,
    String provider,
    String status,
    String risk,
    int score,
    String summary,
    String note,
    Map<String, Object> payload
) {
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> codes() {
        return (List<Map<String, Object>>) payload.getOrDefault("codes", List.of());
    }
    @SuppressWarnings("unchecked")
    public List<String> gaps() { return (List<String>) payload.getOrDefault("gaps", List.of()); }
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> checks() {
        return (List<Map<String, Object>>) payload.getOrDefault("checks", List.of());
    }
}
