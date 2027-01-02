-- Whether a ring ever reached the phone, and if not, why. Without this the server cannot tell a push
-- that never arrived from one the phone received and dropped: the app reports both, before it draws.
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS first_seen_at timestamptz;
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS push_blocked_at timestamptz;
ALTER TABLE call_invites ADD COLUMN IF NOT EXISTS push_blocked_reason text;
ALTER TABLE call_invites DROP CONSTRAINT IF EXISTS call_invites_push_blocked_reason_chk;
ALTER TABLE call_invites ADD CONSTRAINT call_invites_push_blocked_reason_chk
  CHECK (push_blocked_reason IS NULL OR push_blocked_reason IN ('no_permission','channel_off','app_restricted'));
CREATE INDEX IF NOT EXISTS call_invites_push_trace_idx ON call_invites (callee_id, push_blocked_at) WHERE push_blocked_at IS NOT NULL;
