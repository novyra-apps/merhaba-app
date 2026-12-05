import { z } from 'zod';

const schema = z.object({
  PORT: z.coerce.number().int().default(8080),
  DATABASE_URL: z.string().optional(),
  GOOGLE_WEB_CLIENT_ID: z.string().optional(),
  JWT_SECRET: z.string().min(32).optional(),
  ICE_SERVERS_JSON: z.string().optional(),
  /** Firebase service account JSON for push (free). Environment only, never committed. Without it, notices stay in-app. */
  FCM_SERVICE_ACCOUNT_JSON: z.string().optional(),
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
});

export type Config = z.infer<typeof schema>;

/** Reads and validates environment variables. In production the secrets are required. */
export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const cfg = schema.parse(env);
  if (cfg.NODE_ENV === 'production') {
    for (const k of ['DATABASE_URL', 'GOOGLE_WEB_CLIENT_ID', 'JWT_SECRET'] as const) {
      if (!cfg[k]) throw new Error(`${k} is required in production`);
    }
  }
  return cfg;
}
