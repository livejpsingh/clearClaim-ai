package local.clearclaim.service;

import java.util.List;
import java.util.Map;
import local.clearclaim.api.dto.AuditEntryDto;
import local.clearclaim.api.dto.ClaimDetailDto;
import local.clearclaim.api.dto.ClaimSummaryDto;
import local.clearclaim.api.dto.ClaimValidationRequestDto;
import local.clearclaim.api.dto.ClinicalAnalysisRequestDto;
import local.clearclaim.api.dto.ReviewRequestDto;
import local.clearclaim.api.dto.ReviewResultDto;
import org.springframework.security.core.Authentication;

public interface ClaimService {
    List<ClaimSummaryDto> getDashboard();
    ClaimDetailDto getClaim(String id);
    List<AuditEntryDto> getAudit(String id);
    ReviewResultDto review(String id, ReviewRequestDto request, Authentication authentication);
    Map<?, ?> analyze(ClinicalAnalysisRequestDto request, Authentication authentication);
    Map<?, ?> validate(ClaimValidationRequestDto request, Authentication authentication);
}
