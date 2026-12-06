-- Coins wallet: server-authoritative balance, daily claim, gift spending.
ALTER TABLE users ADD COLUMN IF NOT EXISTS coins int NOT NULL DEFAULT 50;
ALTER TABLE users ADD COLUMN IF NOT EXISTS last_coin_claim timestamptz;

CREATE TABLE IF NOT EXISTS coin_ledger (
  id bigserial PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  delta int NOT NULL,
  reason text NOT NULL,
  meta jsonb,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS coin_ledger_user ON coin_ledger(user_id, created_at DESC);
