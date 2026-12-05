-- Phase 08: internal notes, system settings, export permission.
CREATE TABLE moderator_notes (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  target_type text NOT NULL CHECK (target_type IN ('user','report','appeal')),
  target_id   uuid NOT NULL,
  admin_id    uuid NOT NULL REFERENCES admin_users(id),
  note        text NOT NULL CHECK (length(note) BETWEEN 1 AND 2000),
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX moderator_notes_target_idx ON moderator_notes (target_type, target_id, created_at DESC);

CREATE TABLE system_settings (
  key        text PRIMARY KEY,
  value      jsonb NOT NULL,
  updated_by uuid REFERENCES admin_users(id),
  updated_at timestamptz NOT NULL DEFAULT now()
);

UPDATE admin_roles SET permissions = array_append(permissions, 'analytics.export') WHERE name = 'admin' AND NOT ('analytics.export' = ANY(permissions));
