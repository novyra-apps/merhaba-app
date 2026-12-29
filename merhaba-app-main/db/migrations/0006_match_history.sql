-- Match history: one row per connected match, recorded by each user for their own list.
CREATE TABLE match_history (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  peer_id uuid REFERENCES users(id) ON DELETE SET NULL,
  peer_name text,
  peer_country text,
  peer_gender text,
  peer_birth_year int,
  connected_at timestamptz NOT NULL DEFAULT now(),
  duration_seconds int
);
CREATE INDEX match_history_user_idx ON match_history (user_id, connected_at DESC);

-- Full date of birth collected during onboarding (birth_year stays the matching field).
ALTER TABLE users ADD COLUMN IF NOT EXISTS birth_date date;
