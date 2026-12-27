# ClearClaim Low-Level Design

## Repository and module map

| Path | Contents |
| --- | --- |
| `web/src/main.jsx` | React application state, Keycloak initialization, API calls, dashboard/claim/review flow |
| `web/src/components/` | Header, sidebar, footer, and profile dialog components |
| `services/gateway` | Spring Boot HTTP gateway, OIDC resource-server security, Dapr backend client |
| `services/api` | Claim controllers/DTOs, service interface and implementation, domain records, repositories, Dapr integration, security, observability/outbox |
| `services/profile-service` | Profile API, DTOs, domain, repository, service interface/implementation, security, Flyway migration |
| `services/analyzer/app` | FastAPI routes, Pydantic schemas, deterministic analysis service, Splunk HEC integration, Dapr app-token middleware |
| `services/token-validator` | Separate Java service for JWT and Dapr application token validation |
| `infra/dapr` | Dapr pub/sub, Redis state, subscription, runtime image/configuration |
| `infra/{kafka,splunk,sonarqube,grafana,prometheus,keycloak}` | Infrastructure-specific image/config and provisioning files |
| `infra/terraform/docker-host` | Container provider definitions, variables, outputs, example inputs |
| `.github/workflows` | CI checks and tag-based image publishing |

## HTTP contracts

The browser calls only the Spring gateway under `/api`. The gateway maps those routes to the claim workflow service or profile service through Dapr app IDs.

| Method and route | Owner | Purpose |
| --- | --- | --- |
| `GET /api/health` | Gateway | Gateway health |
| `GET /api/dashboard` | Claim service | Risk-prioritized synthetic claim summaries |
| `GET /api/claims/{id}` | Claim service | Claim detail, evidence, coding suggestions, flags |
| `GET /api/claims/{id}/audit` | Claim service | Reviewer decision history |
| `POST /api/claims/{id}/review` | Claim service | Approve/reject/correct with required reviewer comment |
| `POST /api/analyze` | Claim service -> analyzer | Analyze note and return structured findings |
| `POST /api/validate` | Claim service -> analyzer | Run configured demo claim edits |
| `GET /api/profile` | Profile service | Read current user profile |
| `PUT /api/profile` | Profile service | Update current user profile |
| `POST /analyze` | Python analyzer | Internal analysis contract |
| `POST /validate` | Python analyzer | Internal validation contract |
| `POST /events/claim-events` | Python analyzer | Dapr pub/sub event callback |

DTOs in `services/api/.../api/dto` and Pydantic models in `services/analyzer/app/models` define the request and response shapes. Review writes are authenticated and role-gated. Validate route field details against DTO/schema source when integrating another client.

## Claim workflow service structure

The claim service uses a layered structure:

1. `api.controller` handles HTTP mapping and validation.
2. `api.dto` isolates transport data shapes from persistence records.
3. `service.ClaimService` is the use-case contract; `service.impl.ClaimServiceImpl` coordinates workflows.
4. `domain` contains claim, audit, and outbox records.
5. `repository` interfaces and JDBC implementations persist claims, audit entries, and outbox events.
6. `integration.DaprServiceClient` invokes analyzer and token-validator app IDs.
7. `security` configures JWT resource-server checks and Dapr app-token filtering.
8. `observability` records structured request events and dispatches outbox messages.

The profile service follows equivalent `api`, `domain`, `repository`, `service`, `security` and migration boundaries. The gateway keeps routing/integration concerns separate from controller mapping. The Python service separates transport routes, schemas, analysis logic, and HEC output.

## Persistence and migrations

- `services/api/src/main/resources/db/migration/V1__claim_schema.sql`: claim and review/audit schema.
- `V2__seed_synthetic_claims.sql`: demonstration records.
- `V3__event_outbox.sql`: durable event publication queue.
- `services/profile-service/src/main/resources/db/migration/V1__profile_schema.sql`: profile schema.

Spring Boot/Flyway applies pending migrations at startup. Applied migrations are immutable; add a new numbered migration for later schema changes. SonarQube uses its own PostgreSQL container and persistent storage.

## Security path

1. Browser redirects to Keycloak OIDC and obtains an access token.
2. Browser sends the token to the gateway.
3. Gateway resource-server configuration validates issuer and JWK signature/expiry.
4. Gateway calls the owning backend through its Dapr sidecar, forwarding bearer identity and supplying the sidecar-to-app token.
5. Backend validates bearer identity and Dapr application token independently.
6. Claim service invokes the Java token-validator through Dapr on sensitive workflow paths; coder role authorization applies to review.

Do not place client secrets or real credentials in source control. Rotate local demo secrets before sharing the stack outside an isolated development environment.

## Event contract and delivery

Claim review, analysis, and validation generate domain events. The transaction writes the event into the PostgreSQL outbox. `OutboxDispatcher` later publishes through `DaprEventPublisher` to the Dapr `claim-events` pub/sub component and Kafka topic. Dapr delivers the topic event to the analyzer subscription. The analyzer logs/forwards the event to Splunk HEC and acknowledges success. Since delivery can repeat after retries or restarts, `eventId` is the consumer idempotency key. Production readiness should add explicit replay/dead-letter operations, retention policy, schema evolution rules, and alerting for old pending outbox entries.

## Observability and operations

- Spring Actuator and Python metrics endpoints are scraped by Prometheus alongside Dapr metrics.
- Grafana provisions Prometheus and the ClearClaim overview dashboard.
- Python structured logs and consumed claim events are sent to Splunk HEC; Spring emits structured request/event logs according to its filters/configuration.
- SonarQube is available as an optional local scan profile. CI currently performs build, Python compile, frontend build, and Terraform formatting/validation checks.

## Configuration and known gaps

Runtime secrets and issuer URLs are supplied by Compose environment variables from `.env`; Terraform variables configure the Docker-compatible target. The demo analyzer is deterministic and synthetic, external coding/payer integrations are absent, and the Docker-host Terraform module assumes its host already exists. Check `README.md`, `compose.yaml`, each service `application.yml`, and `infra/terraform/docker-host` for the exact local defaults before operating the stack.

## Proposed document/job modules

The current source does not contain upload, document, batch-job, OCR, or RAG modules. The proposed ownership and contracts are documented separately in [Document Intake, Batch Processing, and RAG Design](DOCUMENT-INGESTION-RAG.md). A practical Java package addition would introduce intake DTO/controller, batch/document domain records, service interface/implementation, repository, storage adapter, and event/outbox integration. Python should add worker/event consumer, document extraction adapters, chunking, retrieval, embedding, and result schemas. Keep one durable state-machine owner (Java) and do not treat worker thread identity as job correlation.

