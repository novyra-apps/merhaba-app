import { SignJWT, jwtVerify } from 'jose';
import { createHash, randomBytes } from 'node:crypto';

const ACCESS_TTL_S = 15 * 60;
export const REFRESH_TTL_MS = 30 * 24 * 3600 * 1000;
const key = (secret: string) => new TextEncoder().encode(secret);

export async function signAccess(secret: string, userId: string): Promise<string> {
  return new SignJWT({}).setProtectedHeader({ alg: 'HS256' }).setSubject(userId).setIssuedAt()
    .setIssuer('merhaba').setExpirationTime(`${ACCESS_TTL_S}s`).sign(key(secret));
}
export async function verifyAccess(secret: string, token: string): Promise<string | null> {
  try {
    const { payload } = await jwtVerify(token, key(secret), { issuer: 'merhaba', algorithms: ['HS256'] });
    return typeof payload.sub === 'string' ? payload.sub : null;
  } catch { return null; }
}
export const newRefreshToken = () => randomBytes(32).toString('base64url');
/** Only the hash of a refresh token is stored. */
export const hashToken = (t: string) => createHash('sha256').update(t).digest('hex');
export const ACCESS_TTL_SECONDS = ACCESS_TTL_S;
