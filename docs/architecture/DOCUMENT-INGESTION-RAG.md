# Document Intake, Batch Processing, and RAG Design

## Status and decision

**Status: proposed architecture; not implemented by the current application.** The existing UI has no upload path, the services have no document job API or OCR pipeline, and PostgreSQL/pgvector is enabled but not used for retrieval. This document defines a practical next increment and identifies the files and infrastructure that would need changes.

## Recommendation: Java owns workflow; Python owns document/AI work

Keep the Spring claim workflow service as the durable control plane and expose upload/job APIs through the existing Spring gateway. Let Java own authorization, tenant/encounter association, job and document state, idempotency, audit, retry/cancel policy, and event/outbox transactions. Let Python FastAPI own CPU/GPU and provider-oriented processing: text extraction/OCR adapter, normalization, chunking, embedding, retrieval orchestration, and structured clinical extraction/recommendations.

Do not tie a long batch to a Java or Python HTTP request thread. An upload request should finish after durable metadata and an upload target are created. Processing should happen asynchronously in workers, one idempotent step per document/job. “Maintain thread of each call” should mean **maintain a trace and correlation chain**, not hold the same OS thread open. A thread can disappear on restart or change between async steps; stable IDs and distributed trace context survive that.

For the current local stack, use a local S3-compatible object store such as MinIO (or a filesystem adapter for a narrowly scoped demo) and PostgreSQL/pgvector. Keep storage and AI providers behind adapters. For a later Azure deployment, map the interfaces to Blob Storage, Azure AI Document Intelligence, Azure OpenAI, and a selected search service only after identity, region, privacy, licensing, and network design are approved. Do not introduce cloud-specific resources into the generic Docker-host Terraform module prematurely.

## Proposed boundaries

```mermaid
flowchart LR
  UI[React upload and job monitor] --> GW[Spring API gateway]
  GW -->|JWT, Dapr app token| JOB[Spring claim / intake workflow]
  JOB --> PG[(PostgreSQL: job, document, outbox)]
  UI -->|short-lived scoped upload URL| OBJ[(Private object storage)]
  JOB -->|outbox + Dapr pub/sub| K[Kafka document-jobs]
  K --> WORK[Python FastAPI worker]
  WORK -->|read by opaque object key| OBJ
  WORK --> OCR[OCR / document extraction adapter]
  WORK --> EMB[Embedding + retrieval pipeline]
  EMB <--> V[(pgvector coding reference index)]
  WORK --> PG
  WORK -->|result event| K
  K --> JOB
  JOB --> PG
  WORK --> SPL[Splunk HEC]
  JOB --> PROM[Prometheus / Grafana]
  WORK --> PROM
```

The browser still calls only the Spring gateway for control-plane operations. For document bytes, the gateway should return a short-lived, single-object, size-limited upload URL so the browser can send bytes directly to private object storage. This avoids buffering large files through gateway and claim-service memory. If the selected local object-store setup cannot safely issue signed URLs, use an authenticated streaming upload endpoint as an interim adapter and enforce request size/time limits. Never put permanent storage credentials in the browser.

## Batch and job model

Use one `batchId` per user submission, one `documentId` per file, and one `jobId` per processing attempt or durable workflow (pick and document this rule; recommended: stable job ID with `attempt` incremented). Every operation carries:

- `tenantId` / organization scope from authenticated server-side claims, never trusted from an arbitrary body field.
- `encounterId` and optional `claimId` after validating access and association.
- `batchId`, `documentId`, `jobId`, `attempt`, `idempotencyKey`, `eventId`.
- W3C `traceparent`/`tracestate` for distributed tracing, and a stable `correlationId` for log/event searches.
- `actorSubject` for audit identity, not a copied raw bearer token in events.

Suggested states: `CREATED → UPLOAD_PENDING → UPLOADED → QUEUED → PROCESSING → EXTRACTED → INDEXED → ANALYZED → REVIEW_REQUIRED → COMPLETED`; terminal alternatives: `REJECTED`, `FAILED`, `CANCELLED`. Record `stage`, timestamps, attempt count, safe error code, and retryability. A batch has aggregate counts and status derived from its documents. Do not store sensitive clinical text in Kafka headers or routine logs.

