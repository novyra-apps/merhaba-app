-- One-time sign-in codes for the internal test client, so a link can be handed over without a
-- long-lived secret in it. A code is six digits, works once, and dies after an hour either way.
CREATE TABLE IF NOT EXISTS dev_login_codes (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code_hash text NOT NULL,
  expires_at timestamptz NOT NULL,
  used_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
-- Only the hash is stored: the digits exist in the message that carries them and nowhere else.
CREATE UNIQUE INDEX IF NOT EXISTS dev_login_codes_hash_idx ON dev_login_codes (code_hash);
