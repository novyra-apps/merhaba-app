import { describe, it, expect } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { RateLimiter } from '../src/ratelimit.js';

const base = { NODE_ENV: 'test', JWT_SECRET: 'x'.repeat(40) } as any;

describe('hardening', () => {
  it('limiter counts per key inside the window', () => {
    const r = new RateLimiter(60_000);
    expect([1, 2, 3].map(() => r.allow('a', 2))).toEqual([true, true, false]);
    expect(r.allow('b', 2)).toBe(true); r.stop();
  });
  it('is off in tests by default, 300/min otherwise', () => {
    expect(loadConfig(base).RATE_LIMIT_PER_MIN).toBe(0);
    expect(loadConfig({ ...base, NODE_ENV: 'development' }).RATE_LIMIT_PER_MIN).toBe(300);
  });
  it('429 after the limit, with Retry-After, and security headers on every reply', async () => {
    const app = buildApp(loadConfig({ ...base, RATE_LIMIT_PER_MIN: '3' }));
    const codes: number[] = [];
    let last: any;
    for (let i = 0; i < 5; i++) { last = await app.inject({ method: 'GET', url: '/v1/health' }); codes.push(last.statusCode); }
    expect(codes).toEqual([200, 200, 200, 429, 429]);
    expect(last.headers['retry-after']).toBe('60');
    expect(last.headers['x-content-type-options']).toBe('nosniff');
    expect(last.headers['cache-control']).toBe('no-store');
    await app.close();
  });
  it('rejects oversized bodies', async () => {
    const app = buildApp(loadConfig(base));
    const r = await app.inject({ method: 'POST', url: '/v1/health', payload: 'x'.repeat(70_000), headers: { 'content-type': 'text/plain' } });
    expect([404, 413]).toContain(r.statusCode);
    await app.close();
  });
});
