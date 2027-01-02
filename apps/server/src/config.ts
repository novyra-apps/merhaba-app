import { z } from 'zod';

const schema = z.object({
  PORT: z.coerce.number().int().default(8080),
  DATABASE_URL: z.string().optional(),
  GOOGLE_WEB_CLIENT_ID: z.string().optional(),
  JWT_SECRET: z.string().min(32).optional(),
  ICE_SERVERS_JSON: z.string().optional(),
  /** Firebase service account JSON for push (free). Environment only, never committed. Without it, notices stay in-app. */
  FCM_SERVICE_ACCOUNT_JSON: z.string().optional(),
  /** Requests per minute per IP across the API. 0 turns the limiter off (default in tests). Auth and admin login have stricter fixed limits. */
  RATE_LIMIT_PER_MIN: z.coerce.number().int().min(0).optional(),
  /** Google accounts allowed into the web console, comma separated. Defaults to the owner's own account. */
  ADMIN_EMAILS: z.string().optional(),
  /** Secret the internal test client sends to /v1/dev/token. Unset (the default) leaves that route out entirely. */
  DEV_TOKEN_SECRET: z.string().min(16).optional(),
  /**
   * A long random string that lets the admin console work without a human session: automation sends
   * it as x-admin-service-token. Unset (the default) leaves those routes out entirely.
   */
  ADMIN_SERVICE_TOKEN: z.string().min(24).optional(),
  /**
   * Cloudflare Realtime TURN. The key pair is what its TURN service accepts as username/credential;
   * with it set every call gets a relay path, which is what a symmetric NAT needs. Unset = STUN only.
   */
  CLOUDFLARE_TURN_KEY_ID: z.string().optional(),
  CLOUDFLARE_TURN_KEY_SECRET: z.string().optional(),
  /** The Cloudflare account and an API token that may manage TURN keys. Not needed to use a key. */
  CLOUDFLARE_ACCOUNT_ID: z.string().optional(),
  CLOUDFLARE_TURN_TOKEN: z.string().optional(),
  /**
   * Google Play Age Signals. Off until the store integration exists; the endpoint then answers
   * not_enabled instead of pretending to verify anybody.
   */
  PLAY_AGE_SIGNALS: z.enum(['true', 'false']).default('false'),
  /** The only account /v1/dev/token can ever mint a token for. Set together with DEV_TOKEN_SECRET. */
  DEV_TEST_USER_ID: z.string().uuid().optional(),
  /** sha256 of the key that may mint a test-client code; defaults to the one in app.ts. */
  DEV_CODE_KEY_SHA256: z.string().regex(/^[0-9a-f]{64}$/).optional(),
  /** Browser origins allowed to call the API cross-origin, comma separated. Empty (the default) sends no CORS headers at all. */
  CORS_ORIGINS: z.string().optional(),
  /** Set to true only behind a reverse proxy you control, so the client IP comes from X-Forwarded-For. */
  TRUST_PROXY: z.enum(['true', 'false']).default('false'),
  /** How long a queued search waits for a compatible person before the server answers no_match. 0 turns it off. */
  MATCH_TIMEOUT_SECONDS: z.coerce.number().int().min(0).max(3600).optional(),
  /** The same two people are not paired again within this many seconds of their last match. */
  REMATCH_BLOCK_SECONDS: z.coerce.number().int().min(0).max(3600).optional(),
  /** How often the queue is looked at again for pairs whose rematch block has run out. */
  QUEUE_RETRY_SECONDS: z.coerce.number().int().min(1).max(300).optional(),
  /**
   * Review-before-publish for photo posts. Off by default: the upload is validated and stripped of
   * metadata, and published at once. Set to 'true' to hold every photo post hidden until a
   * moderator releases it in the admin console.
   */
  MEDIA_REVIEW: z.enum(['true', 'false']).default('false'),
  /**
   * Review before publish for an account with no record yet: younger than seven days, or fewer than
   * three published posts. On in production, so a new account's photos are seen by a moderator first;
   * off in tests, which create brand-new accounts and expect their posts to appear.
   */
  REVIEW_NEW_ACCOUNTS: z.enum(['true', 'false']).optional(),
  /**
   * Coin purchases. Off by default: no store is wired yet, so the routes that would start a purchase
   * answer "not available" and the app keeps saying the same. Turning it on only opens the scaffolding.
   */
  COIN_PURCHASE: z.enum(['true', 'false']).default('false'),
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
});

export type Config = z.infer<typeof schema>;

/** Reads and validates environment variables. In production the secrets are required. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const cfg = schema.parse(env);
  if (cfg.RATE_LIMIT_PER_MIN === undefined) cfg.RATE_LIMIT_PER_MIN = cfg.NODE_ENV === 'test' ? 0 : 300;
  if (cfg.REVIEW_NEW_ACCOUNTS === undefined) cfg.REVIEW_NEW_ACCOUNTS = cfg.NODE_ENV === 'production' ? 'true' : 'false';
  if (cfg.MATCH_TIMEOUT_SECONDS === undefined) cfg.MATCH_TIMEOUT_SECONDS = 90;
  if (cfg.REMATCH_BLOCK_SECONDS === undefined) cfg.REMATCH_BLOCK_SECONDS = 30;
  if (cfg.QUEUE_RETRY_SECONDS === undefined) cfg.QUEUE_RETRY_SECONDS = 5;
  if (cfg.NODE_ENV === 'production') {
    for (const k of ['DATABASE_URL', 'GOOGLE_WEB_CLIENT_ID', 'JWT_SECRET'] as const) {
      if (!cfg[k]) throw new Error(`${k} is required in production`);
    }
  }
  return cfg;
}
