const BASE = (import.meta as any).env?.VITE_API_URL ?? '';
let token: string | null = null;   // memory only: closing the tab signs out, nothing sits in storage
export const signedIn = () => token !== null;
export const signOut = () => { token = null; };

export class ApiError extends Error { constructor(public status: number, public code: string) { super(code); } }

async function call<T>(method: string, path: string, body?: unknown, f: typeof fetch = fetch): Promise<T> {
  const r = await f(BASE + path, { method, headers: { 'content-type': 'application/json', ...(token ? { authorization: 'Bearer ' + token } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) });
  const j = await r.json().catch(() => null);
  if (r.status === 401 && token) token = null;
  if (!r.ok || !j?.ok) throw new ApiError(r.status, j?.error?.code ?? 'error');
  return j.data as T;
}

export interface Session { id: string; role: string; permissions: string[] }
export interface ReportRow { id: string; reference: string; category: string; status: string; priority: number; createdAt: string; reportedUserId: string }
export interface AppealRow { id: string; userId: string; sanctionId: string; reason: string; sanctionType: string; sanctionReason: string; createdAt: string }

export async function login(email: string, password: string, totp?: string) {
  const d = await call<{ token: string }>('POST', '/v1/admin/login', { email, password, ...(totp ? { totp } : {}) });
  token = d.token;
}
export const session = () => call<Session>('GET', '/v1/admin/session');
export const reports = (status = 'pending') => call<ReportRow[]>('GET', '/v1/admin/reports?status=' + status);
export const reportAction = (id: string, a: 'assign' | 'resolve' | 'reject' | 'escalate') => call<{}>('POST', `/v1/admin/reports/${id}/${a}`, {});
export const sanction = (userId: string, type: string, reason: string, hours?: number, reportIds?: string[]) =>
  call<{ sanctionId: string }>('POST', `/v1/admin/users/${userId}/sanction`, { type, reason, ...(hours ? { hours } : {}), ...(reportIds ? { reportIds } : {}) });
export const appeals = () => call<AppealRow[]>('GET', '/v1/admin/appeals');
export const decide = (id: string, accept: boolean, note?: string) => call<{}>('POST', `/v1/admin/appeals/${id}/decide`, { accept, ...(note ? { note } : {}) });

export const errorText = (e: unknown) => e instanceof ApiError
  ? ({ invalid_credentials: 'Wrong email, password or code', locked: 'Too many attempts. Try later.', forbidden: 'Your role cannot do that', unauthorized: 'Signed out' } as Record<string, string>)[e.code] ?? 'Error: ' + e.code
  : 'Network error';
