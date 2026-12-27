# ClearClaim Sequence Flows

## 1. SSO sign-in and dashboard load

```mermaid
sequenceDiagram
  actor C as Coder
  participant UI as React UI
  participant KC as Keycloak
  participant GW as Spring gateway
  participant DG as Gateway Dapr sidecar
  participant DA as Claim API Dapr sidecar
  participant API as Claim workflow service
  participant DB as PostgreSQL
  C->>UI: Open application
  UI->>KC: OIDC authorization redirect
  KC-->>UI: Authorization response / access token
  UI->>GW: GET /api/dashboard + bearer token
  GW->>GW: Validate JWT issuer, signature, expiry
  GW->>DG: Invoke claim service with identity + Dapr app token
  DG->>DA: Service invocation
  DA->>API: GET /api/dashboard
  API->>API: Validate JWT and Dapr app token
  API->>DB: Read claims and risk summaries
  DB-->>API: Claim rows
  API-->>UI: Dashboard response through Dapr and gateway
```

## 2. Analyze, review, and publish event

```mermaid
sequenceDiagram
  actor C as Certified coder
  participant UI as React UI
  participant GW as Spring gateway
  participant API as Claim workflow service
  participant TV as Java token validator
  participant PY as Python analyzer
  participant DB as PostgreSQL
  participant K as Kafka via Dapr pub/sub
  participant H as Splunk HEC
  C->>UI: Open claim and request analysis
  UI->>GW: POST /api/analyze + bearer token
  GW->>API: Invoke through Dapr
  API->>TV: Validate JWT and Dapr app token through Dapr
  TV-->>API: Validation result
  API->>PY: POST /analyze through Dapr
  PY-->>API: Diagnoses, code suggestions, evidence, gaps, checks, risk
  API->>DB: Persist workflow change and outbox event in one transaction
  API-->>UI: Findings and risk summary
  Note over API,DB: Outbox dispatcher retries pending events
  API->>K: Publish claim event through Dapr
  K-->>PY: Deliver subscribed claim event
  PY->>H: Structured event/log through HEC
  C->>UI: Approve, reject, or correct with comment
  UI->>GW: POST /api/claims/{id}/review
  GW->>API: Invoke through Dapr
  API->>TV: Validate workflow caller token
  API->>DB: Save decision, audit record, and outbox event
  API-->>UI: Review result
```

## 3. Profile read and update

```mermaid
sequenceDiagram
  actor U as Signed-in user
  participant UI as React UI
  participant GW as Spring gateway
  participant PS as Profile service
  participant DB as PostgreSQL profile_service schema
  U->>UI: Open profile menu
  UI->>GW: GET /api/profile + bearer token
  GW->>PS: Dapr invocation with bearer identity and app token
  PS->>PS: Validate issuer/JWT and Dapr app token
  PS->>DB: Resolve profile by authenticated subject
  DB-->>UI: Profile data through service and gateway
  U->>UI: Edit allowed profile fields and save
  UI->>GW: PUT /api/profile
  GW->>PS: Dapr invocation
  PS->>DB: Update current subject's profile
  DB-->>UI: Updated profile
```

## 4. Claim event path

```mermaid
sequenceDiagram
  participant API as Claim service
  participant DB as PostgreSQL outbox
  participant D as Dapr pub/sub
  participant K as Kafka topic claim-events
  participant PY as Python analyzer subscription
  participant H as Splunk HEC
  API->>DB: Commit domain state + outbox event atomically
  API->>DB: Dispatcher reads pending event
  API->>D: Publish event with eventId
  D->>K: Deliver to topic
  K->>D: Topic event
  D->>PY: POST /events/claim-events
  PY->>H: Send structured event/log
  PY-->>D: SUCCESS acknowledgement
  Note over API,H: Delivery is at least once; consumers deduplicate by eventId
```

## 5. Proposed asynchronous document batch and RAG flow

This is a design proposal; these endpoints and components are not implemented yet.

```mermaid
sequenceDiagram
  actor C as Coder
  participant UI as React UI
  participant GW as Spring gateway
  participant J as Java intake workflow
  participant DB as PostgreSQL job ledger/outbox
  participant O as Private object storage
  participant K as Kafka via Dapr
  participant W as Python document worker
  participant OCR as OCR / extraction adapter
  participant V as pgvector reference index
  C->>UI: Select encounter and multiple files
  UI->>GW: POST /api/document-batches + manifest + idempotency key
  GW->>J: Validate JWT, role, tenant, encounter access
  J->>DB: Create batch/documents and upload intents state
  J-->>UI: batchId, documentIds, short-lived scoped upload URLs
  UI->>O: Upload each file directly; show per-file progress
  UI->>GW: POST each document complete + checksum
  GW->>J: Verify object metadata and caller authorization
  J->>DB: Mark uploaded + create outbox event atomically
  J-->>UI: 202 Accepted with stable jobId/correlationId
  J->>K: Dispatch metadata-only document.processing.requested event
  K->>W: Deliver event (may redeliver)
  W->>DB: Claim/check idempotent stage and current version
  W->>O: Read object with worker identity
  W->>OCR: Extract text while preserving page anchors
  OCR-->>W: Text, pages, quality and safe errors
  W->>V: Filtered hybrid/vector retrieval of authorized reference chunks
  V-->>W: Versioned source IDs and citations
  W->>DB: Persist findings, evidence, provenance, stage checkpoint
  W->>K: Publish document.processing.completed or failed
  K->>J: Consume result; update job/batch aggregate state
  UI->>GW: Poll status or receive authorized notification
  GW-->>UI: Per-document stages and safe errors
  UI->>GW: GET findings after completion
  GW-->>UI: Evidence-linked results for certified coder review
  Note over UI,W: Correlation uses batchId/documentId/jobId/eventId and W3C trace context, never a held request thread
```

