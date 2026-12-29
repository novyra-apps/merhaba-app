-- Media and gifts inside friend-to-friend messages.

ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS kind text NOT NULL DEFAULT 'text';
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS gift text;
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS media_mime text;
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS media_size integer;
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS media bytea;

-- A media or gift message carries no text of its own, so the 1..500 rule becomes 0..500.
-- The route still refuses an empty text message.
ALTER TABLE chat_messages DROP CONSTRAINT IF EXISTS chat_messages_text_check;
ALTER TABLE chat_messages ADD CONSTRAINT chat_messages_text_len CHECK (char_length(text) <= 500);

-- The kind is one of four; kept as a check so a bad value can never be stored.
ALTER TABLE chat_messages DROP CONSTRAINT IF EXISTS chat_messages_kind_check;
ALTER TABLE chat_messages ADD CONSTRAINT chat_messages_kind_check CHECK (kind IN ('text', 'image', 'video', 'gift'));
