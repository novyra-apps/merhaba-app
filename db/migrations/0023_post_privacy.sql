-- A post can be for everyone or for friends, and its comments can be closed.
--
-- Until now every post was public and every post took comments, with no way for its owner to change
-- either. `visibility` is checked in the feed and on the profile grid, so a friends-only post is never
-- handed to someone who is not an accepted friend of its owner.
ALTER TABLE posts
  ADD COLUMN IF NOT EXISTS visibility text NOT NULL DEFAULT 'public',
  ADD COLUMN IF NOT EXISTS comments_enabled boolean NOT NULL DEFAULT true;
