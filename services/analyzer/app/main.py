import json
import logging
import os
import secrets
import time

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from prometheus_fastapi_instrumentator import Instrumentator

from app.api.routes import router
from app.observability.splunk_hec import configure_logging

logger = configure_logging()
app = FastAPI(title="ClearClaim synthetic clinical analyzer", version="0.1.0")
app.include_router(router)
Instrumentator().instrument(app).expose(app, endpoint="/metrics", include_in_schema=False)
APP_API_TOKEN = os.getenv("APP_API_TOKEN", "clearclaim-local-app-token-rotate-this")


@app.middleware("http")
async def require_dapr_app_token(request: Request, call_next):
    is_probe = request.url.path in ("/health", "/metrics")
    if not is_probe:
        provided = request.headers.get("dapr-api-token", "")
        if not secrets.compare_digest(provided.encode(), APP_API_TOKEN.encode()):
            return JSONResponse(status_code=401, content={"detail": "Authenticated Dapr sidecar required"})
    started = time.perf_counter()
    response = await call_next(request)
    if not is_probe:
        logger.info(json.dumps({"eventType": "http.request.completed", "method": request.method, "path": request.url.path,
                                "status": response.status_code, "elapsedMs": round((time.perf_counter() - started) * 1000, 2)}))
    return response


@app.get("/health")
def health():
    return {"status": "ok", "service": "clearclaim-analyzer"}
