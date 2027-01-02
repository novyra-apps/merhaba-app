-- A friend call is not a match: it no longer borrows the sessions table, and the invite row carries
-- its own lifecycle all the way to the end. started_at is when media came up, ended_at when the
-- last side left, and the room the two phones talk in is derived from the row's id.
ALTER TABLE call_invites DROP CONSTRAINT call_invites_status_chk;
ALTER TABLE call_invites ADD CONSTRAINT call_invites_status_chk
  CHECK (status IN ('ringing','accepted','active','declined','expired','cancelled','ended'));
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS started_at timestamptz;
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS ended_at timestamptz;
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS end_reason text;
-- The busy check asks this question on every ring: is either person in a call right now?
CREATE INDEX IF NOT EXISTS call_invites_open_idx ON call_invites (status)
  WHERE status IN ('ringing','accepted','active');
