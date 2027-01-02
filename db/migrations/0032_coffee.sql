-- A coffee is a message request, not a friendship: someone offers, the other side accepts, and only
-- then can the two of them talk. Keeping it in its own table is what keeps "friend" and "can message"
-- two different things.
CREATE TABLE IF NOT EXISTS coffee_requests (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  from_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  to_id        uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  status       text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','accepted','declined')),
  created_at   timestamptz NOT NULL DEFAULT now(),
  responded_at timestamptz,
  CHECK (from_id <> to_id)
);
-- One open coffee per direction, and no piling up on the same person.
CREATE UNIQUE INDEX IF NOT EXISTS coffee_one_pending
  ON coffee_requests (from_id, to_id) WHERE status = 'pending';
CREATE INDEX IF NOT EXISTS coffee_inbox ON coffee_requests (to_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS coffee_outbox ON coffee_requests (from_id, status, created_at DESC);
