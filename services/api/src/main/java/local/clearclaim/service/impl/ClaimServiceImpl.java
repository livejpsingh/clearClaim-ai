package local.clearclaim.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import local.clearclaim.api.dto.AuditEntryDto;
import local.clearclaim.api.dto.ClaimDetailDto;
import local.clearclaim.api.dto.ClaimSummaryDto;
import local.clearclaim.api.dto.ClaimValidationRequestDto;
import local.clearclaim.api.dto.ClinicalAnalysisRequestDto;
import local.clearclaim.api.dto.ReviewRequestDto;
import local.clearclaim.api.dto.ReviewResultDto;
import local.clearclaim.domain.ClaimRecord;
import local.clearclaim.integration.DaprServiceClient;
import local.clearclaim.observability.DaprEventPublisher;
import local.clearclaim.repository.ClaimRepository;
import local.clearclaim.service.ClaimService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClaimServiceImpl implements ClaimService {
    private final ClaimRepository claims;
    private final DaprServiceClient dapr;
    private final DaprEventPublisher events;

    public ClaimServiceImpl(ClaimRepository claims, DaprServiceClient dapr, DaprEventPublisher events) {
        this.claims = claims;
        this.dapr = dapr;
        this.events = events;
    }

    @Override
    public List<ClaimSummaryDto> getDashboard() {
        return claims.findAll().stream().map(this::toSummary).toList();
    }

    @Override
    public ClaimDetailDto getClaim(String id) {
        return toDetail(findClaim(id));
    }

    @Override
    public List<AuditEntryDto> getAudit(String id) {
        findClaim(id);
        return claims.findAuditByClaimId(id).stream().map(a -> new AuditEntryDto(a.id(), a.reviewer(), a.action(),
            a.originalCodes(), a.finalCodes(), a.comment(), a.createdAt())).toList();
    }

    @Override
    @Transactional
    public ReviewResultDto review(String id, ReviewRequestDto request, Authentication authentication) {
        validateToken(authentication);
        ClaimRecord claim = findClaim(id);
        var finalCodes = request.codes() == null ? claim.codes() : request.codes();
        if ("modify".equals(request.action()) && request.codes() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Modified codes are required");
        claims.recordReview(id, authentication.getName(), request.action(), claim.codes(), finalCodes, request.comment().trim());
        var event = Map.<String, Object>of("claimId", id, "reviewer", authentication.getName(),
            "action", request.action(), "comment", request.comment().trim());
        events.publish("claim.review.completed", event);
        return new ReviewResultDto(id, request.action(), authentication.getName(), finalCodes, OffsetDateTime.now());
    }

    @Override
    public Map<?, ?> analyze(ClinicalAnalysisRequestDto request, Authentication authentication) {
        validateToken(authentication);
        try {
            var result = dapr.analyze(request, authentication);
            events.publish("clinical.analysis.completed", Map.of("encounterId", request.encounterId() == null ? "unknown" : request.encounterId(), "reviewRequired", true));
            return result;
        } catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Analysis service is unavailable", ex); }
    }

    @Override
    public Map<?, ?> validate(ClaimValidationRequestDto request, Authentication authentication) {
        validateToken(authentication);
        try {
            var result = dapr.validateClaim(request, authentication);
            events.publish("claim.validation.completed", Map.of("claimId", request.claimId(), "reviewRequired", true));
            return result;
        } catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Validation service is unavailable", ex); }
    }

    private void validateToken(Authentication authentication) {
        try { dapr.validateUserToken(authentication); }
        catch (Exception ex) { throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Java token validation service rejected the caller token", ex); }
    }

    private ClaimRecord findClaim(String id) {
        return claims.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Claim not found"));
    }
    private ClaimSummaryDto toSummary(ClaimRecord c) {
        return new ClaimSummaryDto(c.id(), c.patient(), c.date(), c.payer(), c.provider(), c.status(), c.risk(), c.score(), c.summary(), c.codes(), c.gaps(), c.checks());
    }
    private ClaimDetailDto toDetail(ClaimRecord c) {
        return new ClaimDetailDto(c.id(), c.patient(), c.date(), c.payer(), c.provider(), c.status(), c.risk(), c.score(), c.summary(), c.note(), c.codes(), c.gaps(), c.checks());
    }
}
