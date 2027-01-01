-- A held post says why it is held and when it stops waiting.
-- 'new_account' is the review queue: it publishes itself after six hours if nobody looked, so a new
-- account is never stuck behind a moderator who is asleep. 'manual' is a moderator's decision and is
-- only undone by that moderator.
ALTER TABLE posts ADD COLUMN IF NOT EXISTS hold_reason text;
ALTER TABLE posts ADD COLUMN IF NOT EXISTS held_until timestamptz;
CREATE INDEX IF NOT EXISTS posts_held_idx ON posts (held_until) WHERE hold_reason IS NOT NULL;
