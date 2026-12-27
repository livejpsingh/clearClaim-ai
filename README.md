# ClearClaim — AI coding and denial prevention PoC

ClearClaim is a local, synthetic-data workflow for clinical note review, coding suggestions, claim validation, denial risk prioritization, and mandatory certified-coder sign-off. AI output is advisory; only an authenticated reviewer can finalize a code decision.

Project documentation and design assets are in [`docs/`](docs/executive-summary.md): executive summary, business problem statement, high- and low-level architecture, Mermaid sequence flows, editable draw.io diagram, and the [document intake, batch processing, and RAG proposal](docs/architecture/DOCUMENT-INGESTION-RAG.md). The standalone prototype at [`docs/prototypes/claim-ui-prototype.html`](docs/prototypes/claim-ui-prototype.html) simulates SSO, review, profile, and per-file batch status with in-memory data; it does not upload selected file contents.

## Local stack

- React + Vite review dashboard
- Spring Boot 3.5 / Java 25 API gateway, claim workflow service, Java token validator, and user profile service
- Python FastAPI analysis service (deterministic demo rules; no external AI credentials)
- PostgreSQL with pgvector, Redis for Dapr state, Kafka for domain events, Keycloak SSO, and Dapr sidecars
- SonarQube Community Build with its own PostgreSQL database
- Splunk Enterprise with HEC event ingestion
- Podman Compose for local orchestration

## Run locally

Requires Podman with a running machine, and `podman compose` (or the Podman Compose provider). From this directory:

```powershell
Copy-Item .env.example .env
podman compose up --build -d
```

Open <http://localhost:5173>. Sign in with **coder / coder-demo-25**. Keycloak administration is at <http://localhost:8080> (admin / admin-demo-25). The imported `clearclaim` realm uses a local demo-only client and role mapping.

For the full list of service URLs, usernames, passwords, tokens, and diagnostic links, see [`docs/DEVELOPER-ACCESS.md`](docs/DEVELOPER-ACCESS.md).

To stop the stack, run `podman compose down`. Add `-v` only when you want to remove the local database and Keycloak data too.

## Demo flow

1. Open a synthetic encounter from the work queue.
2. Review note evidence, proposed ICD-10-CM/HCPCS codes, gaps, and payer edits.
3. Enter a reviewer comment and approve, reject, or modify a recommendation. Finalization requires a comment and reviewer identity.
4. Reopen the encounter to see the persisted decision and audit history.

The demo coding catalogue and payer rules are illustrative fixtures, not licensed coding references or production coverage policy. Replace them with appropriately licensed, versioned references and payer configuration before real use. The local demo user is not a production identity provider setup.

## Services and APIs

| Service | Local URL | Purpose |
| --- | --- | --- |
| Dashboard | http://localhost:5173 | Coder work queue and review |
| Spring API gateway | http://localhost:8081/api | Authenticates UI requests and routes claims and profiles through Dapr |
| Claim workflow service | internal only | Claim persistence, review workflow, token-validation calls, and event outbox |
| User profile service | internal only | Per-user profile read and update, reached through Dapr |
| Python analyzer | internal only | Synthetic note extraction and checks, called by the Spring gateway through Dapr |
| Keycloak | http://localhost:8080 | Local OIDC SSO |
| PostgreSQL | localhost:5432 | Encounter and audit persistence; pgvector enabled |
| Redis | localhost:6379 | Dapr state component |
| Redis Insight | http://localhost:5540 | Visual browser for Redis keys, TTLs, and memory |
| Kafka | internal only | Durable claim workflow event topic consumed through Dapr |
| Kafka UI | http://localhost:8085 | Visual browser for Kafka topics, messages, and consumer groups |
| SonarQube | http://localhost:9000 | Static code analysis (Community Build) |
| Splunk Web | http://localhost:8000 | Local log and event search (`admin` / `ClearClaimSplunk-Local-2026`) |
| Splunk HEC | http://localhost:8088/services/collector/event | Structured event ingestion from the Kafka consumer and Python service logs (health: `/services/collector/health`; `/` returns `404` by design) |
| Prometheus | http://localhost:9090 | Gateway, claim, profile, analyzer, and Dapr metrics |
| Grafana | http://localhost:3000 | ClearClaim service overview dashboard (`admin` / `ClearClaimGrafana-Local-2026`) |
| Token validator | internal only | Java/JWT and Dapr app-token validation |

Useful endpoints: `GET /api/dashboard`, `GET /api/claims/{id}`, `POST /api/claims/{id}/review`, `GET /api/claims/{id}/audit`, `POST /api/analyze`, `POST /api/validate`, `GET /api/profile`, and `PUT /api/profile`.

The browser obtains an OIDC access token from Keycloak and calls only the Spring gateway. The gateway validates issuer, signature, and expiry, then routes claim and profile requests through its Dapr sidecar. The claim workflow service and profile service independently validate the forwarded JWT and the Dapr app token. The claim workflow service calls the separate Java token-validator for review, analysis, and validation actions; analysis is then invoked through Dapr in Python. Internal services have no published host ports.

