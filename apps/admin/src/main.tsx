import React, { useCallback, useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import * as api from './api';
import { can, type Role } from './permissions';

function Login({ onDone }: { onDone: () => void }) {
  const [email, setEmail] = useState(''); const [pw, setPw] = useState(''); const [code, setCode] = useState(''); const [err, setErr] = useState('');
  const go = async (e: React.FormEvent) => { e.preventDefault(); setErr(''); try { await api.login(email, pw, code || undefined); onDone(); } catch (x) { setErr(api.errorText(x)); } };
  return <form onSubmit={go} style={{ display: 'grid', gap: 8, maxWidth: 320 }}>
    <h1>MERHABA Admin</h1>
    <input placeholder="email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="username" />
    <input placeholder="password" type="password" value={pw} onChange={(e) => setPw(e.target.value)} autoComplete="current-password" />
    <input placeholder="6-digit code (if enabled)" inputMode="numeric" value={code} onChange={(e) => setCode(e.target.value)} />
    <button>Sign in</button>{err && <p role="alert" style={{ color: 'crimson' }}>{err}</p>}
  </form>;
}

function Reports({ role }: { role: Role }) {
  const [rows, setRows] = useState<api.ReportRow[]>([]); const [msg, setMsg] = useState('');
  const load = useCallback(() => api.reports().then(setRows).catch((x) => setMsg(api.errorText(x))), []);
  useEffect(() => { load(); }, [load]);
  const act = async (f: () => Promise<unknown>) => { setMsg(''); try { await f(); await load(); } catch (x) { setMsg(api.errorText(x)); } };
  return <section><h2>Pending reports ({rows.length})</h2>{msg && <p role="alert">{msg}</p>}
    <table><thead><tr><th>Ref</th><th>Category</th><th>Priority</th><th>Created</th><th /></tr></thead><tbody>
      {rows.map((r) => <tr key={r.id}><td>{r.reference}</td><td>{r.category}</td><td>{r.priority}</td><td>{r.createdAt.slice(0, 16).replace('T', ' ')}</td><td>
        {can(role, 'reports.update') && <>
          <button onClick={() => act(() => api.reportAction(r.id, 'reject'))}>Reject</button>{' '}
          <button onClick={() => act(() => api.reportAction(r.id, 'escalate'))}>Escalate</button>{' '}
          <button onClick={() => act(() => api.reportAction(r.id, 'resolve'))}>Resolve</button>{' '}
        </>}
        {can(role, 'users.sanction') && <button onClick={() => { const h = Number(prompt('Suspend for how many hours?', '24')); if (h > 0) act(async () => { await api.sanction(r.reportedUserId, 'suspension', 'Report ' + r.reference, h, [r.id]); await api.reportAction(r.id, 'resolve'); }); }}>Suspend + resolve</button>}
      </td></tr>)}</tbody></table></section>;
}

function Appeals({ role }: { role: Role }) {
  const [rows, setRows] = useState<api.AppealRow[]>([]); const [msg, setMsg] = useState('');
  const load = useCallback(() => api.appeals().then(setRows).catch((x) => setMsg(api.errorText(x))), []);
  useEffect(() => { load(); }, [load]);
  const decide = async (id: string, ok: boolean) => { setMsg(''); try { await api.decide(id, ok); await load(); } catch (x) { setMsg(api.errorText(x)); } };
  return <section><h2>Appeals ({rows.length})</h2>{msg && <p role="alert">{msg}</p>}
    {rows.map((a) => <article key={a.id}><b>{a.sanctionType}</b>: {a.sanctionReason}<blockquote>{a.reason}</blockquote>
      {can(role, 'appeals.decide') && <><button onClick={() => decide(a.id, false)}>Keep restriction</button>{' '}<button onClick={() => decide(a.id, true)}>Accept appeal</button></>}</article>)}</section>;
}

function App() {
  const [s, setS] = useState<api.Session | null>(null);
  const refresh = () => api.session().then(setS).catch(() => setS(null));
  if (!s) return <main style={{ fontFamily: 'sans-serif', padding: 24 }}><Login onDone={refresh} /></main>;
  const role = s.role as Role;
  return <main style={{ fontFamily: 'sans-serif', padding: 24 }}>
    <p>Role: {role} <button onClick={() => { api.signOut(); setS(null); }}>Sign out</button></p>
    {can(role, 'reports.read') && <Reports role={role} />}
    {can(role, 'appeals.read') && <Appeals role={role} />}
    {!can(role, 'reports.read') && !can(role, 'appeals.read') && <p>No screens for this role yet.</p>}
  </main>;
}
createRoot(document.getElementById('root')!).render(<App />);
