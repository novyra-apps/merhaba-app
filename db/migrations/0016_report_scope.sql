-- A report can be about a person, not only about a call session.
--
-- Until now every report pointed at the session it happened in, so a user could only be reported
-- from a live call. The profile page (and a post's owner) needs the same power with no session to
-- point at. `scope` says where the report came from, and the partial unique index keeps one open
-- report per reporter and target per scope: Postgres treats NULL session ids as distinct, so the
-- older (reporter, target, session) index cannot dedupe the session-less rows.
ALTER TABLE reports ADD COLUMN IF NOT EXISTS scope text NOT NULL DEFAULT 'session'
  CHECK (scope IN ('session', 'user'));

CREATE UNIQUE INDEX IF NOT EXISTS reports_user_scope_uq
  ON reports (reporter_id, reported_user_id)
  WHERE scope = 'user' AND status IN ('pending', 'in_review', 'escalated');
