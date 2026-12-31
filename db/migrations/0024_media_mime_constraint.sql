-- The posts image check, rebuilt explicitly.
--
-- The constraint was created inline in 0007, so its name depended on how Postgres generated it and a
-- database that has been through several migrations can end up with an older or differently named
-- check that rejects a valid PNG. Dropping by name and re-adding the same rule is idempotent: a fresh
-- database and a migrated one end up identical, and both accept exactly JPEG and PNG.
ALTER TABLE posts DROP CONSTRAINT IF EXISTS posts_image_mime_check;
ALTER TABLE posts ADD CONSTRAINT posts_image_mime_check CHECK (image_mime IN ('image/jpeg', 'image/png'));

-- A declined request is its own state, so the person who was asked can say no without the app having to
-- pretend the request never existed.
ALTER TABLE friendships DROP CONSTRAINT IF EXISTS friendships_status_check;
ALTER TABLE friendships ADD CONSTRAINT friendships_status_check CHECK (status IN ('pending','accepted','declined'));
