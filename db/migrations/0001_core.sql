-- MERHABA core schema. Applied in order by apps/server/src/migrate.ts.

CREATE TABLE users (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email               text,
  auth_provider       text NOT NULL CHECK (auth_provider IN ('google','email')),
  provider_subject    text,
  password_hash       text,
  display_name        text NOT NULL CHECK (char_length(display_name) BETWEEN 1 AND 40),
  profile_image       text,
  birth_year          smallint CHECK (birth_year BETWEEN 1900 AND 2100),
  age_declared_18     boolean NOT NULL DEFAULT false,
  country             char(2),
  language            text,
  gender              text CHECK (gender IN ('male','female','other')),
  gender_visible      boolean NOT NULL DEFAULT false,
  bio                 text CHECK (char_length(bio) <= 280),
  account_status      text NOT NULL DEFAULT 'active' CHECK (account_status IN ('active','suspended','banned','deleted')),
  verification_status text NOT NULL DEFAULT 'unverified' CHECK (verification_status IN ('unverified','email_verified','age_verified')),
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now(),
  last_seen_at        timestamptz
);
CREATE UNIQUE INDEX users_email_uq ON users (lower(email)) WHERE email IS NOT NULL AND account_status <> 'deleted';
CREATE UNIQUE INDEX users_provider_uq ON users (auth_provider, provider_subject) WHERE provider_subject IS NOT NULL;
CREATE INDEX users_status_idx ON users (account_status);
CREATE INDEX users_country_idx ON users (country);

CREATE TABLE user_preferences (
  user_id            uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  preferred_country  char(2),
  preferred_language text,
  preferred_gender   text CHECK (preferred_gender IN ('any','male','female')) DEFAULT 'any',
  interests          text[] NOT NULL DEFAULT '{}',
  matching_settings  jsonb NOT NULL DEFAULT '{}'::jsonb
);

CREATE TABLE refresh_tokens (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash  text NOT NULL UNIQUE,
  family_id   uuid NOT NULL,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);

CREATE TABLE sessions (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  participant_one_id uuid NOT NULL REFERENCES users(id),
  participant_two_id uuid NOT NULL REFERENCES users(id),
  status             text NOT NULL DEFAULT 'connecting' CHECK (status IN ('connecting','active','ended','failed')),
  started_at         timestamptz NOT NULL DEFAULT now(),
  ended_at           timestamptz,
  termination_reason text,
  connection_metadata jsonb NOT NULL DEFAULT '{}'::jsonb,
  CHECK (participant_one_id <> participant_two_id)
);
-- A user can be in at most one open session at a time. open_session_users has one
-- row per user in an open session (primary key on user_id), kept in sync by a trigger,
-- so a user cannot be in two open sessions in either participant slot.
CREATE TABLE open_session_users (
  user_id    uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  session_id uuid NOT NULL REFERENCES sessions(id) ON DELETE CASCADE
);
CREATE FUNCTION sessions_sync_open() RETURNS trigger AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND OLD.status IN ('connecting','active') AND NEW.status NOT IN ('connecting','active') THEN
    DELETE FROM open_session_users WHERE session_id = NEW.id;
  END IF;
  IF (TG_OP = 'INSERT' OR OLD.status NOT IN ('connecting','active')) AND NEW.status IN ('connecting','active') THEN
    INSERT INTO open_session_users (user_id, session_id) VALUES (NEW.participant_one_id, NEW.id), (NEW.participant_two_id, NEW.id);
  END IF;
  RETURN NEW;
END $$ LANGUAGE plpgsql;
CREATE TRIGGER sessions_sync_open_trg AFTER INSERT OR UPDATE OF status ON sessions
  FOR EACH ROW EXECUTE FUNCTION sessions_sync_open();
CREATE INDEX sessions_p1_hist_idx ON sessions (participant_one_id, started_at DESC);
CREATE INDEX sessions_p2_hist_idx ON sessions (participant_two_id, started_at DESC);

CREATE TABLE matching_queue (
  user_id       uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  preferences   jsonb NOT NULL DEFAULT '{}'::jsonb,
  queued_at     timestamptz NOT NULL DEFAULT now(),
  queue_status  text NOT NULL DEFAULT 'waiting' CHECK (queue_status IN ('waiting','reserved','expired','cancelled')),
  expiration_at timestamptz NOT NULL
);
CREATE INDEX matching_queue_wait_idx ON matching_queue (queue_status, queued_at);

CREATE TABLE blocks (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  blocker_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  blocked_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at      timestamptz NOT NULL DEFAULT now(),
  UNIQUE (blocker_id, blocked_user_id),
  CHECK (blocker_id <> blocked_user_id)
);
CREATE INDEX blocks_blocked_idx ON blocks (blocked_user_id);

