CREATE TABLE intelligence_settings (
    id integer PRIMARY KEY CHECK (id = 1),
    revision bigint NOT NULL DEFAULT 0,
    criteria_revision bigint NOT NULL DEFAULT 0,
    portfolio_revision bigint NOT NULL DEFAULT 0,
    data jsonb NOT NULL
);

INSERT INTO intelligence_settings (id, data) VALUES (1, '{
  "weights":{"technology":30,"mandatory":25,"portfolio":20,"complexity":10,"availability":10,"preferences":5},
  "style":{"language":"PT_BR","tone":"Natural, simples, profissional e objetivo","length":"SHORT",
    "greeting":"Olá, tudo bem?","portfolio":true,"links":false,"values":true,"deadlines":true,
    "avoid":"sou formando","notes":"Apresentação breve. Evitar formalidade excessiva e frases genéricas."},
  "autoDraft":false,"minScore":75,"minCoverage":70
}');

CREATE FUNCTION bump_portfolio_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE intelligence_settings SET portfolio_revision = portfolio_revision + 1 WHERE id = 1;
    RETURN NULL;
END
$$;

CREATE TRIGGER track_portfolio_revision AFTER INSERT OR UPDATE OR DELETE ON portfolio_projects
    FOR EACH STATEMENT EXECUTE FUNCTION bump_portfolio_revision();

CREATE TABLE intelligence_analyses (
    id uuid PRIMARY KEY,
    opportunity_id uuid NOT NULL REFERENCES opportunities(id),
    snapshot_id uuid NOT NULL REFERENCES opportunity_snapshots(id),
    profile_revision bigint NOT NULL,
    portfolio_revision bigint NOT NULL,
    criteria_revision bigint NOT NULL,
    fingerprint varchar(64) NOT NULL UNIQUE,
    mode varchar(8) NOT NULL CHECK (mode IN ('LOCAL','AI')),
    algorithm varchar(32) NOT NULL,
    score integer CHECK (score BETWEEN 0 AND 100),
    coverage integer NOT NULL CHECK (coverage BETWEEN 0 AND 100),
    result jsonb NOT NULL,
    adjustment jsonb,
    selected_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX intelligence_analyses_recent_idx ON intelligence_analyses (opportunity_id, selected_at DESC, id DESC);

CREATE VIEW latest_matching AS
SELECT DISTINCT ON (a.opportunity_id) a.id, a.opportunity_id, a.score, a.coverage,
    (a.profile_revision <> p.revision OR a.criteria_revision <> cfg.criteria_revision
        OR a.portfolio_revision <> cfg.portfolio_revision
        OR a.snapshot_id <> (SELECT s.id FROM opportunity_snapshots s WHERE s.opportunity_id = a.opportunity_id
                             ORDER BY s.observed_at DESC, s.id DESC LIMIT 1)) AS stale
FROM intelligence_analyses a
CROSS JOIN professional_profile p
CROSS JOIN intelligence_settings cfg
ORDER BY a.opportunity_id, a.selected_at DESC, a.id DESC;

CREATE TABLE ai_operations (
    id uuid PRIMARY KEY,
    fingerprint varchar(64) NOT NULL,
    operation varchar(32) NOT NULL,
    model varchar(160) NOT NULL,
    status varchar(12) NOT NULL CHECK (status IN ('RUNNING','SUCCEEDED','FAILED')),
    started_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    finished_at timestamptz,
    reserved_tokens integer NOT NULL CHECK (reserved_tokens > 0),
    input_tokens integer CHECK (input_tokens >= 0),
    output_tokens integer CHECK (output_tokens >= 0),
    estimated_cost numeric(20,8) CHECK (estimated_cost >= 0),
    error_code varchar(48),
    result jsonb
);
CREATE UNIQUE INDEX ai_active_fingerprint ON ai_operations (fingerprint) WHERE status IN ('RUNNING','SUCCEEDED');
CREATE INDEX ai_usage_period ON ai_operations (started_at);

CREATE TABLE proposal_examples (
    id uuid PRIMARY KEY,
    revision integer NOT NULL DEFAULT 0,
    data jsonb NOT NULL
);

CREATE TABLE proposals (
    id uuid PRIMARY KEY,
    opportunity_id uuid NOT NULL REFERENCES opportunities(id),
    generation_id uuid UNIQUE REFERENCES ai_operations(id),
    revision integer NOT NULL CHECK (revision > 0),
    status varchar(12) NOT NULL CHECK (status IN ('DRAFT','APPROVED','ARCHIVED')),
    updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX proposals_recent_idx ON proposals (updated_at DESC, id DESC);

CREATE TABLE proposal_versions (
    proposal_id uuid NOT NULL REFERENCES proposals(id),
    revision integer NOT NULL CHECK (revision > 0),
    status varchar(12) NOT NULL CHECK (status IN ('DRAFT','APPROVED','ARCHIVED')),
    kind varchar(16) NOT NULL CHECK (kind IN ('MANUAL','GENERATED','APPROVAL','ARCHIVE')),
    data jsonb NOT NULL,
    analysis_id uuid REFERENCES intelligence_analyses(id),
    operation_id uuid REFERENCES ai_operations(id),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (proposal_id, revision)
);