Idempotency key scope should include organization, endpoint, and client key. Repeated create/upload-complete requests must return the original resource and must not create duplicate processing work. Use unique constraints for `(tenant_id, idempotency_key)` and `(document_id, pipeline_version, content_sha256)` as appropriate. Kafka delivery is at least once: each worker stage must be idempotent and persist its stage result before acknowledging. Do not depend on Redis for durable job status; PostgreSQL is the source of truth. Redis may support short-lived coordination/cache only.

## Proposed API surface

All browser-facing routes are under the Spring gateway. These are design contracts, not existing endpoints.

| Method | Route | Purpose |
| --- | --- | --- |
| `POST` | `/api/document-batches` | Create a batch, validate encounter access, declare metadata and file manifest, return `batchId` and per-file upload intents |
| `POST` | `/api/document-batches/{batchId}/documents/{documentId}/complete` | Verify object existence, size, checksum and metadata; idempotently mark uploaded and enqueue processing via transactional outbox |
| `GET` | `/api/document-batches/{batchId}` | Batch counts and per-document safe status |
| `GET` | `/api/documents/{documentId}` | Document processing state and safe errors |
| `POST` | `/api/documents/{documentId}/retry` | Authorized retry of eligible failed stage; requires idempotency key and audit event |
| `POST` | `/api/document-batches/{batchId}/cancel` | Cancel queued work; in-flight provider calls may finish but result is discarded by state/version check |
| `GET` | `/api/documents/{documentId}/findings` | Structured findings and evidence citations for review |

Create/complete/retry/cancel require authenticated roles and object/encounter authorization. Suggested limits: allowlisted MIME types, maximum byte size and page count, bounded files per batch, malware scanning/quarantine, checksum verification, upload expiration, rate limits, and safe error responses. Determine actual limits with product and operations rather than treating an example as a policy.

### Example job event envelope

```json
{
  "eventId": "evt-uuid",
  "eventType": "document.processing.requested.v1",
  "occurredAt": "2026-12-24T00:00:00Z",
  "correlationId": "corr-uuid",
  "traceparent": "00-...",
  "tenantId": "org-from-server-context",
  "batchId": "batch-uuid",
  "documentId": "doc-uuid",
  "jobId": "job-uuid",
  "attempt": 1,
  "objectKey": "opaque/org-id/doc-id/version-id",
  "contentSha256": "...",
  "pipelineVersion": "clinical-intake-v1"
}
```

The event includes opaque storage identifiers and metadata only. The worker retrieves bytes using workload identity/service credentials from the object store. Do not include signed URLs in durable Kafka messages; they may expire and can leak access.

## Processing stages

1. **Intake validation:** validate identity, organization and encounter access, file type/size/count, checksum, malware status, and duplicate policy. Quarantine rejected files and show a safe reason.
2. **Object persistence:** store the original immutable object encrypted at rest under a random opaque key. Store filename only as escaped display metadata. Keep retention/deletion policy explicit.
3. **OCR and normalization:** Python worker selects text extraction for digital PDFs/text or OCR adapter for scans, preserving page numbers and source offsets. Detect unsupported, encrypted, empty, or poor-quality files and route them to manual review.
4. **Clinical extraction:** extract diagnoses, symptoms, procedures, orders, treatments, dates, and negation/uncertainty into schema-validated JSON. Every extracted fact must include document/page/offset evidence and model/rule provenance. Do not silently fill absent facts.
5. **RAG retrieval:** query only approved, licensed, versioned reference material using metadata filters (organization permissions, jurisdiction, code system, effective date, specialty, payer and product when applicable). Combine keyword and vector retrieval; return source IDs and pinpoint citations. Retrieval context is supporting reference material, not clinical evidence from the patient note.
6. **Code and rule analysis:** generate candidate codes only from the approved scope and retrieved reference set. Distinguish documented evidence, retrieved coding guidance, configured payer edits, and model inference in result types. Mark ambiguity and unsupported recommendations for review.
7. **Persist findings:** save a versioned assessment linked to input hash, pipeline/config/model versions, reference-set version, extracted facts, evidence anchors, candidates, checks, and risk reasons. Store no provider secret or unbounded raw prompt in logs.
8. **Review handoff:** when required stages complete, update job/batch state and emit a result event/outbox entry. The UI opens a coder review; no AI path finalizes a code.

## RAG data design

