import json
import logging

from fastapi import APIRouter, Request

from app.models.schemas import AnalysisRequest, ClaimValidationRequest
from app.services.clinical_analysis import ClinicalAnalysisService

router = APIRouter()
logger = logging.getLogger("clearclaim.analyzer")
clinical_analysis = ClinicalAnalysisService()


@router.post("/analyze")
def analyze(request: AnalysisRequest):
    return clinical_analysis.analyze(request)


@router.post("/validate")
def validate(request: ClaimValidationRequest):
    return clinical_analysis.validate_claim(request)


@router.post("/events/claim-events")
async def consume_claim_event(request: Request):
    envelope = await request.json()
    event = envelope.get("data", envelope)
    logger.info(json.dumps({**event, "eventType": event.get("eventType", "claim.event.received")}))
    return {"status": "SUCCESS"}
