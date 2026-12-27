# ClearClaim — Cloud Deployment Guide (Azure & AWS)

Developer-ready guide for deploying every ClearClaim microservice and infrastructure component to **Microsoft Azure** and **Amazon Web Services (AWS)** using the environment configuration files in `.github/dev.json`, `.github/qa.json`, and `.github/prod.json`.

> **Security notice:** Never commit real passwords, API tokens, or certificates into `.github/*.json`. Those files contain **URLs, service identifiers, and secret reference names only**. Inject real secrets from **Azure Key Vault**, **AWS Secrets Manager**, or **GitHub Environment Secrets**.

---

## 1. Environment Configuration Files

| File | Purpose | Auto-Deploy |
| --- | --- | --- |
| [`.github/dev.json`](../.github/dev.json) | DEV public/internal URLs, Dapr app IDs, Azure & AWS resource endpoints | Enabled (`autoDeployEnabled: true`) |
| [`.github/qa.json`](../.github/qa.json) | QA environment endpoints for integration & UAT | Enabled (`autoDeployEnabled: true`) |
| [`.github/prod.json`](../.github/prod.json) | PROD endpoints with strict TLS (`verify-full`) and internal-only ops tools | Manual approval (`approvalRequired: true`) |

---

## 2. Cloud Auto-Deploy Readiness Assessment

**Short answer:** Most backend application services (`api`, `gateway`, `profile-service`, `token-validator`, `analyzer`) already accept environment variables for their service-to-service URLs, **but the repository is NOT yet 100% auto-deploy-ready for Azure or AWS as-is.**

### What Already Works
- `.github/workflows/cd.yml` builds and publishes container images to `ghcr.io` on `v*` tags (`api`, `analyzer`, `token-validator`, `profile-service`, `gateway`, `web`, `keycloak`, `dapr-runtime`, `kafka`, `prometheus`, `grafana`).
- Spring Boot services (`api`, `gateway`, `profile-service`, `token-validator`) externalize JDBC, JWKS, Issuer, Dapr URL, Dapr App IDs, and Splunk HEC URLs via environment variables.
- Frontend (`web`) dynamically injects `CLEARCLAIM_KEYCLOAK_URL` at container startup via `web/docker-entrypoint/40-runtime-config.sh`.
- Terraform exists for single-host Docker/Podman (`infra/terraform/docker-host/`) and is validated in CI.

### What Must Be Added Before Full Auto-Deploy

| Area | Current State in Repo | Required Change for Azure / AWS Auto-Deploy |
| --- | --- | --- |
| **Nginx Upstream** | `web/nginx.conf` hardcodes `proxy_pass http://gateway:8081/api/;` | Template with `envsubst` using `GATEWAY_UPSTREAM_URL`, or route `/api/*` at the Ingress / ALB / Application Gateway layer. |
| **Dapr Components** | `infra/dapr/pubsub.yaml` hardcodes `kafka:9092` (`authType: none`, `disableTls: "true"`); `state.yaml` hardcodes `redis:6379` with empty password | Create cloud-specific Dapr component overlays using `secretKeyRef` (Key Vault / Secrets Manager / K8s Secret), SASL/IAM auth, and TLS enabled. |
| **Keycloak Production Mode** | `compose.yaml` runs `start-dev` (in-memory H2 DB); `entrypoint.sh` uses `sed` on `localhost:5173` | Switch to `kc.sh start`, configure `KC_DB=postgres` with managed PostgreSQL, set `KC_HOSTNAME`, `KC_PROXY_HEADERS=xforwarded`, and enable TLS termination at ingress. |
| **Prometheus Config** | `infra/prometheus/prometheus.yml` hardcodes static Docker hostnames (`api:8083`, `dapr-api:9090`, etc.) and `environment: development` | Replace with Kubernetes `kubernetes_sd_configs`, Azure Monitor managed Prometheus, or AWS Managed Prometheus (AMP) remote write. |
| **Terraform Cloud Modules** | Only `infra/terraform/docker-host/` exists (single VM Docker engine) | Add `infra/terraform/azure/` (AKS or ACA + ACR + Flexible Postgres + Redis + Event Hubs + Key Vault) and `infra/terraform/aws/` (EKS/ECS + ECR + RDS + ElastiCache + MSK + Secrets Manager). |
| **GitHub Deploy Workflow** | `.github/workflows/cd.yml` stops at pushing images to `ghcr.io` | Add `deploy-azure.yml` and/or `deploy-aws.yml` using OIDC federation (no long-lived cloud keys) that reads `.github/<env>.json` and rolls out to `dev` → `qa` → `prod`. |
| **Default Secrets** | `application.yml` and `services/analyzer/app/main.py` fall back to `clearclaim-local-*` and `local-demo-password` | Fail fast in `prod` if required secrets are missing instead of falling back to local defaults. |
| **PostgreSQL `pgvector`** | Uses `pgvector/pgvector:pg16` locally | Enable the `vector` extension explicitly in Azure Database for PostgreSQL Flexible Server (`azure.extensions=VECTOR`) and AWS RDS PostgreSQL (`CREATE EXTENSION vector;`). |

