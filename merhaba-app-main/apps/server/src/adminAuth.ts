import { createCipheriv, createDecipheriv, createHash, createHmac, randomBytes, scryptSync, timingSafeEqual } from 'node:crypto';
import { SignJWT, jwtVerify } from 'jose';

/** scrypt$N$salt$hash. Only the hash is stored. */
export function hashPassword(pw: string): string {
  const salt = randomBytes(16);
  return `scrypt$${salt.toString('base64url')}$${scryptSync(pw, salt, 32).toString('base64url')}`;
}
export function verifyPassword(pw: string, stored: string): boolean {
  const [alg, s, h] = stored.split('$');
  if (alg !== 'scrypt' || !s || !h) return false;
  const a = scryptSync(pw, Buffer.from(s, 'base64url'), 32), b = Buffer.from(h, 'base64url');
  return a.length === b.length && timingSafeEqual(a, b);
}

const key = (secret: string) => new TextEncoder().encode(secret + ':admin');
export const signAdmin = (secret: string, adminId: string) =>
  new SignJWT({}).setProtectedHeader({ alg: 'HS256' }).setSubject(adminId).setIssuer('merhaba-admin').setIssuedAt().setExpirationTime('30m').sign(key(secret));
export async function verifyAdmin(secret: string, token: string): Promise<string | null> {
  try { const { payload } = await jwtVerify(token, key(secret), { issuer: 'merhaba-admin', algorithms: ['HS256'] }); return typeof payload.sub === 'string' ? payload.sub : null; } catch { return null; }
}

/** Permission match: '*' is everything, 'reports.*' covers 'reports.read', otherwise exact. */
export function hasPermission(granted: string[], needed: string): boolean {
  return granted.some((g) => g === '*' || g === needed || (g.endsWith('.*') && needed.startsWith(g.slice(0, -1))));
}

// ---- TOTP (RFC 6238, SHA-1, 6 digits, 30 s) with a secret encrypted at rest (AES-256-GCM, key from the server secret)
const B32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
export const newTotpSecret = () => { const b = randomBytes(20); let bits = '', out = ''; for (const x of b) bits += x.toString(2).padStart(8, '0'); for (let i = 0; i < bits.length; i += 5) out += B32[parseInt(bits.slice(i, i + 5), 2)]; return out; };
function b32decode(s: string) { let bits = ''; for (const c of s) bits += B32.indexOf(c).toString(2).padStart(5, '0'); const out: number[] = []; for (let i = 0; i + 8 <= bits.length; i += 8) out.push(parseInt(bits.slice(i, i + 8), 2)); return Buffer.from(out); }
export function totpAt(secret: string, timeMs: number): string {
  const c = Buffer.alloc(8); c.writeBigUInt64BE(BigInt(Math.floor(timeMs / 30000)));
  const h = createHmac('sha1', b32decode(secret)).update(c).digest(); const o = h[h.length - 1] & 15;
  return (((h.readUInt32BE(o) & 0x7fffffff) % 1_000_000) + '').padStart(6, '0');
}
export const verifyTotp = (secret: string, code: string, now = Date.now()) => [-1, 0, 1].some((d) => totpAt(secret, now + d * 30000) === code);
const ek = (secret: string) => createHash('sha256').update('mfa:' + secret).digest();
export function encryptSecret(serverSecret: string, plain: string): string {
  const iv = randomBytes(12), c = createCipheriv('aes-256-gcm', ek(serverSecret), iv); const ct = Buffer.concat([c.update(plain, 'utf8'), c.final()]);
  return [iv, c.getAuthTag(), ct].map((b) => b.toString('base64url')).join('.');
}
export function decryptSecret(serverSecret: string, enc: string): string | null {
  try { const [iv, tag, ct] = enc.split('.').map((x) => Buffer.from(x, 'base64url')); const d = createDecipheriv('aes-256-gcm', ek(serverSecret), iv); d.setAuthTag(tag); return Buffer.concat([d.update(ct), d.final()]).toString('utf8'); } catch { return null; }
}
