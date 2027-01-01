-- Comments get the two things a conversation needs: an answer to another comment, and a like.
-- Deleting a comment takes its answers with it, so a reply never points at nothing.
-- post_comments.id is a uuid, so the parent and the like rows are uuid too.
ALTER TABLE post_comments ADD COLUMN IF NOT EXISTS parent_id uuid REFERENCES post_comments(id) ON DELETE CASCADE;
CREATE INDEX IF NOT EXISTS post_comments_parent_idx ON post_comments (parent_id);
CREATE TABLE IF NOT EXISTS post_comment_likes (
  comment_id uuid NOT NULL REFERENCES post_comments(id) ON DELETE CASCADE,
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (comment_id, user_id)
);
