from app.models.schemas import AnalysisRequest, ClaimValidationRequest
from app.services.clinical_analysis import ClinicalAnalysisService


service = ClinicalAnalysisService()


def test_analyze_diabetes_without_complication_high_confidence():
    result = service.analyze(
        AnalysisRequest(
            encounter_id="ENC-1",
            note="Follow-up for type 2 diabetes without complication. Prior authorization is missing.",
        )
    )
    assert result["encounterId"] == "ENC-1"
    assert result["reviewRequired"] is True
    assert any(c["code"] == "E11.9" and c["confidence"] == 0.91 for c in result["codes"])
    assert any(ch["title"] == "Authorization status" and ch["severity"] == "High" for ch in result["checks"])


def test_analyze_diabetes_ambiguous_adds_gap():
    result = service.analyze(
        AnalysisRequest(encounter_id="ENC-2", note="Patient has diabetes and hypertension.")
    )
    codes = {c["code"] for c in result["codes"]}
    assert {"E11.9", "I10"}.issubset(codes)
    assert any("complications" in g for g in result["gaps"])


def test_analyze_knee_pain_laterality_cases():
    unspecified = service.analyze(AnalysisRequest(encounter_id="ENC-3", note="Knee pain for 3 weeks."))
    assert any("laterality" in g for g in unspecified["gaps"])

    left = service.analyze(AnalysisRequest(encounter_id="ENC-4", note="Left knee pain for 3 weeks."))
    assert any(c["code"] == "M25.562" for c in left["codes"])

    right = service.analyze(AnalysisRequest(encounter_id="ENC-5", note="Right knee pain evaluated."))
    assert any(c["code"] == "M25.561" for c in right["codes"])


def test_analyze_no_diagnosis_requires_review():
    result = service.analyze(AnalysisRequest(encounter_id="ENC-6", note="Routine checkup with normal vitals."))
    assert result["diagnoses"] == []
    assert any("No supported diagnosis" in g for g in result["gaps"])


def test_validate_claim_low_risk_complete():
    result = service.validate_claim(
        ClaimValidationRequest(
            claim_id="CLM-100",
            payer="Northstar Health",
            member_id="SYN-12345",
            diagnoses=["E11.9"],
            procedures=["99214"],
            authorization_id="AUTH-1",
            existing_claim_ids=[],
        )
    )
    assert result["risk"] == "Low"
    assert result["riskScore"] == 0
    assert result["reviewRequired"] is True


def test_validate_claim_high_risk_missing_fields_duplicate_auth():
    result = service.validate_claim(
        ClaimValidationRequest(
            claim_id="CLM-DUP",
            payer="",
            member_id="",
            diagnoses=[],
            procedures=["A4239"],
            authorization_id="",
            existing_claim_ids=["CLM-DUP"],
        )
    )
    assert result["risk"] == "High"
    assert result["riskScore"] == 100
    assert any(ch["title"] == "Duplicate claim" and ch["severity"] == "High" for ch in result["checks"])
    assert any(ch["title"] == "Authorization" and ch["severity"] == "High" for ch in result["checks"])


def test_validate_claim_medium_risk_non_synthetic_member():
    result = service.validate_claim(
        ClaimValidationRequest(
            claim_id="CLM-200",
            payer="Cedar Mutual",
            member_id="EXT-999",
            diagnoses=["I10"],
            procedures=[],
            authorization_id="",
            existing_claim_ids=[],
        )
    )
    assert result["risk"] == "Medium"
    assert result["riskScore"] == 18


def test_embed_text_is_deterministic_and_normalized():
    from app.services.rag_service import EMBEDDING_DIM, embed_text, format_pgvector

    v1 = embed_text("Type 2 diabetes without complication")
    v2 = embed_text("Type 2 diabetes without complication")
    assert len(v1) == EMBEDDING_DIM
    assert v1 == v2
    assert abs(sum(x * x for x in v1) - 1.0) < 1e-4
    assert format_pgvector(v1).startswith("[")
    assert format_pgvector(v1).endswith("]")


def test_rag_defaults_to_rules_without_database_url():
    from app.services.rag_service import PgVectorRagService

    rag = PgVectorRagService(database_url="", enabled=True)
    mode, refs = rag.retrieve_similar("Left knee pain")
    assert mode == "rules"
    assert refs == []


def test_analyze_includes_rag_metadata_when_available():
    class StubRag:
        def retrieve_similar(self, note: str, top_k: int = 3):
            return "pgvector-rag", [
                {"code": "E11.9", "system": "ICD-10-CM", "label": "Type 2 diabetes mellitus without complications",
                 "guidance": "Clarify complication status.", "similarity": 0.87}
            ]

    svc = ClinicalAnalysisService(rag_service=StubRag())
    result = svc.analyze(AnalysisRequest(encounter_id="ENC-RAG", note="Type 2 diabetes follow-up."))
    assert result["analysisMode"] == "pgvector-rag"
    assert len(result["retrievedReferences"]) == 1
    assert result["retrievedReferences"][0]["code"] == "E11.9"
    assert any(ch["title"] == "RAG coding references" for ch in result["checks"])