Keep separate collections or strict metadata partitions for (a) clinical-document chunks and (b) approved external coding/payer references. Patient-note retrieval is scoped to the same authorized organization and encounter; coding-reference retrieval has its own license and effective-date filters. Avoid a global vector search that can mix tenants or versions.

Suggested `reference_chunk` metadata: `chunk_id`, `source_id`, `source_type`, `code_system`, `jurisdiction`, `payer_id`/product where applicable, `specialty`, `effective_from`, `effective_to`, `edition`, `license_id`, `permitted_use`, `content_hash`, `page/section`, `embedding_model_version`, and embedding vector. Suggested document chunk metadata includes `tenant_id`, `encounter_id`, `document_id`, `document_version`, page/offset anchors, OCR confidence, and retention class. Apply authorization filters before vector/keyword ranking, not after results are returned.

Use PostgreSQL/pgvector for a bounded local PoC if expected corpus and concurrency are modest. Azure AI Search is an alternative when managed search, hybrid retrieval, filters, and operational scale justify it. Do not operate both as independent sources of truth. A coding reference ingestion pipeline needs provenance, license controls, version/effective-date management, re-index/revocation processes, and an approval workflow before content becomes retrievable.

## Java vs Python responsibility

| Concern | Owner | Reason |
| --- | --- | --- |
| OIDC, role/tenant authorization, encounter access | Spring gateway + Java workflow | Existing browser trust boundary and domain ownership |
| Batch/document metadata, idempotency, status, audit | Java claim/intake workflow | Durable transactions and consistency with claim/audit/outbox data |
| Upload intent and completion verification | Java workflow + object-storage adapter | Authorization and lifecycle policy; never disclose long-lived credentials |
| Outbox and dispatch to Kafka through Dapr | Java workflow | Atomic state + event creation |
| OCR, text normalization, chunking, embedding, RAG and structured clinical extraction | Python worker service | Existing Python analyzer, ML/provider libraries, independent scaling |
| Claim final review and approval | Java claim workflow | Existing review and audit boundary; human gate |
| Storage of authoritative workflow state | PostgreSQL | Durable record; Redis is not the job ledger |

This avoids two services independently owning job status. If the team later elects Python to own orchestration, move the entire job ledger and state transitions with it; do not split state-machine ownership across Java and Python.

## Failure, retry, and concurrency design

- Partition/route work by `documentId` when per-document ordering matters; documents in one batch may run concurrently under configurable quotas.
- Bound concurrency per organization, pipeline, and provider. Add back-pressure and a visible queued state instead of making upload requests wait.
- Use stage checkpoints and content/version hashes so a retry resumes the failed stage without repeating completed costly work.
- Use exponential backoff with jitter for transient errors, bounded attempts, then a dead-letter topic and operator replay workflow. Permanent validation failures should not retry.
- Store failure code, stage, attempt, and sanitized details; keep protected diagnostic detail in access-controlled logs.
- On duplicate/out-of-order events, compare expected state/version and acknowledge safely; record dedupe by `eventId`/stage idempotency key.
- Propagate `traceparent` across gateway, Java, Dapr, Kafka, Python and provider adapters; propagate `correlationId`, `batchId`, `documentId`, `jobId`, and `attempt` as structured log fields. Use OpenTelemetry instrumentation and trace sampling appropriate to sensitive traffic. Never use a request thread ID as correlation.
- Add metrics for queue age/depth, stage duration, success/failure by safe category, retry/dead-letter count, OCR quality, token/provider usage, and user-visible completion time. Avoid patient IDs, note excerpts, and raw filenames as metric labels.

## UI flow changes

1. Add a **Documents** / **New batch** entry from the claim queue.
2. Select an encounter and add multiple files; show accepted formats, size/page limits, and privacy notice before upload.
3. Show a preflight review: file name, detected type/size, duplicate warning, and remove action.
4. Submit batch, show per-file transfer progress and separate processing stage/status. Allow navigation away while job IDs remain trackable.
5. Show retry only for eligible failures; show safe reason and support/download original where allowed.
6. When analysis completes, link each document to extracted findings, citations, validation flags and coder review. Display source page and highlighted excerpt; distinguish patient-note evidence from coding-reference citation.
7. Keep approve/correct/reject behind required coder comment and persist decision against assessment version.

The prototype can simulate these interactions locally, but should label them clearly. Production React must use resumable/chunked upload only if object-store and security design support it; it must not keep file bytes in browser local storage.

