"""Local offline pgvector RAG service using deterministic feature-hashed embeddings.

Requires no external LLM API keys or heavyweight ML downloads.
If PostgreSQL / pgvector is unavailable or RAG_ENABLED=false, callers gracefully fall back
to the deterministic rule engine without failing any request.
"""

from __future__ import annotations

import hashlib
import logging
import math
import os
import re
from typing import Any

logger = logging.getLogger("clearclaim.analyzer.rag")

EMBEDDING_DIM = 64
_STOPWORDS = frozenset({
    "a", "an", "and", "are", "as", "at", "be", "before", "by", "for", "from",
    "in", "is", "it", "of", "on", "or", "the", "this", "to", "use", "when", "with",
})
_TOKEN_RE = re.compile(r"[a-z0-9]+")


def embed_text(text: str, dim: int = EMBEDDING_DIM) -> list[float]:
    """Compute a normalized, deterministic feature-hashed unigram+bigram vector.

    Uses SHA-256 signed hashing (Weinberger et al. feature hashing trick) so vectors
    are stable across Python processes, platforms, and restarts.
    """
    tokens = [tok for tok in _TOKEN_RE.findall(text.lower()) if tok not in _STOPWORDS]
    if not tokens:
        return [0.0] * dim

    features = list(tokens)
    # Add bigrams to capture clinical phrases like "left knee" or "type 2 diabetes".
    features.extend(f"{tokens[i]}_{tokens[i + 1]}" for i in range(len(tokens) - 1))

    vec = [0.0] * dim
    for feat in features:
        digest = hashlib.sha256(feat.encode("utf-8")).digest()
        bucket = int.from_bytes(digest[:4], "big") % dim
        sign = 1.0 if (digest[4] & 1) == 0 else -1.0
        vec[bucket] += sign

    norm = math.sqrt(sum(v * v for v in vec))
    if norm == 0.0:
        return [0.0] * dim
    return [round(v / norm, 6) for v in vec]


def format_pgvector(vec: list[float]) -> str:
    """Serialize a float vector to pgvector literal syntax: '[0.1,-0.2,...]'."""
    return "[" + ",".join(f"{v:.6f}" for v in vec) + "]"


class PgVectorRagService:
    """Optional local pgvector retrieval backed by the coding_knowledge table."""

    def __init__(self, database_url: str | None = None, enabled: bool | None = None):
        self.database_url = database_url if database_url is not None else os.getenv("DATABASE_URL", "")
        if enabled is None:
            self.enabled = os.getenv("RAG_ENABLED", "true").strip().lower() in ("1", "true", "yes")
        else:
            self.enabled = enabled
        self._embeddings_seeded = False

    def retrieve_similar(self, note: str, top_k: int = 3) -> tuple[str, list[dict[str, Any]]]:
        """Return (mode, references) using pgvector cosine similarity.

        Modes:
          - "pgvector-rag":   pgvector query succeeded and returned >= 0 hits
          - "rules":          RAG disabled or DATABASE_URL not configured
          - "rules-fallback": DB/driver error occurred; caller falls back cleanly
        """
        if not self.enabled or not self.database_url:
            return "rules", []

        query_vec = embed_text(note)
        if not any(query_vec):
            return "rules", []

        try:
            import psycopg  # Lazy import so offline/minimal environments never fail on import
        except Exception as exc:  # pragma: no cover - defensive fallback
            logger.warning("psycopg unavailable; using rule engine fallback: %s", exc)
            return "rules-fallback", []

        vec_literal = format_pgvector(query_vec)
        try:
            with psycopg.connect(self.database_url, connect_timeout=2) as conn:
                with conn.cursor() as cur:
                    if not self._embeddings_seeded:
                        self._seed_missing_embeddings(cur)
                        conn.commit()
                        self._embeddings_seeded = True

                    cur.execute(
                        """
                        SELECT code, system, label, guidance,
                               1 - (embedding <=> %s::vector) AS similarity
                        FROM coding_knowledge
                        WHERE embedding IS NOT NULL
                        ORDER BY embedding <=> %s::vector
                        LIMIT %s
                        """,
                        (vec_literal, vec_literal, top_k),
                    )
                    rows = cur.fetchall()
        except Exception as exc:
            logger.warning("pgvector lookup failed; falling back to rules: %s", exc)
            return "rules-fallback", []

        references = [
            {
                "code": row[0],
                "system": row[1],
                "label": row[2],
                "guidance": row[3],
                "similarity": round(max(0.0, float(row[4])), 4),
            }
            for row in rows
        ]
        return "pgvector-rag", references

    @staticmethod
    def _seed_missing_embeddings(cur) -> None:
        cur.execute(
            """
            SELECT id, code, system, label, guidance
            FROM coding_knowledge
            WHERE embedding IS NULL
            """
        )
        missing = cur.fetchall()
        for row_id, code, system, label, guidance in missing:
            vec_literal = format_pgvector(embed_text(f"{code} {system} {label} {guidance}"))
            cur.execute(
                "UPDATE coding_knowledge SET embedding = %s::vector WHERE id = %s",
                (vec_literal, row_id),
            )
