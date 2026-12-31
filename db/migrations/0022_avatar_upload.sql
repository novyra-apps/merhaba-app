-- An avatar the app can upload, stored on our own server.
--
-- Until now `profile_image` could only hold a Google profile-photo URL, so an account whose Google
-- picture was missing or expired had no picture anywhere in the app and no way to add one. The bytes
-- now live here, capped and stripped of metadata like every other upload; `profile_image` keeps the
-- Google URL for accounts that still use one, and a non-zero version means the stored photo wins.
ALTER TABLE users
  ADD COLUMN IF NOT EXISTS profile_image_data bytea,
  ADD COLUMN IF NOT EXISTS profile_image_mime text,
  ADD COLUMN IF NOT EXISTS profile_image_version int NOT NULL DEFAULT 0;
