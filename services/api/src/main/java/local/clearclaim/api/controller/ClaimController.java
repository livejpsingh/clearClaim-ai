package local.clearclaim.api.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import local.clearclaim.api.dto.AuditEntryDto;
import local.clearclaim.api.dto.ClaimDetailDto;
import local.clearclaim.api.dto.ClaimSummaryDto;
import local.clearclaim.api.dto.ClaimValidationRequestDto;
import local.clearclaim.api.dto.ClinicalAnalysisRequestDto;
import local.clearclaim.api.dto.HealthDto;
import local.clearclaim.api.dto.ReviewRequestDto;
import local.clearclaim.api.dto.ReviewResultDto;
import local.clearclaim.service.ClaimService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ClaimController {
    private final ClaimService claims;
    public ClaimController(ClaimService claims) { this.claims = claims; }

    @GetMapping("/health")
    public HealthDto health() { return new HealthDto("ok", "clearclaim-api"); }

    @GetMapping("/dashboard")
    public List<ClaimSummaryDto> dashboard() { return claims.getDashboard(); }

    @GetMapping("/claims/{id}")
    public ClaimDetailDto claim(@PathVariable String id) { return claims.getClaim(id); }

    @GetMapping("/claims/{id}/audit")
    public List<AuditEntryDto> audit(@PathVariable String id) { return claims.getAudit(id); }

    @PostMapping("/claims/{id}/review")
    @PreAuthorize("hasRole('coder')")
    public ReviewResultDto review(@PathVariable String id, @Valid @RequestBody ReviewRequestDto request, Authentication authentication) {
        return claims.review(id, request, authentication);
    }

    @PostMapping("/analyze")
    public Map<?, ?> analyze(@Valid @RequestBody ClinicalAnalysisRequestDto request, Authentication authentication) {
        return claims.analyze(request, authentication);
    }

    @PostMapping("/validate")
    public Map<?, ?> validate(@Valid @RequestBody ClaimValidationRequestDto request, Authentication authentication) {
        return claims.validate(request, authentication);
    }
}
