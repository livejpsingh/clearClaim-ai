import json
import logging
import os
import sys
import time
import urllib.error
import urllib.request


class SplunkHECHandler(logging.Handler):
    def __init__(self, url: str, token: str):
        super().__init__()
        self.url = url
        self.token = token

    def emit(self, record: logging.LogRecord) -> None:
        if not self.url or not self.token:
            return
        message = record.getMessage()
        try:
            structured = json.loads(message)
        except json.JSONDecodeError:
            structured = {"message": message}
        payload = {"time": time.time(), "source": "clearclaim-analyzer", "sourcetype": "_json", "index": "main",
                   "event": {"service": "clearclaim-analyzer", "level": record.levelname, **structured}}
        request = urllib.request.Request(self.url, data=json.dumps(payload).encode("utf-8"), method="POST",
            headers={"Authorization": f"Splunk {self.token}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=2):
                return
        except (urllib.error.URLError, TimeoutError) as exc:
            sys.stderr.write(f"clearclaim.analyzer: Splunk HEC delivery failed: {exc}\n")


def configure_logging() -> logging.Logger:
    logger = logging.getLogger("clearclaim.analyzer")
    if not any(isinstance(handler, SplunkHECHandler) for handler in logger.handlers):
        logger.addHandler(SplunkHECHandler(os.getenv("SPLUNK_HEC_URL", ""), os.getenv("SPLUNK_HEC_TOKEN", "")))
    logger.setLevel(logging.INFO)
    return logger
