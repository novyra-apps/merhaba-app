-- A friend call invite: who asked whom, one status, and when it stops ringing. No content, no reasons,
-- and nothing about what was said. The session itself still lives in the sessions table.
CREATE TABLE call_invites (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  caller_id   uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  callee_id   uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  status      text NOT NULL DEFAULT 'ringing',
  created_at  timestamptz NOT NULL DEFAULT now(),
  expires_at  timestamptz NOT NULL,
  CONSTRAINT call_invites_status_chk CHECK (status IN ('ringing','accepted','declined','expired','cancelled')),
  CONSTRAINT call_invites_two_people_chk CHECK (caller_id <> callee_id)
);
CREATE INDEX call_invites_caller_idx ON call_invites (caller_id, created_at DESC);
CREATE INDEX call_invites_callee_idx ON call_invites (callee_id, status);
-- One ring at a time in each direction: a caller cannot stack invites, and a callee cannot be rung twice.
CREATE UNIQUE INDEX call_invites_one_ringing_caller ON call_invites (caller_id) WHERE status = 'ringing';
CREATE UNIQUE INDEX call_invites_one_ringing_callee ON call_invites (callee_id) WHERE status = 'ringing';
