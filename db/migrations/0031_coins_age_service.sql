-- Coins are earned two ways (daily claim, bringing a friend in) and spent on gifts and on a search
-- that narrows who you meet. Every one of those is a ledger row with a reason the server can point at.
ALTER TABLE users ADD COLUMN IF NOT EXISTS age_declared_at timestamptz;
ALTER TABLE users ADD COLUMN IF NOT EXISTS age_declared_ip text;
ALTER TABLE users ADD COLUMN IF NOT EXISTS age_verified_via text;
ALTER TABLE users ADD COLUMN IF NOT EXISTS age_verified_at timestamptz;

-- One invite bonus per person per invite, whatever happens twice. The ledger itself is the guard.
CREATE UNIQUE INDEX IF NOT EXISTS coin_ledger_invite_once
  ON coin_ledger (user_id, ((meta->>'inviteCode'))) WHERE reason = 'invite_bonus';

-- A paid search: charged when it starts, refunded when it finds nobody, spent when it pairs.
CREATE TABLE IF NOT EXISTS match_charges (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  filter      text NOT NULL,
  price       int NOT NULL CHECK (price > 0),
  status      text NOT NULL DEFAULT 'charged' CHECK (status IN ('charged','refunded','spent')),
  session_id  uuid REFERENCES sessions(id) ON DELETE SET NULL,
  created_at  timestamptz NOT NULL DEFAULT now(),
  settled_at  timestamptz
);
CREATE INDEX IF NOT EXISTS match_charges_user ON match_charges (user_id, created_at DESC);
-- One open charge per person: a second search cannot stack on the first.
CREATE UNIQUE INDEX IF NOT EXISTS match_charges_open_one ON match_charges (user_id) WHERE status = 'charged';

-- The store's verdict on an account's age, kept next to the declaration it backs.
CREATE TABLE IF NOT EXISTS age_signals (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  status      text NOT NULL CHECK (status IN ('verified','supervised','declared','unknown')),
  raw         jsonb,
  ip_address  text,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS age_signals_user ON age_signals (user_id, created_at DESC);
