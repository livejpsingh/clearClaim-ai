package local.clearclaim.repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import local.clearclaim.domain.ClaimRecord;
import local.clearclaim.domain.ReviewAuditRecord;

public interface ClaimRepository {
    List<ClaimRecord> findAll();
    Optional<ClaimRecord> findById(String id);
    List<ReviewAuditRecord> findAuditByClaimId(String id);
    void recordReview(String claimId, String reviewer, String action,
                      List<Map<String, Object>> originalCodes,
                      List<Map<String, Object>> finalCodes, String comment);
}
