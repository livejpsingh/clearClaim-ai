package local.clearclaim.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Map;

public record ReviewRequestDto(
    @NotBlank @Pattern(regexp = "approve|reject|modify") String action,
    @NotBlank String comment,
    List<Map<String, Object>> codes
) {}
