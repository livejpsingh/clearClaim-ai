# ClearClaim — Architecture Review & Improvement Roadmap

Read-only technical and business-value review of the ClearClaim PoC, mapped to core engineering, cloud-native, observability, security, healthcare-domain, and Responsible AI capabilities.

---

## 1. Executive Assessment

ClearClaim already has a solid **PoC foundation**:
- **Application stack:** React + Vite dashboard (`web`), Spring Boot 3.5 / Java 25 services (`gateway`, `api`, `profile-service`, `token-validator`), Python 3.13 / FastAPI analyzer (`analyzer`)
- **Data & messaging:** PostgreSQL with `pgvector` (Flyway `V1–V4`), Redis (`claim-state`), transactional outbox → Kafka (KRaft) → Dapr sidecars, Keycloak OIDC (`clearclaim` realm)
- **Local operations & observability:** Prometheus (10 scrape targets, 7 alert rules), Grafana (`ClearClaim Service Overview`), Splunk Enterprise + HEC (`ClearClaim Observability Overview`), Redis Insight (`:5540`), Kafka UI (`:8085`), SonarQube (`:9000`), and Terraform (`infra/terraform/docker-host`)

**Biggest gaps relative to the core business objective** (preventing claim denials, accelerating certified-coder review, and ensuring audit-ready healthcare compliance):
1. **Document intake is still mocked:** `Documents & uploads` runs client-side without real file upload, parsing, or async ingestion into Kafka/`pgvector`.
2. **Payer edits & eligibility are mock rules:** No adapter contracts yet for **X12 270/271** (eligibility), **X12 278** (prior auth), or **HL7 v2 / FHIR** note ingestion.
3. **RAG retrieval is offline hash-based PoC quality:** Deterministic 64-dim SHA-256 embeddings over 7 seed rows — no chunking, no hybrid lexical+vector search, no PHI redaction, and no evaluation harness.
4. **Enterprise resilience, observability & security are PoC-grade:** No Resilience4j policies, no Kafka DLQ/idempotency store, no OpenTelemetry distributed tracing, only `analyzer` ships logs to Splunk, HTTP-only transport, and shared local dev tokens.

---

## 2. Skill-to-Project Improvement Matrix

