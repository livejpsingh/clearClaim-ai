# ClearClaim High-Level Design

## 1. Purpose and scope

This document describes the repository’s current proof-of-concept architecture. It focuses on the user workflow, trust boundaries, service ownership, event processing, and local/deployment infrastructure. It does not claim production clinical validation.

## 2. System context

```mermaid
flowchart LR
  Coder[Certified coder / reviewer] --> UI[React UI + Nginx]
  UI -->|OIDC access token| GW[Spring Boot API gateway]
  GW <--> KC[Keycloak OIDC]
  GW -->|Dapr service invocation| API[Claim workflow service]
  GW -->|Dapr service invocation| PROF[User profile service]
  API -->|Dapr invocation| PY[Python analyzer]
  API -->|Dapr invocation + JWT| TV[Java token validator]
  API --> DB[(PostgreSQL + pgvector)]
  PROF --> DB
  API -->|transactional outbox| DB
  API -->|Dapr pub/sub| K[Kafka: claim-events]
  K -->|Dapr subscription| PY
  PY --> HEC[Splunk HEC]
  API --> R[(Redis / Dapr state)]
  PROF --> R
  GW --> R
  API --> MET[Prometheus]
  PY --> MET
  PROF --> MET
  GW --> MET
  D[Grafana] --> MET
  SQ[SonarQube] --> SQDB[(Sonar PostgreSQL)]
```

The diagram is conceptual. Dapr sidecars sit beside the gateway, claim service, profile service, analyzer, and validator. Prometheus scrapes service and sidecar metrics. Structured request/event logging reaches Splunk through the configured HEC path.

## 3. Main components

| Component | Responsibility | Public exposure |
| --- | --- | --- |
| React + Nginx | OIDC sign-in, work queue, claim review, profile UI; proxies `/api` | Local web port 5173 |
| Spring gateway | First application API boundary, JWT validation, request routing via Dapr | Local API port 8081 |
| Claim workflow service | Claim reads, review decisions, audit records, analysis/validation orchestration, transactional outbox | Internal |
| Profile service | Read/update caller’s own profile using token subject | Internal |
| Python analyzer | Synthetic clinical note analysis and claim validation; consumes claim events | Internal |
| Java token validator | Independent validation of JWT and Dapr app-token credentials | Internal |
| Keycloak | Local OIDC issuer and demo realm/client | Local port 8080 |
| PostgreSQL + pgvector | Claim data, review audit, event outbox, profile schema; vector extension available | Local port 5432 |
| Redis | Dapr state component | Local port 6379 |
| Kafka | Durable `claim-events` pub/sub topic via Dapr | Internal |
| Splunk | HEC structured event and log search | Local web 8000 / HEC 8088 |
| Prometheus + Grafana | Metrics scraping and dashboards | Local ports 9090 / 3000 |
| SonarQube | Static analysis with separate PostgreSQL store | Local port 9000 |

## 4. Trust and identity

The browser signs in through Keycloak and sends the resulting bearer access token only to the Spring gateway. The gateway validates the token issuer/signature/expiry and uses Dapr service invocation for internal calls. The claim and profile services independently validate the forwarded JWT and require the configured Dapr app token on application routes. The claim service calls a separate Java token-validator through Dapr for protected workflow actions. The analyzer is protected by the Dapr app-token middleware.

Review authorization additionally requires the `coder` role. Profile identity is derived from the authenticated token subject; the caller does not select another user by supplying a subject in the profile request. Local `.env.example` credentials are development-only. Production identity, secret distribution, TLS, least-privilege roles, token audience, key rotation, and network policies require environment-specific hardening.

## 5. Data and event design

- Claim workflow and reviewer audit data live in PostgreSQL. Spring Boot runs versioned Flyway SQL migrations at startup.
- The profile service owns the `profile_service` schema and its own migration history.
- A claim change and its event-outbox record are committed together. The dispatcher publishes pending outbox records through Dapr to Kafka topic `claim-events`.
- The analyzer is the Dapr subscription consumer and forwards received structured events to Splunk HEC. The current delivery semantics are at least once; downstream consumers should deduplicate by `eventId`.
- Redis is configured as Dapr state. The current domain-of-record claim and profile persistence is PostgreSQL.
- pgvector is available in the local PostgreSQL image; it is not evidence that production embeddings or semantic retrieval are implemented.

## 6. Runtime and deployment

Podman Compose builds/runs the demo locally, including application containers, Dapr sidecars, databases, identity, event broker, and observability. Dockerfiles define portable image build contexts. Terraform under `infra/terraform/docker-host` manages containers on an already available Docker API-compatible host (including a suitably configured Podman endpoint); it does not provision cloud compute, network, DNS, load balancing, or managed databases. GitHub Actions runs CI checks and publishes tagged images; it does not apply Terraform. Select a cloud provider and state/secrets/network model before attaching an automated deployment job.

## 7. Key qualities and limitations

- **Human control:** final review actions require authenticated coder authorization and comments.
- **Auditability:** review audit rows and outbox events capture workflow decisions.
- **Service boundaries:** gateway, claim, profile, analyzer, and validator have distinct runtime responsibilities.
- **Observability:** metrics use Prometheus/Grafana; structured events/logs use Splunk HEC.
- **PoC limitation:** deterministic synthetic rules and fixtures are not authoritative coding, eligibility, authorization, or medical-necessity decisions.

## 8. Proposed document intake and RAG extension

Document upload, batch processing, OCR, and RAG are not implemented today. The recommended extension keeps authorization, job state, idempotency, audit, and transactional outbox ownership in the Java claim/intake workflow; Python workers perform extraction, chunking, embeddings, retrieval, and structured findings. The React client uploads file bytes to private object storage using short-lived scoped upload intents, then tracks `batchId`/`documentId` status through the gateway. Kafka/Dapr carries metadata-only job events; PostgreSQL remains the durable job ledger and pgvector can support a bounded local reference index. See [the detailed proposal](DOCUMENT-INGESTION-RAG.md).

