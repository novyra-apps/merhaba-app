-- Evidence for a call report: one frame of what the reporter saw.
--
-- A report used to be a category and a sentence. The moderator could see who said what about whom,
-- but never the thing itself. The app now sends the last frame of the call it had on screen, and the
-- console shows it next to the report. One frame, capped, no video and no audio: enough to judge, not
-- a recording of someone's call.
ALTER TABLE reports
  ADD COLUMN IF NOT EXISTS evidence bytea,
  ADD COLUMN IF NOT EXISTS evidence_mime text,
  ADD COLUMN IF NOT EXISTS evidence_at timestamptz;
