# Business Problem Statement

## Context

Healthcare providers need to submit claims whose codes and required supporting documentation align with the clinical encounter and configured payer rules. The source business brief describes a workflow that reads finalized clinical notes, recommends ICD-10-CM, CPT, and HCPCS codes with evidence, identifies ambiguous documentation, checks claim edits and medical necessity, prioritizes denial risk, and requires certified-coder approval.

## Problem

When those checks and evidence are spread across manual review steps, teams can miss incomplete fields, unsupported code-to-documentation relationships, duplicate claims, eligibility or authorization issues, and payer-specific requirements. The result can be avoidable denial risk, repeated work, slower claim preparation, and limited visibility into why a code was recommended or changed.

## Users and stakeholders

- Certified medical coders: assess evidence, correct suggestions, and approve final coding decisions.
- Revenue-cycle and coding leads: manage queues, policy configuration, quality, and operational outcomes.
- Providers: respond to clarification requests when documentation is ambiguous or incomplete.
- Compliance, security, and audit stakeholders: review access, decisions, and traceability.
- Engineering and operations: operate integrations, reliability, and observability.

## Desired outcomes

1. Extract relevant clinical facts from finalized encounter documentation.
2. Propose codes with traceable supporting evidence.
3. Flag uncertainty and documentation gaps instead of silently inferring missing facts.
4. Apply configurable claim edits, eligibility, authorization, duplicate, consistency, and medical-necessity checks.
5. Classify risk and help teams prioritize work.
6. Require an authenticated certified coder to approve or change recommendations, with comments and an audit trail.

## Scope represented in this repository

The current proof of concept demonstrates a synthetic claim queue, note analysis and validation endpoints, reviewer actions, user profile editing, audit history, SSO, service-to-service authorization, event publication, and operational dashboards. It is an integration and workflow demonstration.

The current implementation uses deterministic analysis and mock payer/coding data. It does not demonstrate the brief’s Azure OpenAI extraction, document upload/storage, live eligibility, authoritative medical-necessity policy, production-quality code assignment, or provider clarification delivery. These remain product and integration work items.

## Success measures to establish for a pilot

Set baselines before launch and measure by specialty, payer, and claim type:

- Preventable denial rate and first-pass acceptance rate.
- Median coder handling time and queue age by risk level.
- Recommendation acceptance, correction, and unsupported-evidence rates.
- Percentage of flags with actionable evidence and resolution.
- Audit completeness and security/availability objectives.

## Constraints and guardrails

- Use approved, properly licensed, version-specific coding references and payer policies.
- Keep all suggestions advisory; human coder judgment is the final decision.
- Make evidence and uncertainty visible; never infer a complication solely to fill a code.
- Use synthetic records for the current demo. Production data requires an approved privacy, security, and retention design.
- Treat model and rule quality as subject to clinical validation and ongoing monitoring.

