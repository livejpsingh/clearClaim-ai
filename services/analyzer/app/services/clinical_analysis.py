from app.models.schemas import AnalysisRequest, ClaimValidationRequest
from app.services.rag_service import PgVectorRagService


class ClinicalAnalysisService:
    """Deterministic synthetic-data rules with optional local pgvector RAG retrieval.

    All existing response fields remain unchanged; RAG adds `analysisMode` and
    `retrievedReferences` metadata and gracefully falls back when PostgreSQL is unavailable.
    """

    def __init__(self, rag_service: PgVectorRagService | None = None):
        self.rag_service = rag_service or PgVectorRagService()

    def analyze(self, request: AnalysisRequest) -> dict:
        text = request.note.lower()
        diagnoses, codes, gaps, checks = [], [], [], []
        if "diabetes" in text:
            evidence = self._quote(request.note, "diabetes")
            diagnoses.append({"concept": "Type 2 diabetes mellitus", "evidence": evidence})
            ambiguous = "complication" not in text and "without complication" not in text
            if ambiguous:
                gaps.append("Clarify whether diabetes complications are present before selecting a more specific code.")
            codes.append({"code": "E11.9", "system": "ICD-10-CM", "label": "Type 2 diabetes mellitus without complications", "confidence": 0.72 if ambiguous else 0.91, "evidence": evidence})
        if "knee" in text and "pain" in text:
            diagnoses.append({"concept": "Knee pain", "evidence": self._quote(request.note, "knee")})
            if "left" not in text and "right" not in text:
                gaps.append("Knee laterality is not stated; request clarification before selecting a laterality-specific code.")
            else:
                laterality = "left" if "left" in text else "right"
                code = "M25.562" if laterality == "left" else "M25.561"
                codes.append({"code": code, "system": "ICD-10-CM", "label": f"Pain in {laterality} knee", "confidence": 0.81, "evidence": self._quote(request.note, "knee")})
        if "hypertension" in text:
            diagnoses.append({"concept": "Essential hypertension", "evidence": self._quote(request.note, "hypertension")})
            codes.append({"code": "I10", "system": "ICD-10-CM", "label": "Essential (primary) hypertension", "confidence": 0.88, "evidence": self._quote(request.note, "hypertension")})
        if not diagnoses:
            gaps.append("No supported diagnosis could be identified in this note. Coder review is required.")
        if "authorization" in text and any(term in text for term in ("missing", "not attached", "not in")):
            checks.append({"title": "Authorization status", "detail": "Documentation indicates an authorization may be missing; verify with payer.", "severity": "High"})
        checks.append({"title": "Clinical evidence", "detail": "Recommendations include a note excerpt for reviewer verification.", "severity": "Low"})
        analysis_mode, references = self.rag_service.retrieve_similar(request.note, top_k=3)
        if references:
            checks.append({
                "title": "RAG coding references",
                "detail": f"Retrieved {len(references)} similar coding reference(s) from local pgvector.",
                "severity": "Low",
            })
        return {"encounterId": request.encounter_id, "diagnoses": diagnoses, "codes": codes, "gaps": gaps, "checks": checks,
                "reviewRequired": True, "analysisMode": analysis_mode, "retrievedReferences": references,
                "disclaimer": "Synthetic demo rules only. Verify against licensed coding references and payer policy."}

    def validate_claim(self, request: ClaimValidationRequest) -> dict:
        checks = []
        required = {"claim_id": request.claim_id, "payer": request.payer, "member_id": request.member_id}
        for field, value in required.items():
            checks.append({"title": "Required field: " + field.replace("_", " "), "detail": "Present." if value else "Missing required claim information.", "severity": "Low" if value else "High"})
        if request.member_id:
            active = request.member_id.startswith("SYN-")
            checks.append({"title": "Member eligibility", "detail": "Mock payer lookup returned active coverage." if active else "No synthetic eligibility match; verify coverage.", "severity": "Low" if active else "Medium"})
        else:
            checks.append({"title": "Member eligibility", "detail": "Cannot verify eligibility without a member ID.", "severity": "High"})
        needs_auth = any(code.startswith(("A42", "E0")) for code in request.procedures)
        checks.append({"title": "Authorization", "detail": "Authorization reference supplied." if request.authorization_id else ("Configured mock rule requests prior authorization." if needs_auth else "No authorization required by configured mock rules."), "severity": "Low" if request.authorization_id or not needs_auth else "High"})
        duplicate = request.claim_id in request.existing_claim_ids
        checks.append({"title": "Duplicate claim", "detail": "Claim ID matches an existing submission." if duplicate else "No duplicate found in supplied mock claim set.", "severity": "High" if duplicate else "Low"})
        consistent = not request.procedures or bool(request.diagnoses)
        checks.append({"title": "Diagnosis / procedure consistency", "detail": "Diagnosis is available for configured medical necessity review." if consistent else "Procedure is present without a diagnosis for medical necessity review.", "severity": "Low" if consistent else "High"})
        score = sum(45 if check["severity"] == "High" else 18 if check["severity"] == "Medium" else 0 for check in checks)
        risk = "High" if score >= 45 else "Medium" if score >= 18 else "Low"
        return {"claimId": request.claim_id, "checks": checks, "riskScore": min(score, 100), "risk": risk, "reviewRequired": True}

    @staticmethod
    def _quote(note: str, word: str) -> str:
        start = note.lower().find(word.lower())
        return note[max(0, start - 35):min(len(note), start + 100)].strip() if start >= 0 else ""
