-- Invite codes: a friend opens a link, installs, and lands in the inviter's friend list.
CREATE TABLE IF NOT EXISTS invites (
  code text PRIMARY KEY,
  inviter_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  used_by uuid REFERENCES users(id) ON DELETE SET NULL,
  used_at timestamptz
);
CREATE INDEX IF NOT EXISTS invites_inviter ON invites(inviter_id, created_at DESC);
