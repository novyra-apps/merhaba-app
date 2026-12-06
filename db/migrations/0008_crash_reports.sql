-- On-device crash traces uploaded by the app (opt-in diagnostics, own server only).
-- Lets us see the exact stack trace of a crash on a real device instead of guessing.
CREATE TABLE crash_reports (
  id bigserial PRIMARY KEY,
  user_id uuid REFERENCES users(id) ON DELETE SET NULL,
  kind text NOT NULL DEFAULT 'crash' CHECK (kind IN ('crash','event')),
  app_version text NOT NULL,
  android_sdk int NOT NULL DEFAULT 0,
  trace text NOT NULL CHECK (char_length(trace) BETWEEN 10 AND 20000),
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX crash_reports_created_idx ON crash_reports (created_at DESC);
