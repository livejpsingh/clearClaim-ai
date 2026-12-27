CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS claim (
  id varchar(32) PRIMARY KEY,
  patient_label varchar(120) NOT NULL,
  encounter_date date NOT NULL,
  payer varchar(120) NOT NULL,
  provider varchar(120) NOT NULL,
  status varchar(30) NOT NULL,
  risk varchar(12) NOT NULL,
  risk_score integer NOT NULL,
  summary text NOT NULL,
  note text NOT NULL,
  payload jsonb NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE IF NOT EXISTS review_audit (
  id bigserial PRIMARY KEY,
  claim_id varchar(32) NOT NULL REFERENCES claim(id),
  reviewer varchar(200) NOT NULL,
  action varchar(20) NOT NULL,
  original_codes jsonb NOT NULL,
  final_codes jsonb NOT NULL,
  comment text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS evidence_embedding (
  id bigserial PRIMARY KEY,
  claim_id varchar(32) NOT NULL REFERENCES claim(id),
  evidence text NOT NULL,
  embedding vector(3)
);

CREATE UNIQUE INDEX IF NOT EXISTS evidence_embedding_claim_evidence_uq
  ON evidence_embedding (claim_id, evidence);
