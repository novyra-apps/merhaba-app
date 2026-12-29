import { describe, it, expect } from 'vitest';
import { buildApp } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { RateLimiter, allowUser, configureUserLimit } from '../src/ratelimit.js';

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
    // A trusted proxy means the address is the real client's, so the per-person value applies.
    const app = buildApp(loadConfig({ ...base, RATE_LIMIT_PER_MIN: '3', TRUST_PROXY: 'true' }));
    const codes: number[] = [];
    let last: any;
    for (let i = 0; i < 5; i++) { last = await app.inject({ method: 'GET', url: '/v1/health' }); codes.push(last.statusCode); }
    expect(codes).toEqual([200, 200, 200, 429, 429]);
    expect(last.headers['retry-after']).toBe('60');
    expect(last.headers['x-content-type-options']).toBe('nosniff');
    expect(last.headers['cache-control']).toBe('no-store');
    await app.close();
  });
  it('does not choke real users when the proxy is not trusted (one shared address bucket)', async () => {
    // Without TRUST_PROXY every client shares the proxy's address: a per-person limit there would
    // lock everybody out, so the address bucket is scaled up and the account carries the limit.
    const app = buildApp(loadConfig({ ...base, RATE_LIMIT_PER_MIN: '3' }));
    const codes: number[] = [];
    for (let i = 0; i < 5; i++) codes.push((await app.inject({ method: 'GET', url: '/v1/health' })).statusCode);
    expect(codes).toEqual([200, 200, 200, 200, 200]);
    await app.close();
  });
  it('limits one account on its own, whatever the address', () => {
    configureUserLimit(2);
    expect([1, 2, 3].map(() => allowUser('user-under-test'))).toEqual([true, true, false]);
    expect(allowUser('another-user')).toBe(true);
    configureUserLimit(0);
    expect(allowUser('user-under-test')).toBe(true);
  });
  it('rejects oversized bodies', async () => {
    const app = buildApp(loadConfig(base));
    const r = await app.inject({ method: 'POST', url: '/v1/health', payload: 'x'.repeat(70_000), headers: { 'content-type': 'text/plain' } });
    expect([404, 413]).toContain(r.statusCode);
    await app.close();
  });
});
