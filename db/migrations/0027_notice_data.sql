-- A notice carries what it is about, so tapping it can open the thing it names: the post, the
-- conversation, the person. The push already carried this; the in-app list did not.
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS data jsonb;
