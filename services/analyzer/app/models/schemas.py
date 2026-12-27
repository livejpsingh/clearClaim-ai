from pydantic import BaseModel, Field


class AnalysisRequest(BaseModel):
    note: str
    encounter_id: str | None = None


class ClaimValidationRequest(BaseModel):
    claim_id: str
    payer: str
    member_id: str | None = None
    diagnoses: list[str] = Field(default_factory=list)
    procedures: list[str] = Field(default_factory=list)
    authorization_id: str | None = None
    existing_claim_ids: list[str] = Field(default_factory=list)
