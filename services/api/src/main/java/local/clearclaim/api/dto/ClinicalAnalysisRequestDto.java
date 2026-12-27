package local.clearclaim.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record ClinicalAnalysisRequestDto(@NotBlank String note,
                                         @JsonProperty("encounter_id") String encounterId) {}
