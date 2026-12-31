/** Small fixed-window rate limiter, in memory (single instance). No dependencies. */
export class RateLimiter {
  private hits = new Map<string, { n: number; reset: number }>();
  private timer: NodeJS.Timeout;
  constructor(private windowMs = 60_000) {
    this.timer = setInterval(() => { const t = Date.now(); for (const [k, v] of this.hits) if (v.reset <= t) this.hits.delete(k); }, windowMs);
    this.timer.unref();
  }
  /** Returns true when the call is allowed. */
  allow(key: string, max: number): boolean {
    const t = Date.now(); const h = this.hits.get(key);
    if (!h || h.reset <= t) { this.hits.set(key, { n: 1, reset: t + this.windowMs }); return true; }
    return ++h.n <= max;
  }
  stop() { clearInterval(this.timer); }
}

/**
 * Per-identity limit for authenticated requests. Per-address limits are useless behind a proxy
 * that is not trusted (everyone shares the proxy's address) and unfair on mobile networks where
 * many people share one address, so the account itself carries the limit.
 */
let userLimitPerMin = 0;
export function configureUserLimit(perMin: number | undefined) { userLimitPerMin = perMin ?? 0; }
const userLimiter = new RateLimiter();
/** True when the user is within the limit. 0 (tests, or RATE_LIMIT_PER_MIN=0) turns the check off. */
export function allowUser(userId: string): boolean { return !userLimitPerMin || userLimiter.allow('u:' + userId, userLimitPerMin); }

/**
 * Per-action caps: a broad per-minute limit does not stop one account from sending a thousand
 * friend requests an hour. Each action names its own ceiling, counted per account, and rides the
 * same switch as the per-minute limit: with RATE_LIMIT_PER_MIN unset (tests, local dev) it is off.
 */
const actionLimiter = new RateLimiter(3_600_000);
export function allowAction(userId: string, action: string, maxPerHour: number): boolean {
  if (!userLimitPerMin) return true;
  return actionLimiter.allow('a:' + action + ':' + userId, maxPerHour);
}