## Infrastructure impact

### Local Podman

- Add a private object storage service and persistent volume (MinIO is a candidate); configure bucket initialization, health checks, restricted internal network, and local-only credentials from `.env`.
- Add a Dapr Kafka component/topic for `document-jobs` and `document-results` or use a versioned shared topic with explicit event types and consumer groups. Keep current `claim-events` semantics separate unless one topic taxonomy is intentionally designed.
- Add a Python worker/consumer deployment (can initially extend analyzer image, preferably a distinct `document-worker` app ID if its scale/security differs). Worker connects through Dapr and uses app-token/JWT/service identity policy appropriate to non-user background work.
- Add `documents` / `document_chunks` / job tables and Flyway migrations in the owning Java service; keep pgvector extensions/schema and index creation versioned. Consider a separate DB/schema for large reference corpus if it causes transaction or lifecycle coupling.
- Add local fake/stub OCR, embeddings, and model provider profiles for synthetic demos. Do not make an Azure account required for Podman setup.
- Extend Prometheus scrape/config, Grafana dashboard, Splunk structured events, health checks, and CI container build/scan targets.

### Cloud deployment

The repository’s Terraform module only manages containers on an existing Docker-compatible host. A cloud design must separately choose and provision object storage, managed PostgreSQL/pgvector or Azure AI Search, Kafka-compatible messaging, identity, secrets, network, DNS/TLS, backups, retention, and worker scaling. Do not run infrastructure Terraform automatically against an unspecified cloud. Add provider-specific Terraform modules only after provider and security requirements are selected.

## Security and clinical governance

- Upload authorization is bound to tenant, encounter, and uploader; use least-privilege and short-lived object access.
- Encrypt in transit and at rest; malware scan before processing; isolate quarantine; redact secrets and minimize logs.
- Define PHI handling, retention, deletion, legal hold, backups, data residency, subprocessors, and model-provider no-training/retention terms before real records.
- Treat documents and retrieved reference text as untrusted input; defend against prompt injection and document-borne instructions. The model must not execute instructions found in clinical text.
- Validate code system, release year/effective date, and reference license at ingestion and retrieval. CPT and payer material have licensing/access restrictions.
- Record recommendation provenance and evidence, allow a reviewer to inspect both, and keep certified coder sign-off mandatory.
- Establish clinical validation, bias/error monitoring, rollback, and model/rule change approval before pilot.

## Delivery increments and acceptance criteria

### Increment A — durable intake skeleton

Create batch/document state and outbox, private object storage adapter, authenticated create/complete/status APIs, checksums, idempotency, and a local UI upload/status flow. No AI inference required.

**Acceptance:** multi-file batch creates stable IDs; retrying requests creates no duplicate jobs; objects remain private; restart retains status; unauthorized tenant/encounter access is rejected; upload and job events can be traced by correlation ID.

### Increment B — extraction and audit evidence

Add Python worker, text/OCR adapter, safe schema extraction, page-level evidence anchors, stage checkpoints, retry/dead-letter handling, and review UI handoff.

**Acceptance:** supported synthetic notes yield structured facts with source page/offset; ambiguous/unsupported input is flagged; duplicate/out-of-order events do not duplicate results; failure can resume at the failed stage; logs contain IDs but no raw note text.

### Increment C — governed RAG and recommendations

Load a small properly licensed and versioned coding reference set, implement filtered hybrid/vector retrieval and citations, and build recommendations against a defined narrow specialty and configured mock payer rules.

**Acceptance:** each proposed code links both to clinical evidence and reference citation; retrieval respects tenant/scope/effective-date/license filters; unsupported recommendations are rejected or flagged; coder approval remains mandatory; review metrics and audit report can be exported without adding unauthorized PHI.

## Open product decisions

- Supported formats, maximum file/page/batch sizes, duplicate policy, and retention period.
- Whether a batch maps to one encounter or may contain multiple encounters (recommend one encounter per batch initially).
- Local object storage choice and cloud provider.
- Coding reference licensing, versions, specialty scope, and payer policy sources.
- OCR and embedding model/provider, region, privacy terms, and evaluation data.
- Whether source documents and evidence excerpts can be downloaded by each role.
- Queue service-level targets, retry limits, dead-letter ownership, and manual replay permissions.

