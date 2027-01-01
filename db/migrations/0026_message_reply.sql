-- A message can answer one earlier message in the same conversation. The link is kept even after
-- the original is taken back, so the quoted line can say "this message was deleted" instead of
-- leaving a hole in the conversation.
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS reply_to_id bigint REFERENCES chat_messages(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS chat_messages_reply_idx ON chat_messages (reply_to_id);
