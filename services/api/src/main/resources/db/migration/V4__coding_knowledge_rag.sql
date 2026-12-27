-- Additive migration for local pgvector RAG coding reference lookup.
-- Existing claim, review_audit, evidence_embedding, and outbox tables are unchanged.

CREATE TABLE IF NOT EXISTS coding_knowledge (
  id bigserial PRIMARY KEY,
  code varchar(24) NOT NULL,
  system varchar(24) NOT NULL,
  label text NOT NULL,
  guidance text NOT NULL,
  embedding vector(64)
);

CREATE UNIQUE INDEX IF NOT EXISTS coding_knowledge_system_code_uq
  ON coding_knowledge (system, code);

CREATE INDEX IF NOT EXISTS coding_knowledge_embedding_hnsw_idx
  ON coding_knowledge USING hnsw (embedding vector_cosine_ops);

INSERT INTO coding_knowledge (code, system, label, guidance)
VALUES
  ('E11.9', 'ICD-10-CM', 'Type 2 diabetes mellitus without complications',
   'Use for documented type 2 diabetes mellitus without complications. Clarify complication status such as neuropathy, nephropathy, or retinopathy before finalizing.'),
  ('E11.65', 'ICD-10-CM', 'Type 2 diabetes mellitus with hyperglycemia',
   'Use when clinical note documents type 2 diabetes with elevated blood glucose or uncontrolled hyperglycemia.'),
  ('I10', 'ICD-10-CM', 'Essential (primary) hypertension',
   'Use for documented essential or primary hypertension, blood pressure management, or ongoing antihypertensive therapy.'),
  ('M25.561', 'ICD-10-CM', 'Pain in right knee',
   'Requires explicit right knee laterality in the clinical note before selection.'),
  ('M25.562', 'ICD-10-CM', 'Pain in left knee',
   'Requires explicit left knee laterality in the clinical note before selection.'),
  ('A4239', 'HCPCS', 'Supply allowance for non-adjunctive, non-implanted continuous glucose monitor',
   'Synthetic payer rule: verify active eligibility and prior authorization reference before submission.'),
  ('E0470', 'HCPCS', 'Respiratory assist device, bi-level pressure capability',
   'Synthetic payer rule: requires medical necessity diagnosis and prior authorization attachment.')
ON CONFLICT (system, code) DO NOTHING;