Review, analysis, and validation events are first written to the PostgreSQL outbox in the same transaction as the claim workflow change. A scheduled dispatcher publishes them through Dapr to Kafka topic `claim-events`; the analyzer subscribes and forwards structured events to Splunk HEC. This is an at-least-once delivery path, so consumers should use `eventId` for deduplication. Python service request logs also go to HEC. In Splunk Search, start with `index=main source=clearclaim-analyzer` or `index=main service=clearclaim-api`.

Prometheus scrapes Spring Actuator, the Python analyzer, and Dapr runtime metrics every 15 seconds. Grafana provisions a Prometheus data source and the ClearClaim Service Overview dashboard automatically.

The local SonarQube service uses a separate PostgreSQL database and persistent volumes. On first visit, sign in with Sonar's initial `admin` / `admin` credentials and set a new local admin password. Create a project analysis token, add it to `.env` as `SONAR_TOKEN`, then run:

```powershell
podman compose --profile scan run --rm sonar-scanner
```

The example `.env` values are development-only shared secrets. Change them before exposing this Podman network or using anything beyond synthetic local data. The Splunk container is configured with the local evaluation license/general-terms startup flags requested by this local demo; review the current Splunk terms for your own use.

## Database migrations

Spring Boot runs Flyway at service startup. Versioned SQL under `services/api/src/main/resources/db/migration` creates the claim schema, demo claims, and durable event outbox. The profile service owns a separate `profile_service` PostgreSQL schema and its own migration history. PostgreSQL must be ready first. Do not edit an applied migration: add a new `V<number>__description.sql` file instead.

## Release images and infrastructure deployment

Pull requests and pushes to `main` run Java, Python, React, and Terraform checks in GitHub Actions. Pushing a `v*` tag runs the same checks and publishes versioned service images to GHCR. The Terraform module is in `infra/terraform/docker-host`; it deploys the app and observability containers to an existing Docker API compatible host, including Podman configured for Docker API compatibility. It does not create a cloud VM, network, load balancer, or managed database because no cloud provider has been selected.

For a cloud VM, first provision a Docker compatible engine and DNS/TLS endpoint with your chosen cloud tools. Configure a protected remote Terraform state backend in your deployment pipeline, then copy `infra/terraform/docker-host/terraform.tfvars.example` to a private tfvars file and set the GHCR namespace, release tag, public host, and unique secrets. Log the target engine into GHCR so it can pull release images. For remote Docker API access, use TLS certificate material and set `docker_host`, `docker_ca`, `docker_cert`, and `docker_key` through protected Terraform variables. Run `terraform init`, `terraform plan`, and `terraform apply` from that module. The example provider can manage container images and containers after an engine exists; it is not a substitute for the cloud provider's compute/network Terraform provider.

The module exposes the dashboard, gateway, and Keycloak on configured host ports. SonarQube, Splunk, Prometheus, and Grafana bind to loopback on the engine host; use an SSH tunnel or a private network to reach them. Put a TLS reverse proxy in front of public endpoints, configure its host/port routing to match `web_port`, `api_port`, and `keycloak_port`, and set `public_scheme = "https"` before a public deployment. GitHub Actions currently publishes release images but does not run `terraform apply`; attach the module to a cloud-specific runner and remote state only after choosing the cloud and its access model.

For a GitLab runner, the same repository checks and container build contexts can be moved to `.gitlab-ci.yml`; this repository currently uses GitHub Actions as its CI runner configuration.

## Team module boundaries

The requirement's parallel work units map to these contracts:

| Work units | Module | Contract |
| --- | --- | --- |
| UOW-01/02 | Analyzer document extraction | `POST /api/analyze` → structured diagnoses, codes, evidence, gaps, checks |
| UOW-03 | Coding recommendations | `codes[]` in the analyzer/claim payload; each item carries system, label, confidence, and evidence |
| UOW-04/05 | Documentation and coding validation | `gaps[]`, `checks[]` with severity and explanation |
| UOW-06/07 | Medical necessity and claim edits | `POST /api/validate` → required fields, mock eligibility, authorization, duplicate, consistency checks |
| UOW-08/09 | Risk and prioritized work queue | `risk`, `riskScore`, `status` on `GET /api/dashboard` claims |
| UOW-10/11 | Clarification and coder workflow | Dashboard review panel and `POST /api/claims/{id}/review`; comment is mandatory |
| UOW-12 | Integration and audit | PostgreSQL `review_audit`, `GET /api/claims/{id}/audit`, Dapr `claim-events` pub/sub, structured logs, and Splunk HEC |

`POST /api/analyze` accepts `{"note":"...","encounter_id":"..."}`. `POST /api/validate` accepts `claim_id`, `payer`, `member_id`, `diagnoses[]`, `procedures[]`, `authorization_id`, and `existing_claim_ids[]`. Replace deterministic analyzer logic, synthetic embeddings, and mock payer edits with approved sources and licensed references before any production use.

