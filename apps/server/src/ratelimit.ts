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
