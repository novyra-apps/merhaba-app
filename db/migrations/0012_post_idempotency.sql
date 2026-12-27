-- Publishing the same photo twice (a double tap, or a retry after a timeout) must not create two posts.
ALTER TABLE posts ADD COLUMN IF NOT EXISTS idem_key text;
CREATE UNIQUE INDEX IF NOT EXISTS posts_user_idem_key ON posts (user_id, idem_key) WHERE idem_key IS NOT NULL;
