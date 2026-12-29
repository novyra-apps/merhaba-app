-- A busy photo must not push once per like. A notice carries an optional dedupe key: one notice of
-- the same type about the same subject inside the window is enough (see notify.ts).
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS dedupe_key text;
CREATE INDEX IF NOT EXISTS notifications_dedupe_idx ON notifications (user_id, notification_type, dedupe_key, created_at DESC);
