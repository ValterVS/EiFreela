CREATE TABLE sources (
    id uuid PRIMARY KEY,
    code varchar(24) UNIQUE NOT NULL,
    name varchar(80) NOT NULL,
    base_url varchar(255),
    type varchar(24) NOT NULL CHECK (type IN ('PLATFORM', 'MANUAL')),
    feasibility varchar(32) NOT NULL CHECK (feasibility IN ('APPROVED', 'APPROVED_WITH_RESERVATIONS', 'BLOCKED', 'UNVERIFIED')),
    operational_status varchar(32) NOT NULL CHECK (operational_status IN ('MANUAL_ONLY', 'AUTOMATED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO sources (id, code, name, base_url, type, feasibility, operational_status) VALUES
    ('00000000-0000-4000-8000-000000000001', '99freelas', '99Freelas', 'https://www.99freelas.com.br', 'PLATFORM', 'UNVERIFIED', 'MANUAL_ONLY'),
    ('00000000-0000-4000-8000-000000000002', 'workana', 'Workana', 'https://www.workana.com', 'PLATFORM', 'UNVERIFIED', 'MANUAL_ONLY'),
    ('00000000-0000-4000-8000-000000000003', 'manual', 'Outra origem', NULL, 'MANUAL', 'APPROVED_WITH_RESERVATIONS', 'MANUAL_ONLY');

CREATE TABLE opportunities (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES sources(id),
    external_id varchar(120),
    original_url varchar(1500) NOT NULL,
    normalized_url varchar(1500) NOT NULL,
    title varchar(200) NOT NULL CHECK (btrim(title) <> ''),
    description text NOT NULL CHECK (char_length(description) BETWEEN 1 AND 12000 AND btrim(description) <> ''),
    category varchar(120),
    published_at timestamptz,
    status varchar(20) CHECK (status IN ('OPEN', 'CLOSED', 'UNKNOWN')),
    budget_min numeric(14, 2) CHECK (budget_min >= 0),
    budget_max numeric(14, 2) CHECK (budget_max >= 0),
    currency varchar(3),
    deadline varchar(120),
    proposal_count integer CHECK (proposal_count >= 0),
    experience_level varchar(80),
    first_observed_at timestamptz NOT NULL,
    last_observed_at timestamptz NOT NULL CHECK (last_observed_at >= first_observed_at),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    UNIQUE (source_id, external_id),
    UNIQUE (source_id, normalized_url),
    CHECK (budget_min IS NULL OR budget_max IS NULL OR budget_min <= budget_max)
);

CREATE INDEX opportunities_recent_idx ON opportunities (last_observed_at DESC, id);

CREATE TABLE opportunity_snapshots (
    id uuid PRIMARY KEY,
    opportunity_id uuid NOT NULL REFERENCES opportunities(id),
    observed_at timestamptz NOT NULL,
    state jsonb NOT NULL
);

CREATE INDEX opportunity_snapshots_history_idx ON opportunity_snapshots (opportunity_id, observed_at DESC, id);

CREATE TABLE import_records (
    id uuid PRIMARY KEY,
    source_id uuid NOT NULL REFERENCES sources(id),
    method varchar(24) NOT NULL CHECK (method IN ('MANUAL', 'AUTOMATED')),
    imported_at timestamptz NOT NULL,
    outcome varchar(20) NOT NULL CHECK (outcome IN ('CREATED', 'UPDATED', 'DUPLICATE', 'FAILED')),
    received_count integer NOT NULL CHECK (received_count = 1),
    new_count integer NOT NULL CHECK (new_count BETWEEN 0 AND 1),
    updated_count integer NOT NULL CHECK (updated_count BETWEEN 0 AND 1),
    duplicate_count integer NOT NULL CHECK (duplicate_count BETWEEN 0 AND 1),
    error_code varchar(48),
    CHECK (new_count + updated_count + duplicate_count + (error_code IS NOT NULL)::int = received_count)
);
