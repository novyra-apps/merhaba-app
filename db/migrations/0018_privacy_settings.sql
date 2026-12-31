-- Privacy settings the user controls: who may send a friend request, whether their last-seen
-- shows, and whether their country shows. All default to the open behaviour that existed before
-- these columns, so no account changes behaviour by being migrated.
ALTER TABLE users
  ADD COLUMN IF NOT EXISTS friend_request_policy text NOT NULL DEFAULT 'everyone'
    CHECK (friend_request_policy IN ('everyone', 'friends_of_friends', 'nobody')),
  ADD COLUMN IF NOT EXISTS last_seen_visible boolean NOT NULL DEFAULT true,
  ADD COLUMN IF NOT EXISTS country_visible boolean NOT NULL DEFAULT true;
