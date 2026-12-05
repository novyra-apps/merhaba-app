import { createRemoteJWKSet, jwtVerify } from 'jose';

export interface GoogleIdentity { sub: string; email: string | null; emailVerified: boolean; name: string | null; picture: string | null }
export type GoogleVerifier = (idToken: string) => Promise<GoogleIdentity | null>;

/** Verifies a Google ID token (signature, issuer, expiry, audience = our web client id). */
export function googleVerifier(webClientId: string): GoogleVerifier {
  const jwks = createRemoteJWKSet(new URL('https://www.googleapis.com/oauth2/v3/certs'));
  return async (idToken) => {
    try {
      const { payload } = await jwtVerify(idToken, jwks, { issuer: ['https://accounts.google.com', 'accounts.google.com'], audience: webClientId });
      if (typeof payload.sub !== 'string') return null;
      return {
        sub: payload.sub,
        email: typeof payload.email === 'string' ? payload.email : null,
        emailVerified: payload.email_verified === true,
        name: typeof payload.name === 'string' ? payload.name : null,
        picture: typeof payload.picture === 'string' ? payload.picture : null,
      };
    } catch { return null; }
  };
}
