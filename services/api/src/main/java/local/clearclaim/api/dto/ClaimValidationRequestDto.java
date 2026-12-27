package local.clearclaim.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record ClaimValidationRequestDto(
    @JsonProperty("claim_id") @NotBlank String claimId,
    @NotBlank String payer,
    @JsonProperty("member_id") String memberId,
    List<String> diagnoses,
    List<String> procedures,
    @JsonProperty("authorization_id") String authorizationId,
    @JsonProperty("existing_claim_ids") List<String> existingClaimIds
) {}