| Capability Area | Recommended ClearClaim Improvement | Core Business Impact |
| --- | --- | --- |
| **Healthcare Domain** (`HL7 v2`, `X12 270/271/278`, `payer APIs`, `HIPAA`) | Replace mock payer edits with adapter interfaces for **X12 270/271** (eligibility), **X12 278** (prior authorization), and **HL7 v2 / FHIR** `DocumentReference` ingestion (backed by deterministic local simulators). | Directly targets top denial drivers: missing prior auth & eligibility (e.g. `CLM-24091` CGM gap). |
| **AI / GenAI & Responsible AI** (`RAG`, `chunking`, `LangGraph`, `PII redaction`, `human approval`, `Langfuse`) | Upgrade `rag_service.py` to **hybrid BM25 + dense vector retrieval** with chunked policy/coding guidelines, **PHI redaction** before indexing/logging, citation checks, and an offline eval harness (recall@k, hallucination/scope gates). Optionally orchestrate Extractor → Coder → Payer-Edit Validator → Summary via **LangGraph**. | Higher coding accuracy, explainable citations for certified coders, and safe healthcare AI compliance. |
| **Backend & Resilience** (`Spring Boot`, `Resilience4j`, `Kafka`, `idempotency`, `OpenAPI`) | Add **Resilience4j** (timeouts, retries, circuit breakers, bulkheads) on `gateway`/`api` outbound calls. Add **`eventId` deduplication** (`processed_events` table / Redis) and a **Kafka DLQ (`claim-events-dlq`)**. Standardize contract-first **OpenAPI** (REST) and **AsyncAPI** (Kafka). | Prevents duplicate audits, cascading outages, and lost claim events under load. |
| **Data & Storage** (`PostgreSQL`, `indexing`, `partitioning`, `Redis`, `pgvector`) | Partition `review_audit` and `event_outbox` by date; add Redis caching for coding knowledge lookups and payer rules; add `document_chunks` and `ingestion_jobs` tables for real batch intake. | Faster queue/review latency and scalable audit history. |
| **Cloud, DevOps & Kubernetes** (`Kubernetes`, `Helm`, `Terraform`, `GitHub Actions`) | Install local **`kind`/`minikube` + `kubectl` + `helm`**; create Helm charts (or Kustomize overlays) for all services and deploy **`kube-prometheus-stack`** with `ServiceMonitor` / `PrometheusRule` CRDs and Alertmanager routing. Keep Terraform for cloud VPC, managed DB, and Secrets Manager / Key Vault. | True cloud-native parity with production Kubernetes deployments. |
| **Observability & SIEM** (`OpenTelemetry`, `Prometheus`, `Grafana`, `Splunk`) | Instrument Java, Python, and Dapr with **OpenTelemetry** (`traceId` / `correlationId` across Gateway → API → Dapr → Kafka → Analyzer). Ship **all service logs** (`api`, `gateway`, `profile-service`, `token-validator`, `keycloak`, `nginx`) to dedicated Splunk indexes (`clearclaim_app`, `clearclaim_security`, `clearclaim_audit`) with retention and scheduled security alerts. | End-to-end forensic traceability from UI click to Kafka event to Splunk search. |
| **Security & DevSecOps** (`OAuth2/OIDC`, `Zero Trust`, `OWASP`, `SonarQube`, `Trivy`, `Snyk`) | Enable **TLS/mTLS** (including Splunk Web/HEC and Dapr mTLS), move shared dev tokens to a Secrets Manager / Vault, enforce **per-service least-privilege HEC tokens** and Splunk RBAC, and add **Trivy/Snyk + Dependabot** to CI/CD. | Moves ClearClaim toward HIPAA / Zero-Trust readiness. |
| **Testing & Quality** (`JUnit 5`, `Mockito`, `JaCoCo`, `Playwright`, `contract tests`) | Add **Playwright** E2E tests (SSO login → queue → Analyze with RAG → coder approval → audit trail), Spring Boot + FastAPI **contract tests**, **JaCoCo** coverage gates, and load tests (`k6`/Locust) for p95/p99 latency SLOs. | Catches regressions before demos/releases and proves reliability. |
| **Frontend Architecture** (`React hooks`, `Zustand/Redux`, `design tokens`, `async state`) | Split `web/src/main.jsx` into focused modules (`ClaimQueue`, `ClaimDrawer`, `RagPanel`, `useClaimApi`), add loading skeletons/abort controllers, guard `Analyze with RAG` until the full claim `note` finishes loading, and wire `Documents & uploads` to a real multipart upload API. | Better maintainability, predictable async state, and eliminates the `selected.summary` timing race. |

---

## 3. Prioritized Implementation Roadmap

### Phase 1 — Real End-to-End Flow & Reliability *(High value, low–medium effort)*
- **Real document intake & RAG UX:**
  - Add `POST /api/documents` to accept real files, extract text, store metadata/chunks in PostgreSQL, and publish async ingestion events to Kafka.
  - Modularize `web/src/main.jsx` into components and disable/guard `Analyze with RAG` until the full claim `note` has loaded.
- **Eventing & API resilience:**
  - Add `Resilience4j` (timeout, retry, circuit breaker) on `api` and `gateway` outbound calls.
  - Add consumer-side idempotency (`processed_events` table keyed by `eventId`) and a `claim-events-dlq` dead-letter topic with monitoring alerts.
- **Automated quality baseline:**
  - Add **Playwright** smoke E2E: Keycloak login → `Analyze with RAG` → coder review decision → audit trail verification.
  - Enforce **JUnit 5 / JaCoCo** and `pytest` coverage gates in GitHub Actions, plus **Trivy** container image scanning.

