CREATE OR REPLACE VIEW latest_matching AS
SELECT DISTINCT ON (a.opportunity_id) a.id, a.opportunity_id, a.score, a.coverage,
    (a.algorithm <> 'matching-v2' OR a.profile_revision <> p.revision OR a.criteria_revision <> cfg.criteria_revision
        OR a.portfolio_revision <> cfg.portfolio_revision
        OR a.snapshot_id <> (SELECT s.id FROM opportunity_snapshots s WHERE s.opportunity_id = a.opportunity_id
                             ORDER BY s.observed_at DESC, s.id DESC LIMIT 1)) AS stale
FROM intelligence_analyses a CROSS JOIN professional_profile p CROSS JOIN intelligence_settings cfg
ORDER BY a.opportunity_id, a.selected_at DESC, a.id DESC;

CREATE TABLE commercial_settings (
  id integer PRIMARY KEY CHECK (id = 1),
  revision bigint NOT NULL DEFAULT 0 CHECK (revision >= 0),
  data jsonb NOT NULL
);
INSERT INTO commercial_settings (id, data) VALUES (1, '{
    "telegram":false,"summaries":false,"minScore":75,"minCoverage":70,"minKnowledge":75,
    "sources":[],"categories":[],"mode":"IMMEDIATE","zone":"America/Sao_Paulo",
    "quietStart":"22:00","quietEnd":"08:00","digestTime":"09:00"
}');

CREATE TABLE commercial_applications (
  id uuid PRIMARY KEY,
  opportunity_id uuid NOT NULL UNIQUE REFERENCES opportunities(id),
  revision integer NOT NULL CHECK (revision > 0),
  state varchar(24) NOT NULL CHECK (state IN ('SAVED','ANALYZING','PROPOSAL_PREPARED','PROPOSAL_SENT',
    'CLIENT_RESPONDED','NEGOTIATING','HIRED','IN_PROGRESS','COMPLETED','LOST','DISCARDED')),
  proposal_id uuid,
  proposal_revision integer,
  reminder_at timestamptz,
  reminder_dispatched_for timestamptz,
  data jsonb NOT NULL,
  updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  FOREIGN KEY (proposal_id, proposal_revision) REFERENCES proposal_versions(proposal_id, revision) MATCH FULL
);
CREATE INDEX commercial_application_reminder ON commercial_applications (reminder_at) WHERE reminder_at IS NOT NULL;

CREATE TABLE commercial_application_events (
  application_id uuid NOT NULL REFERENCES commercial_applications(id),
  revision integer NOT NULL CHECK (revision > 0),
  state varchar(24) NOT NULL,
  transition boolean NOT NULL,
  data jsonb NOT NULL,
  recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  PRIMARY KEY(application_id, revision)
);

CREATE TABLE commercial_processing (
  snapshot_id uuid PRIMARY KEY REFERENCES opportunity_snapshots(id),
  opportunity_id uuid NOT NULL REFERENCES opportunities(id),
  state varchar(16) NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','RUNNING','REVIEW','DONE','FAILED','SUPERSEDED')),
  attempts integer NOT NULL DEFAULT 0,
  available_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  lease_until timestamptz,
  error_code varchar(48),
  created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX commercial_processing_pending ON commercial_processing (available_at) WHERE state IN ('PENDING','RUNNING');

CREATE TABLE commercial_notifications (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fingerprint varchar(180) NOT NULL UNIQUE,
  kind varchar(24) NOT NULL CHECK (kind IN ('RELEVANT','REVIEW','UPDATED','PROPOSAL','NEGOTIATION','REMINDER','SUMMARY')),
  opportunity_id uuid NOT NULL REFERENCES opportunities(id),
  application_id uuid REFERENCES commercial_applications(id),
  proposal_id uuid REFERENCES proposals(id),
  detail varchar(600),
  created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  read_at timestamptz,
  telegram_state varchar(16) NOT NULL DEFAULT 'PENDING'
    CHECK (telegram_state IN ('PENDING','CLAIMED','SENT','SKIPPED','RETRY','FAILED','UNCERTAIN')),
  attempts integer NOT NULL DEFAULT 0,
  next_attempt timestamptz NOT NULL DEFAULT clock_timestamp(),
  lease_until timestamptz,
  error_code varchar(48)
);
CREATE INDEX commercial_notifications_pending ON commercial_notifications(next_attempt) WHERE telegram_state IN ('PENDING','RETRY');
CREATE INDEX commercial_notifications_recent ON commercial_notifications(created_at DESC,id DESC);

CREATE FUNCTION enqueue_commercial_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO commercial_processing (snapshot_id, opportunity_id) VALUES (NEW.id, NEW.opportunity_id)
  ON CONFLICT DO NOTHING;
  RETURN NEW;
END
$$;
CREATE TRIGGER commercial_snapshot_insert AFTER INSERT ON opportunity_snapshots
  FOR EACH ROW EXECUTE FUNCTION enqueue_commercial_snapshot();

CREATE FUNCTION notify_commercial_proposal() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO commercial_notifications (fingerprint,kind,opportunity_id,proposal_id)
  SELECT 'proposal:' || p.id || ':' || NEW.revision,'PROPOSAL',p.opportunity_id,p.id
  FROM proposals p WHERE p.id = NEW.proposal_id;
  RETURN NEW;
END
$$;
CREATE TRIGGER commercial_proposal_prepared AFTER INSERT ON proposal_versions
  FOR EACH ROW WHEN (NEW.revision = 1 OR NEW.kind = 'GENERATED') EXECUTE FUNCTION notify_commercial_proposal();

CREATE FUNCTION mark_unsubscribed_commercial_event() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NOT (SELECT (data->>'telegram')::boolean FROM commercial_settings WHERE id=1) THEN
    NEW.telegram_state := 'SKIPPED';
  END IF;
  RETURN NEW;
END
$$;
CREATE TRIGGER commercial_event_subscription BEFORE INSERT ON commercial_notifications
  FOR EACH ROW EXECUTE FUNCTION mark_unsubscribed_commercial_event();
