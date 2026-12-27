package local.clearclaim.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import local.clearclaim.domain.ClaimRecord;
import local.clearclaim.domain.ReviewAuditRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcClaimRepository implements ClaimRepository {
    private static final String CLAIM_COLUMNS = "id, patient_label, encounter_date, payer, provider, status, risk, risk_score, summary, note, payload";
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final RowMapper<ClaimRecord> claimMapper;

    public JdbcClaimRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.claimMapper = (rs, row) -> mapClaim(rs, mapper);
    }

    @Override
    public List<ClaimRecord> findAll() {
        return jdbc.query("select " + CLAIM_COLUMNS + " from claim order by risk_score desc, encounter_date desc", claimMapper);
    }

    @Override
    public Optional<ClaimRecord> findById(String id) {
        return jdbc.query("select " + CLAIM_COLUMNS + " from claim where id = ?", claimMapper, id).stream().findFirst();
    }

    @Override
    public List<ReviewAuditRecord> findAuditByClaimId(String id) {
        return jdbc.query("select id, reviewer, action, original_codes, final_codes, comment, created_at from review_audit where claim_id = ? order by created_at desc",
            (rs, row) -> new ReviewAuditRecord(rs.getLong("id"), rs.getString("reviewer"), rs.getString("action"),
                readCodes(rs.getObject("original_codes")), readCodes(rs.getObject("final_codes")),
                rs.getString("comment"), rs.getObject("created_at", java.time.OffsetDateTime.class)), id);
    }

    @Override
    public void recordReview(String claimId, String reviewer, String action,
                             List<Map<String, Object>> originalCodes,
                             List<Map<String, Object>> finalCodes, String comment) {
        jdbc.update("insert into review_audit (claim_id, reviewer, action, original_codes, final_codes, comment) values (?, ?, ?, ?::jsonb, ?::jsonb, ?)",
            claimId, reviewer, action, writeJson(originalCodes), writeJson(finalCodes), comment);
        if ("reject".equals(action)) {
            jdbc.update("update claim set status = ? where id = ?", "Returned for clarification", claimId);
        } else {
            jdbc.update("update claim set status = ?, payload = jsonb_set(payload, '{codes}', ?::jsonb, true) where id = ?",
                "Coder approved", writeJson(finalCodes), claimId);
        }
    }

    private static ClaimRecord mapClaim(ResultSet rs, ObjectMapper mapper) throws SQLException {
        try {
            var payload = mapper.readValue(rs.getObject("payload").toString(), new TypeReference<Map<String, Object>>() {});
            return new ClaimRecord(rs.getString("id"), rs.getString("patient_label"), rs.getDate("encounter_date").toLocalDate(),
                rs.getString("payer"), rs.getString("provider"), rs.getString("status"), rs.getString("risk"),
                rs.getInt("risk_score"), rs.getString("summary"), rs.getString("note"), payload);
        } catch (Exception ex) {
            throw new SQLException("Could not map claim row", ex);
        }
    }

    private List<Map<String, Object>> readCodes(Object value) {
        try { return mapper.readValue(value.toString(), new TypeReference<>() {}); }
        catch (Exception ex) { return List.of(); }
    }
    private String writeJson(Object value) {
        try { return mapper.writeValueAsString(value == null ? List.of() : value); }
        catch (Exception ex) { throw new IllegalStateException("Could not serialize review codes", ex); }
    }
}
