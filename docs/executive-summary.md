# ClearClaim — Executive Summary

## Purpose

ClearClaim is a synthetic-data proof of concept for reducing avoidable medical claim denials. It brings clinical-note analysis, coding and claim checks, risk prioritization, certified-coder review, and an audit trail into one workflow.

## Business problem

Revenue-cycle teams often review clinical evidence, code suggestions, payer edits, and authorization status across disconnected processes. Missing or ambiguous documentation and unsupported code combinations can be found late, leading to rework, delayed reimbursement, and preventable denials. Manual review effort is also hard to prioritize consistently.

## Proposed solution

ClearClaim organizes claims into a risk-ranked work queue. A reviewer opens an encounter, inspects the note and evidence-linked recommendations, sees documentation gaps and validation flags, then records an approval, rejection, or correction with a required comment. The system records the reviewer decision and emits a domain event for downstream observability.

## Expected value

- Focus reviewer time on claims with higher configured denial risk.
- Surface missing evidence and claim edits before submission.
- Preserve a trace of recommendations and human decisions for audit review.
- Provide a modular foundation for licensed coding references and payer-specific rules.

These are target outcomes, not measured results. A production pilot should establish baseline and post-deployment measures such as first-pass acceptance, denial rate by reason, coder handling time, and recommendation acceptance/correction rate.

## Current proof-of-concept scope

The repository includes a React dashboard, Keycloak OIDC sign-in, a Spring Boot API gateway and claim workflow service, a Spring profile service and Java token validator, a Python analysis service, PostgreSQL/pgvector, Redis, Dapr, Kafka, Splunk HEC, Prometheus, Grafana, SonarQube, Podman Compose, and a Docker-compatible Terraform module. Startup Flyway migrations create the claim, audit/outbox, and profile schemas.

The analyzer, code catalogue, payer rules, and records are synthetic deterministic fixtures. The prototype does not establish real payer eligibility, authorization, medical necessity, or production coding accuracy. The current backend does not include document upload, asynchronous batch jobs, OCR, or RAG; pgvector is enabled but has no retrieval pipeline. Coding references must be licensed and versioned; CPT and payer policy use requires appropriate rights and configuration. AI output is advisory and certified coder sign-off remains mandatory.

## Recommended next business gates

1. Select a narrow clinical specialty and define measurable acceptance criteria.
2. Obtain licensed version-specific coding references and approved payer rule sources.
3. Validate evidence citation quality with certified coders on de-identified or otherwise approved data.
4. Define privacy, retention, access, audit, incident response, and integration controls for the target operating environment.
5. Pilot with human approval in the loop and compare outcomes against a documented baseline.

For the proposed upload and RAG architecture, including Java/Python responsibilities, job correlation, APIs, state model, and infrastructure changes, see [Document Intake, Batch Processing, and RAG Design](architecture/DOCUMENT-INGESTION-RAG.md).

## Architecture and prototype

- [High-level design](architecture/HLD.md)
- [Low-level design](architecture/LLD.md)
- [Sequence flows](architecture/SEQUENCES.md)
- [Document intake and RAG design](architecture/DOCUMENT-INGESTION-RAG.md)
- [Business problem statement](business/PROBLEM_STATEMENT.md)
- [Editable draw.io architecture](architecture/clearclaim-architecture.drawio)
- [Interactive UI prototype](prototypes/claim-ui-prototype.html)