### Phase 2 — Healthcare & AI Accuracy *(Core differentiator)*
- **Upgrade RAG pipeline:**
  - Move from 64-dim hash embeddings to pluggable real/local semantic embeddings, chunked payer policy documents, and **hybrid search** (PostgreSQL `tsvector` + `pgvector` cosine).
  - Add **PHI redaction** before indexing, logging, Splunk HEC emission, or any LLM prompt.
  - Create an offline **RAG evaluation harness** (golden synthetic encounters → expected ICD-10-CM/HCPCS codes, Recall@3 / Precision@3).
- **Healthcare integration contracts:**
  - Publish **OpenAPI** specs for `api`/`analyzer` and **AsyncAPI** for `claim-events`.
  - Introduce adapter interfaces for **X12 270/271** (eligibility), **X12 278** (prior authorization), and **HL7 v2 / FHIR** `DocumentReference`, backed by deterministic simulators for local testing.
- **Controlled agentic workflow (optional):**
  - Orchestrate Extraction → Coding Suggestion → Payer-Edit Validation → Denial Risk Explanation with **LangGraph** (or equivalent state machine), keeping **mandatory certified-coder sign-off** as a hard gate.

### Phase 3 — Observability, SIEM & Security Hardening *(Production readiness)*
- **Distributed tracing:**
  - Add **OpenTelemetry** auto-instrumentation across Java, Python, and Dapr so one `traceId` correlates UI request → PostgreSQL → Kafka → Splunk event.
- **Full Splunk log aggregation & SIEM:**
  - Create dedicated Splunk indexes (`clearclaim_app`, `clearclaim_security`, `clearclaim_audit`) with explicit retention policies.
  - Forward logs from `api`, `gateway`, `profile-service`, `token-validator`, `keycloak` (auth/admin events), and `web` (nginx) via OpenTelemetry Collector or Fluent Bit/Vector.
  - Add scheduled Splunk alerts (repeated 401/403s, failed logins, DLQ spikes, HEC failures) and **Alertmanager** routing for Prometheus alerts.
- **Zero-Trust & secrets management:**
  - Enable TLS on Splunk Web/HEC, Dapr mTLS, and the public reverse proxy.
  - Replace shared local dev tokens with per-service scoped tokens stored in a Secrets Manager / Vault with rotation policies.

### Phase 4 — Cloud-Native Kubernetes & Scale *(Enterprise deployment)*
- **Local Kubernetes parity:**
  - Install `kind` (or `minikube`), `kubectl`, and `helm`.
  - Package ClearClaim as a **Helm chart** with liveness/readiness probes, resource requests/limits, HPA, and NetworkPolicies.
- **Cloud-native monitoring:**
  - Deploy **`kube-prometheus-stack`** with `ServiceMonitor` and `PrometheusRule` CRDs, migrating existing `infra/prometheus/alerts.yml` rules.
- **Performance, SLOs & data scaling:**
  - Define and enforce SLIs/SLOs (e.g., `/api/dashboard` p95 < 250 ms, `/api/analyze` p95 < 1.5 s, Kafka event delivery lag < 5 s).
  - Run automated load tests and implement table partitioning/archival for `review_audit` and `event_outbox`.

---

## 4. Suggested Success Metrics

| Category | Metric / Target |
| --- | --- |
| **Business** | Reduction in simulated denial-risk claims missing prior auth/laterality; average coder review time per claim; coding suggestion acceptance vs. modification rate. |
| **AI / RAG** | Recall@3 and Precision@3 on golden synthetic encounters; 0 unredacted PHI fields in logs/HEC. |
| **Engineering / Ops** | p95/p99 latency SLO compliance; 0% message loss on `claim-events`; 100% `traceId` propagation across HTTP → Kafka → Splunk; 0 critical CVEs in Trivy scans. |

---

## 5. Related Documentation

- [Developer Access & Credentials Guide](DEVELOPER-ACCESS.md)
- [Document Ingestion & RAG Proposal](architecture/DOCUMENT-INGESTION-RAG.md)
- [High-Level Design](architecture/HLD.md)
- [Low-Level Design](architecture/LLD.md)