CREATE TABLE admin_roles (
  id          smallserial PRIMARY KEY,
  name        text NOT NULL UNIQUE,
  permissions text[] NOT NULL DEFAULT '{}'
);
CREATE TABLE admin_users (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email                text NOT NULL UNIQUE,
  password_hash        text NOT NULL,
  role_id              smallint NOT NULL REFERENCES admin_roles(id),
  mfa_secret_encrypted text,
  status               text NOT NULL DEFAULT 'active' CHECK (status IN ('active','disabled')),
  failed_logins        int NOT NULL DEFAULT 0,
  locked_until         timestamptz,
  last_login_at        timestamptz,
  created_at           timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE reports (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  reference             text NOT NULL UNIQUE,
  reporter_id           uuid NOT NULL REFERENCES users(id),
  reported_user_id      uuid NOT NULL REFERENCES users(id),
  session_id            uuid REFERENCES sessions(id),
  category              text NOT NULL CHECK (category IN ('inappropriate','sexual','nudity','harassment','bullying','threats','hate','spam','fake_identity','underage','scam','other')),
  description           text CHECK (char_length(description) <= 2000),
  status                text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','in_review','resolved','rejected','escalated')),
  priority              smallint NOT NULL DEFAULT 1 CHECK (priority BETWEEN 0 AND 3),
  assigned_moderator_id uuid REFERENCES admin_users(id),
  technical_metadata    jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at            timestamptz NOT NULL DEFAULT now(),
  resolved_at           timestamptz,
  CHECK (reporter_id <> reported_user_id)
);
-- one open report per reporter/target/session blocks duplicate abuse
CREATE UNIQUE INDEX reports_dedupe_uq ON reports (reporter_id, reported_user_id, session_id) WHERE status IN ('pending','in_review','escalated');
CREATE INDEX reports_queue_idx ON reports (status, priority DESC, created_at);
CREATE INDEX reports_target_idx ON reports (reported_user_id);

CREATE TABLE user_sanctions (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id),
  sanction_type text NOT NULL CHECK (sanction_type IN ('warning','matching_restriction','suspension','ban')),
  reason      text NOT NULL,
  issued_by_admin_id uuid REFERENCES admin_users(id),
  issued_by_system   text,
  report_ids  uuid[] NOT NULL DEFAULT '{}',
  issued_at   timestamptz NOT NULL DEFAULT now(),
  expires_at  timestamptz,
  status      text NOT NULL DEFAULT 'active' CHECK (status IN ('active','expired','reversed')),
  CHECK (issued_by_admin_id IS NOT NULL OR issued_by_system IS NOT NULL)
);
CREATE INDEX sanctions_user_idx ON user_sanctions (user_id, status);

CREATE TABLE appeals (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       uuid NOT NULL REFERENCES users(id),
  sanction_id   uuid NOT NULL REFERENCES user_sanctions(id),
  appeal_reason text NOT NULL CHECK (char_length(appeal_reason) <= 2000),
  status        text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','accepted','rejected')),
  reviewer_id   uuid REFERENCES admin_users(id),
  decision_note text,
  created_at    timestamptz NOT NULL DEFAULT now(),
  reviewed_at   timestamptz
);
CREATE UNIQUE INDEX appeals_one_pending_uq ON appeals (sanction_id) WHERE status = 'pending';

CREATE TABLE notifications (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id           uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  notification_type text NOT NULL,
  title             text NOT NULL,
  message           text NOT NULL,
  read_at           timestamptz,
  created_at        timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user_idx ON notifications (user_id, created_at DESC);

CREATE TABLE audit_logs (
  id          bigserial PRIMARY KEY,
  admin_id    uuid REFERENCES admin_users(id),
  action      text NOT NULL,
  target_type text,
  target_id   text,
  metadata    jsonb NOT NULL DEFAULT '{}'::jsonb,
  ip_address  inet,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX audit_logs_target_idx ON audit_logs (target_type, target_id);

-- Payments are postponed (decision 6, 5 Dec 2026). These tables exist only so the
-- schema is ready; no code path writes to them in the first release.
CREATE TABLE subscriptions (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id),
  plan_id    text NOT NULL,
  provider   text NOT NULL,
  status     text NOT NULL,
  started_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz
);
CREATE TABLE transactions (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id            uuid NOT NULL REFERENCES users(id),
  transaction_type   text NOT NULL,
  amount             numeric(12,2) NOT NULL,
  currency           char(3) NOT NULL,
  provider_reference text,
  idempotency_key    text NOT NULL UNIQUE,
  status             text NOT NULL,
  created_at         timestamptz NOT NULL DEFAULT now()
);

INSERT INTO admin_roles (name, permissions) VALUES
  ('super_admin', ARRAY['*']),
  ('admin', ARRAY['users.read','users.sanction','reports.*','appeals.*','analytics.read','settings.write']),
  ('moderator', ARRAY['users.read','reports.*','appeals.read','users.sanction']),
  ('support', ARRAY['users.read.limited','appeals.read']),
  ('analytics_viewer', ARRAY['analytics.read']);