---

## 3. Service-to-Service Architecture & Port Matrix

| Service | Container Port | Dapr App ID | Dapr HTTP Port | Calls / Dependencies | Health / Metrics |
| --- | --- | --- | --- | --- | --- |
| `web` (React/Nginx) | `80` | — | — | Browser → Keycloak (`CLEARCLAIM_KEYCLOAK_URL`), Nginx → `gateway:8081/api/` | `/` |
| `gateway` (Spring Boot) | `8081` | `clearclaim-gateway` | `3503` | Keycloak JWKS, Dapr sidecar → `clearclaim-api`, `clearclaim-profile` | `/actuator/health`, `/actuator/prometheus` |
| `token-validator` (Spring Boot) | `8082` | `clearclaim-token-validator` | `3502` | Keycloak JWKS | `/actuator/health` |
| `api` (Spring Boot) | `8083` | `clearclaim-api` | `3500` | PostgreSQL (`clearclaim`), Keycloak JWKS, Dapr → `clearclaim-token-validator`, Kafka pub/sub (`claim-events`), Redis state (`claim-state`), Splunk HEC | `/api/health`, `/actuator/prometheus` |
| `profile-service` (Spring Boot) | `8084` | `clearclaim-profile` | `3504` | PostgreSQL (`profile_service` schema), Keycloak JWKS, Redis state | `/actuator/health`, `/actuator/prometheus` |
| `analyzer` (FastAPI) | `8000` | `clearclaim-analyzer` | `3501` | Dapr Kafka subscription (`/events/claim-events`), Redis state, Splunk HEC | `/health`, `/metrics` |
| `keycloak` | `8080` | — | — | PostgreSQL (recommended in cloud) | `/health/ready` |
| `postgres` (`pgvector`) | `5432` | — | — | Persistent storage (`clearclaim` DB) | `pg_isready` |
| `redis` | `6379` / `6380` (TLS) | — | — | Used by Dapr `claim-state` component | `PING` |
| `kafka` | `9092` / `9093` / `9098` | — | — | Used by Dapr `claim-events` pub/sub component | Topic `claim-events` |
| `splunk` | `8000` (Web) / `8088` (HEC) | — | — | Receives JSON logs/events from `analyzer` and `api` | `/services/collector/health/1.0` |
| `prometheus` | `9090` | — | — | Scrapes Spring Actuator, FastAPI `/metrics`, Dapr `:9090` | `/targets`, `/alerts` |
| `grafana` | `3000` | — | — | Queries Prometheus | `/api/health` |
| `sonarqube` | `9000` | — | — | Separate PostgreSQL DB (`sonar`) | `/api/system/status` |

---

## 4. Microsoft Azure Setup

### 4.1 Recommended Azure Service Mapping

