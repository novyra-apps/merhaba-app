-- Coin purchases: the shape of a purchase, before any store is wired to it.
--
-- Nothing here charges anyone. A row records what was asked for (pack, coins, price) and what the
-- store said (status, provider, provider reference); coins are credited only when a row reaches
-- 'paid', which today nothing can do. The routes that use this table answer only when COIN_PURCHASE
-- is on, and it is off by default, so the app keeps saying «الشراء غير متوفر».
CREATE TABLE IF NOT EXISTS coin_purchases (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  pack_id       text NOT NULL,
  coins         int NOT NULL CHECK (coins > 0),
  amount_minor  int NOT NULL CHECK (amount_minor >= 0),
  currency      text NOT NULL,
  status        text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'paid', 'cancelled', 'failed')),
  provider      text,
  provider_ref  text,
  created_at    timestamptz NOT NULL DEFAULT now(),
  settled_at    timestamptz
);

CREATE INDEX IF NOT EXISTS coin_purchases_user ON coin_purchases (user_id, created_at DESC);

-- One store receipt can only ever settle one purchase, so a replayed webhook cannot pay twice.
CREATE UNIQUE INDEX IF NOT EXISTS coin_purchases_provider_ref
  ON coin_purchases (provider, provider_ref) WHERE provider_ref IS NOT NULL;
