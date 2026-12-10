ALTER TABLE opportunities
    ADD COLUMN favorite boolean NOT NULL DEFAULT false,
    ADD COLUMN archived boolean NOT NULL DEFAULT false;

CREATE TABLE professional_profile (
    id integer PRIMARY KEY CHECK (id = 1),
    revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
    data jsonb NOT NULL CHECK (jsonb_typeof(data) = 'object')
);

INSERT INTO professional_profile (id, data) VALUES (1, jsonb_build_object(
    'name', 'Valter da Silva',
    'summary', 'Engenharia de Software e desenvolvimento de sistemas.',
    'github', 'https://github.com/ValterVS',
    'website', 'https://www.valtersilva.dev.br/',
    'languages', '[]'::jsonb,
    'preferredTechnologies', '[]'::jsonb,
    'avoidedTechnologies', '[]'::jsonb,
    'categories', '[]'::jsonb,
    'skills', (SELECT jsonb_agg(jsonb_build_object('name', name) ORDER BY position)
        FROM unnest(ARRAY['Java','Spring Boot','Python','JavaScript','TypeScript','React','Next.js',
            'PostgreSQL','Docker','Git','GitHub','APIs REST','Integrações de sistemas','Automações',
            'Inteligência artificial','Shopify','Desenvolvimento web']) WITH ORDINALITY AS s(name, position))
)) ON CONFLICT (id) DO NOTHING;

CREATE TABLE portfolio_projects (
    id uuid PRIMARY KEY,
    revision bigint NOT NULL CHECK (revision >= 0),
    data jsonb NOT NULL CHECK (jsonb_typeof(data) = 'object'),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL CHECK (updated_at >= created_at)
);
CREATE INDEX portfolio_recent_idx ON portfolio_projects (updated_at DESC, id);