| ClearClaim Component | Azure Managed Service | Notes |
| --- | --- | --- |
| Compute + Dapr Sidecars | **Azure Container Apps (ACA)** *(DEV/QA)* or **AKS + Dapr Extension** *(PROD)* | ACA includes built-in managed Dapr sidecars; AKS gives full control over network policies and Prometheus scraping. |
| Container Registry | **Azure Container Registry (ACR)** | Import or push images from CI using OIDC (`azure/login@v2`). |
| PostgreSQL (`pgvector`) | **Azure Database for PostgreSQL – Flexible Server (v16)** | Allowlist extension `VECTOR` in server parameters; set `sslmode=require` (DEV/QA) or `verify-full` (PROD). |
| Redis (`claim-state`) | **Azure Cache for Redis** (TLS port `6380`) | Enable `enableTLS: "true"` in Dapr `state.redis`. |
| Kafka (`claim-events`) | **Azure Event Hubs (Kafka endpoint, port `9093`)** | Use Standard/Premium tier with `authType: password` (`$ConnectionString` SASL). |
| Secrets | **Azure Key Vault** | Use Managed Identity / Workload Identity to inject secrets without storing them in manifests. |
| Ingress & TLS | **ACA Ingress** / **Application Gateway (AGIC)** / **Azure Front Door** | Map `app.`, `api.`, `auth.` subdomains from `.github/<env>.json` with managed TLS certs. |
| Monitoring & Logs | **Azure Monitor Managed Prometheus + Managed Grafana + Log Analytics** | Export structured JSON logs (already enabled via Logstash console formatter in `api`). |
| Splunk | **Splunk Cloud** or self-hosted **Splunk Enterprise** VM/AKS | Forward HEC events over HTTPS `:8088/services/collector/event`. |
| SonarQube | **AKS / App Service container** backed by `sonar` DB in Postgres | Restrict to internal VNet in PROD. |

### 4.2 Azure Environment Provisioning Checklist (per `dev` / `qa` / `prod`)

1. **Create Resource Group & VNet** with private subnets for PostgreSQL, Redis, Event Hubs Private Endpoints, and AKS/ACA.
2. **Create ACR** and attach `AcrPull` role to the ACA/AKS managed identity.
3. **Provision PostgreSQL Flexible Server 16**:
   - Enable `azure.extensions = VECTOR`
   - Create databases: `clearclaim` and `sonar`
   - Store `DB_USERNAME`, `DB_PASSWORD`, `SONAR_DB_USERNAME`, `SONAR_DB_PASSWORD` in **Key Vault**
4. **Provision Azure Cache for Redis** (TLS port `6380`) and save access key as `REDIS_PASSWORD` in Key Vault.
5. **Provision Event Hubs Namespace** (Kafka enabled) with Event Hub named `claim-events`:
   - Save the SAS connection string as `KAFKA_SASL_PASSWORD` in Key Vault.
6. **Create Key Vault** and populate every key listed under `secretRefs` in `.github/<env>.json`.
7. **Configure Dapr Components (Azure overlay)** — update `pubsub.yaml` and `state.yaml` to reference Key Vault / Kubernetes secrets and enable TLS (`disableTls: "false"`, `enableTLS: "true"`).
8. **Configure GitHub Environment (`dev`, `qa`, `prod`)**:
   - Add federated credential for GitHub Actions OIDC (`AZURE_CLIENT_ID`, `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID`).
   - Add approval reviewer protection rule on the `prod` environment.
9. **Deploy Keycloak in production mode**:
   ```bash
   kc.sh start --import-realm --http-port=8080
   ```
   with `KC_DB=postgres`, `KC_DB_URL`, `KC_HOSTNAME=https://auth.<domain>`, `KC_PROXY_HEADERS=xforwarded`, and `CLEARCLAIM_PUBLIC_URL=https://app.<domain>`.
10. **Deploy microservices in order**: `token-validator` → `profile-service` → `analyzer` → `api` → `gateway` → `web`.

### 4.3 Azure Dapr Component Examples

**`pubsub.yaml` (Event Hubs Kafka):**
```yaml
apiVersion: dapr.io/v1alpha1
kind: Component
metadata:
  name: claim-events
spec:
  type: pubsub.kafka
  version: v1
  metadata:
    - name: brokers
      value: eh-clearclaim-prod.servicebus.windows.net:9093
    - name: authType
      value: password
    - name: saslUsername
      value: $ConnectionString
    - name: saslPassword
      secretKeyRef:
        name: clearclaim-secrets
        key: KAFKA_SASL_PASSWORD
    - name: disableTls
      value: "false"
scopes:
  - clearclaim-api
  - clearclaim-analyzer
```

**`state.yaml` (Azure Cache for Redis):**
```yaml
apiVersion: dapr.io/v1alpha1
kind: Component
metadata:
  name: claim-state
spec:
  type: state.redis
  version: v1
  metadata:
    - name: redisHost
      value: redis-clearclaim-prod.redis.cache.windows.net:6380
    - name: redisPassword
      secretKeyRef:
        name: clearclaim-secrets
        key: REDIS_PASSWORD
    - name: enableTLS
      value: "true"
scopes:
  - clearclaim-api
  - clearclaim-analyzer
  - clearclaim-profile
```

---

## 5. Amazon Web Services (AWS) Setup

