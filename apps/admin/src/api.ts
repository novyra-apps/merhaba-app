const BASE = (import.meta as any).env?.VITE_API_URL ?? '';
let token: string | null = null;   // memory only: closing the tab signs out, nothing sits in storage
export const signedIn = () => token !== null;
export const signOut = () => { token = null; };

export class ApiError extends Error { constructor(public status: number, public code: string) { super(code); } }

export async function call<T>(method: string, path: string, body?: unknown, f: typeof fetch = fetch): Promise<T> {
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
export const reports = (status = 'pending', priority = '') => call<ReportRow[]>('GET', `/v1/admin/reports?status=${status}${priority ? '&priority=' + priority : ''}`);
export const reportAction = (id: string, a: 'assign' | 'resolve' | 'reject' | 'escalate', reason?: string) => call<{}>('POST', `/v1/admin/reports/${id}/${a}`, reason ? { reason } : {});
export const sanction = (userId: string, type: string, reason: string, hours?: number, reportIds?: string[]) =>
  call<{ sanctionId: string }>('POST', `/v1/admin/users/${userId}/sanction`, { type, reason, ...(hours ? { hours } : {}), ...(reportIds ? { reportIds } : {}) });
export const appeals = () => call<AppealRow[]>('GET', '/v1/admin/appeals');
export const appealDetail = (id: string) => call<any>('GET', `/v1/admin/appeals/${id}`);
export const decide = (id: string, accept: boolean, note?: string) => call<{}>('POST', `/v1/admin/appeals/${id}/decide`, { accept, ...(note ? { note } : {}) });

export const overview = () => call<Record<string, any>>('GET', '/v1/admin/overview');
export const analytics = (from: string, to: string) => call<any>('GET', `/v1/admin/analytics?from=${from}&to=${to}`);
export const users = (q: string, status: string) => call<Array<{ id: string; displayName: string; status: string; country?: string; createdAt?: string }>>('GET', `/v1/admin/users?q=${encodeURIComponent(q)}&status=${status}`);
export const userDetail = (id: string) => call<any>('GET', `/v1/admin/users/${id}`);
export const restore = (id: string) => call<{ reversed: number }>('POST', `/v1/admin/users/${id}/restore`, {});
export const reverseSanction = (id: string) => call<{}>('POST', `/v1/admin/sanctions/${id}/reverse`, {});
export const addNote = (targetType: string, targetId: string, note: string) => call<{}>('POST', '/v1/admin/notes', { targetType, targetId, note });
export const notes = (targetType: string, targetId: string) => call<Array<{ id: string; note: string; createdAt: string }>>('GET', `/v1/admin/notes?targetType=${targetType}&targetId=${targetId}`);
export const settings = () => call<Array<{ key: string; critical: boolean; value: unknown; updatedAt: string | null }>>('GET', '/v1/admin/settings');
export const putSetting = (key: string, value: unknown, confirm?: string) => call<{}>('PUT', `/v1/admin/settings/${key}`, { value, ...(confirm ? { confirm } : {}) });
/** Export needs the Authorization header, so it is fetched as a blob and saved from memory. */
export async function exportCsv(metric: string, from: string, to: string) {
  const r = await fetch(`${BASE}/v1/admin/analytics/export?metric=${metric}&from=${from}&to=${to}`, { headers: token ? { authorization: 'Bearer ' + token } : {} });
  if (!r.ok) throw new ApiError(r.status, (await r.json().catch(() => null))?.error?.code ?? 'error');
  const url = URL.createObjectURL(await r.blob()); const a = document.createElement('a'); a.href = url; a.download = `${metric}-${from}-${to}.csv`; a.click(); URL.revokeObjectURL(url);
}

export const errorText = (e: unknown) => e instanceof ApiError
  ? ({ invalid_credentials: 'Wrong email, password or code', locked: 'Too many attempts. Try later.', forbidden: 'Your role cannot do that', reason_required: 'A reason is required', confirmation_required: 'Confirmation required', maintenance: 'Server is in maintenance', unauthorized: 'Signed out' } as Record<string, string>)[e.code] ?? 'Error: ' + e.code
  : 'Network error';