### 5.1 Recommended AWS Service Mapping

| ClearClaim Component | AWS Managed Service | Notes |
| --- | --- | --- |
| Compute + Dapr Sidecars | **Amazon EKS + Dapr Helm Chart** *(recommended)* | Native sidecar injection (`dapr.io/enabled: "true"`), IRSA for IAM auth, and ServiceMonitor scraping. |
| Container Registry | **Amazon ECR** | Push images via GitHub OIDC (`aws-actions/configure-aws-credentials@v4`). |
| PostgreSQL (`pgvector`) | **Amazon RDS for PostgreSQL 16** | Multi-AZ in PROD; `pgvector` is pre-supported — run `CREATE EXTENSION IF NOT EXISTS vector;`. |
| Redis (`claim-state`) | **Amazon ElastiCache for Redis** (TLS enabled) | Enable encryption in transit and AUTH token. |
| Kafka (`claim-events`) | **Amazon MSK** (IAM auth on port `9098`) | Create topic `claim-events` (replication factor 3 in PROD). |
| Secrets | **AWS Secrets Manager** + External Secrets Operator (ESO) | Syncs `clearclaim/<env>/*` directly into Kubernetes Secrets. |
| Ingress & TLS | **AWS Load Balancer Controller (ALB)** + **ACM** + **Route 53** | Terminates HTTPS and routes `app.`, `api.`, `auth.` hostnames. |
| Monitoring & Logs | **Amazon Managed Prometheus (AMP) + Amazon Managed Grafana (AMG) + CloudWatch Logs** | Use ADOT Collector or Prometheus remote write to AMP. |
| Splunk | **Splunk Cloud** or **Splunk Enterprise on EC2/EKS** | Forward HEC events via HTTPS `:8088/services/collector/event`. |
| SonarQube | **EKS Deployment** backed by `sonar` DB in RDS | Expose on internal ALB only in PROD. |

### 5.2 AWS Environment Provisioning Checklist (per `dev` / `qa` / `prod`)

1. **Create VPC** with public subnets (ALB/NAT) and private subnets (EKS nodes, RDS, ElastiCache, MSK).
2. **Create ECR Repositories** for all 11 images defined in `.github/workflows/cd.yml`.
3. **Create EKS Cluster** and install:
   - **Dapr** (`helm install dapr dapr/dapr -n dapr-system --create-namespace`)
   - **AWS Load Balancer Controller**
   - **External Secrets Operator (ESO)** linked to AWS Secrets Manager via IRSA
4. **Provision RDS PostgreSQL 16**:
   - Create databases `clearclaim` and `sonar`
   - Run `CREATE EXTENSION IF NOT EXISTS vector;` on `clearclaim`
   - Enable `sslmode=require` (DEV/QA) or `verify-full` (PROD)
5. **Provision ElastiCache Redis** (in-transit TLS + AUTH token enabled).
6. **Provision Amazon MSK** cluster with IAM authentication (`9098`) and create topic `claim-events`.
7. **Populate AWS Secrets Manager** under prefix `clearclaim/<env>/` with every key listed in `secretRefs` in `.github/<env>.json`.
8. **Configure Route 53 + ACM** certificates matching `publicUrls` in `.github/<env>.json`.
9. **Configure GitHub Environment (`dev`, `qa`, `prod`)**:
   - Add IAM Role ARN (`AWS_DEPLOY_ROLE_ARN`) trusted via GitHub OIDC (`token.actions.githubusercontent.com`).
   - Add required reviewer protection rule on `prod`.
10. **Deploy services in order**: `keycloak` (production mode with `KC_DB=postgres`) → `token-validator` → `profile-service` → `analyzer` → `api` → `gateway` → `web`.

### 5.3 AWS Dapr Component Examples

**`pubsub.yaml` (Amazon MSK with TLS/IAM):**
```yaml
apiVersion: dapr.io/v1alpha1
kind: Component
metadata:
  name: claim-events
spec:
  type: pubsub.kafka
  version: v1
  metadata:
    - name: brokers
      value: b-1.clearclaimprod.xxxxxx.c2.kafka.us-east-1.amazonaws.com:9098
    - name: authType
      value: oidc
    - name: disableTls
      value: "false"
scopes:
  - clearclaim-api
  - clearclaim-analyzer
```
*(Alternatively, use MSK SCRAM with `authType: password` and `secretKeyRef` pointing to `KAFKA_SASL_PASSWORD` synced from AWS Secrets Manager.)*

**`state.yaml` (ElastiCache Redis):**
```yaml
apiVersion: dapr.io/v1alpha1
kind: Component
metadata:
  name: claim-state
spec:
  type: state.redis
  version: v1
  metadata:
    - name: redisHost
      value: clearclaim-prod.xxxxxx.ng.0001.use1.cache.amazonaws.com:6379
    - name: redisPassword
      secretKeyRef:
        name: clearclaim-secrets
        key: REDIS_PASSWORD
    - name: enableTLS
      value: "true"
scopes:
  - clearclaim-api
  - clearclaim-analyzer
  - clearclaim-profile
```

---

## 6. Secret Reference Matrix (All Clouds)

Store these keys in **Azure Key Vault**, **AWS Secrets Manager**, or **GitHub Environment Secrets** (never in `.github/*.json`):

| Secret Key | Consumed By | Notes |
| --- | --- | --- |
| `DB_USERNAME` / `DB_PASSWORD` | `api`, `profile-service`, `keycloak` | Managed PostgreSQL credentials (`clearclaim` DB) |
| `SONAR_DB_USERNAME` / `SONAR_DB_PASSWORD` | `sonarqube` | Separate `sonar` DB credentials |
| `KEYCLOAK_ADMIN_PASSWORD` | `keycloak` | Bootstrap admin password |
| `DAPR_API_TOKEN` | `gateway`, `api`, Dapr sidecars | Generate 32+ random bytes per environment |
| `APP_API_TOKEN` | `api`, `profile-service`, `token-validator`, `analyzer`, Dapr sidecars | Shared internal Dapr-to-app token |
| `REDIS_PASSWORD` | Dapr `claim-state` component | Azure Redis key or ElastiCache AUTH token |
| `KAFKA_SASL_PASSWORD` | Dapr `claim-events` component | Event Hubs connection string or MSK SCRAM password |
| `SPLUNK_HEC_TOKEN` | `analyzer`, `api` | Splunk HTTP Event Collector token |
| `SPLUNK_PASSWORD` | `splunk` | Admin password (if self-hosted) |
| `GRAFANA_ADMIN_PASSWORD` | `grafana` | Initial admin password (if self-hosted) |
| `SONAR_TOKEN` | GitHub Actions (`sonar-scanner`) | Project analysis token |

---

## 7. Reading `.github/<env>.json` in GitHub Actions

Example snippet to load environment URLs in a deployment workflow without duplicating values:

```yaml
- name: Load environment config
  id: cfg
  run: |
    FILE=".github/${{ github.event.inputs.environment || 'dev' }}.json"
    echo "web_url=$(jq -r '.publicUrls.web' "$FILE")" >> "$GITHUB_OUTPUT"
    echo "keycloak_url=$(jq -r '.publicUrls.keycloak' "$FILE")" >> "$GITHUB_OUTPUT"
    echo "azure_rg=$(jq -r '.azure.resourceGroup' "$FILE")" >> "$GITHUB_OUTPUT"
    echo "aws_cluster=$(jq -r '.aws.clusterName' "$FILE")" >> "$GITHUB_OUTPUT"
    echo "aws_region=$(jq -r '.aws.region' "$FILE")" >> "$GITHUB_OUTPUT"
```

---

## 8. Post-Deployment Verification Checklist

- [ ] `https://auth.<domain>/realms/clearclaim/.well-known/openid-configuration` returns valid OIDC metadata with `issuer` matching `.github/<env>.json`.
- [ ] `https://api.<domain>/api/health` returns `200 OK`.
- [ ] `https://app.<domain>` loads the ClearClaim dashboard and redirects to Keycloak for login.
- [ ] Submitting a claim publishes to Kafka topic `claim-events` and is consumed by `clearclaim-analyzer`.
- [ ] Redis `claim-state` reads/writes succeed over TLS.
- [ ] Metrics appear in Prometheus / AMP / Azure Monitor for `api`, `gateway`, `profile-service`, `analyzer`, and Dapr sidecars.
- [ ] Structured JSON events arrive in Splunk (`index=main service=clearclaim-api` and `source=clearclaim-analyzer`).
- [ ] Database TLS mode is `require` (DEV/QA) or `verify-full` (PROD).
- [ ] No local fallback secrets (`local-demo-password`, `clearclaim-local-*`) are active.
