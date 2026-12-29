import React, { useCallback, useEffect, useState } from 'react';
import * as api from './api';
import { can, type Role } from './permissions';

export const useLoad = <T,>(f: () => Promise<T>, deps: unknown[] = []) => {
  const [data, setData] = useState<T | null>(null); const [err, setErr] = useState('');
  const load = useCallback(() => { setErr(''); return f().then(setData).catch((x) => setErr(api.errorText(x))); }, deps); // eslint-disable-line
  useEffect(() => { load(); }, [load]);
  return { data, err, load };
};
const day = (n: number) => new Date(Date.now() - n * 86400_000).toISOString().slice(0, 10);

export function Overview() {
  const { data, err } = useLoad(api.overview);
  if (err) return <p role="alert">{err}</p>; if (!data) return <p>Loading…</p>;
  const rows: Array<[string, unknown]> = [['Registered users', data.totalUsers], ['Active (seen in 24h)', data.activeUsers24h], ['Online now', data.onlineUsers], ['Waiting in queue', data.queuedUsers],
    ['Active sessions', data.activeSessions], ['Sessions today', data.sessionsToday], ['Total sessions', data.totalSessions], ['Avg session (s)', data.avgSessionSeconds],
    ['New in 24h', data.newRegistrations24h], ['Reports awaiting review', data.reportsAwaitingReview], ['Suspended', data.suspendedAccounts], ['Banned', data.bannedAccounts],
    ['Sessions not failed (%)', data.matchingSuccessRate], ['Matching wait', data.matchingWaitSeconds === null ? 'not measured yet' : data.matchingWaitSeconds],
    ['Database', data.health.database], ['Realtime', data.health.realtime]];
  return <section><h2>Overview</h2><table><tbody>{rows.map(([k, v]) => <tr key={k}><th align="left">{k}</th><td>{String(v ?? 'n/a')}</td></tr>)}</tbody></table></section>;
}

export function Users({ role }: { role: Role }) {
  const [q, setQ] = useState(''); const [status, setStatus] = useState(''); const [sel, setSel] = useState<any>(null); const [msg, setMsg] = useState('');
  const list = useLoad(() => api.users(q, status), [q, status]);
  const open = async (id: string) => { setMsg(''); try { const u = await api.userDetail(id); u.notes = can(role, 'users.read') ? await api.notes('user', id).catch(() => []) : []; setSel(u); } catch (x) { setMsg(api.errorText(x)); } };
  const act = async (f: () => Promise<unknown>, confirmText: string) => { if (!confirm(confirmText)) return; setMsg(''); try { await f(); await open(sel.id); await list.load(); } catch (x) { setMsg(api.errorText(x)); } };
  return <section><h2>Users</h2>{msg && <p role="alert">{msg}</p>}
    <input placeholder="user id, exact email, or name" value={q} onChange={(e) => setQ(e.target.value)} />{' '}
    <select value={status} onChange={(e) => setStatus(e.target.value)}><option value="">any status</option><option>active</option><option>suspended</option><option>banned</option></select>
    <table><tbody>{list.data?.map((u) => <tr key={u.id}><td>{u.displayName}</td><td>{u.status}</td><td>{u.country ?? ''}</td><td><button onClick={() => open(u.id)}>Open</button></td></tr>)}</tbody></table>
    {sel && <article><h3>{sel.displayName} ({sel.status})</h3><p style={{ fontSize: 12 }}>{sel.id}</p>
      {sel.email !== undefined && <p>Email: {sel.email} · Country: {sel.country} · Reports against: {sel.reportsAgainst}</p>}
      {can(role, 'users.sanction') && <p>
        <button onClick={() => { const h = Number(prompt('Suspend for how many hours?', '24')); const why = h > 0 ? prompt('Reason') : null; if (h > 0 && why) act(() => api.sanction(sel.id, 'suspension', why, h), `Suspend ${sel.displayName} for ${h}h?`); }}>Suspend</button>{' '}
        {role !== 'moderator' && <button onClick={() => { const why = prompt('Reason for a permanent ban'); if (why) act(() => api.sanction(sel.id, 'ban', why), `Permanently ban ${sel.displayName}?`); }}>Ban</button>}{' '}
        <button onClick={() => act(() => api.restore(sel.id), `Restore ${sel.displayName} and reverse all active sanctions?`)}>Restore</button></p>}
      {sel.sanctions && <><h4>Sanctions</h4><ul>{sel.sanctions.map((s: any) => <li key={s.id}>{s.sanction_type} · {s.status} · {s.reason}{s.status === 'active' && can(role, 'users.sanction') && <> <button onClick={() => act(() => api.reverseSanction(s.id), 'Reverse this sanction?')}>Reverse</button></>}</li>)}</ul></>}
      {sel.notes && <><h4>Internal notes</h4><ul>{sel.notes.map((n: any) => <li key={n.id}>{n.note}</li>)}</ul>
        {can(role, 'reports.update') && <button onClick={() => { const n = prompt('Note (internal only)'); if (n) api.addNote('user', sel.id, n).then(() => open(sel.id)).catch((x) => setMsg(api.errorText(x))); }}>Add note</button>}</>}
    </article>}</section>;
}

export function Reports({ role }: { role: Role }) {
  const [status, setStatus] = useState('pending'); const [high, setHigh] = useState(false); const [msg, setMsg] = useState('');
  const { data, load } = useLoad(() => api.reports(status, high ? 'high' : ''), [status, high]);
  const act = async (f: () => Promise<unknown>) => { setMsg(''); try { await f(); await load(); } catch (x) { setMsg(api.errorText(x)); } };
  return <section><h2>Reports</h2>{msg && <p role="alert">{msg}</p>}
    <select value={status} onChange={(e) => setStatus(e.target.value)}>{['pending', 'in_review', 'escalated', 'resolved', 'rejected'].map((s) => <option key={s}>{s}</option>)}</select>{' '}
    <label><input type="checkbox" checked={high} onChange={(e) => setHigh(e.target.checked)} /> high priority only</label>
    <table><thead><tr><th>Ref</th><th>Category</th><th>Priority</th><th>Created</th><th /></tr></thead><tbody>
      {data?.map((r) => <tr key={r.id}><td>{r.reference}</td><td>{r.category}</td><td>{r.priority}</td><td>{r.createdAt.slice(0, 16).replace('T', ' ')}</td><td>
        {can(role, 'reports.update') && <>
          <button onClick={() => act(() => api.reportAction(r.id, 'assign'))}>Take</button>{' '}
          <button onClick={() => { const why = prompt('Reason for rejecting'); if (why) act(() => api.reportAction(r.id, 'reject', why)); }}>Reject</button>{' '}
          <button onClick={() => act(() => api.reportAction(r.id, 'escalate'))}>Escalate</button>{' '}
          <button onClick={() => act(() => api.reportAction(r.id, 'resolve'))}>Resolve</button>{' '}
          <button onClick={() => { const n = prompt('Internal note'); if (n) act(() => api.addNote('report', r.id, n)); }}>Note</button>{' '}</>}
        {can(role, 'users.sanction') && <button onClick={() => { const h = Number(prompt('Suspend for how many hours?', '24')); if (h > 0 && confirm('Suspend the reported user and resolve this report?')) act(async () => { await api.sanction(r.reportedUserId, 'suspension', 'Report ' + r.reference, h, [r.id]); await api.reportAction(r.id, 'resolve'); }); }}>Suspend + resolve</button>}
      </td></tr>)}</tbody></table></section>;
}

export function Appeals({ role }: { role: Role }) {
  const { data, load } = useLoad(api.appeals); const [msg, setMsg] = useState(''); const [detail, setDetail] = useState<any>(null);
  const decide = async (id: string, ok: boolean) => { const note = prompt('Decision explanation (recorded)'); if (!note) return; setMsg(''); try { await api.decide(id, ok, note); setDetail(null); await load(); } catch (x) { setMsg(api.errorText(x)); } };
  return <section><h2>Appeals ({data?.length ?? 0})</h2>{msg && <p role="alert">{msg}</p>}
    {data?.map((a) => <article key={a.id}><b>{a.sanctionType}</b>: {a.sanctionReason}<blockquote>{a.reason}</blockquote>
      <button onClick={() => api.appealDetail(a.id).then(setDetail).catch((x) => setMsg(api.errorText(x)))}>Details</button>{' '}
      {can(role, 'appeals.decide') && <><button onClick={() => decide(a.id, false)}>Keep restriction</button>{' '}<button onClick={() => decide(a.id, true)}>Accept and restore</button></>}
      {detail?.id === a.id && <ul><li>Sanction issued {detail.sanction.issuedAt?.slice(0, 16)} · status {detail.sanction.status}</li>{detail.relatedReports.map((r: any) => <li key={r.id}>Report {r.reference}: {r.category} ({r.status})</li>)}</ul>}
    </article>)}</section>;
}

const Bars = ({ rows, k }: { rows: Array<Record<string, any>>; k: string }) => { const m = Math.max(1, ...rows.map((r) => r[k] ?? 0));
  return <div style={{ display: 'flex', alignItems: 'flex-end', gap: 2, height: 60 }}>{rows.map((r) => <div key={r.day} title={`${r.day}: ${r[k]}`} style={{ flex: 1, background: '#4a6', height: `${((r[k] ?? 0) / m) * 100}%`, minHeight: 1 }} />)}</div>; };

export function Analytics({ role }: { role: Role }) {
  const [from, setFrom] = useState(day(29)); const [to, setTo] = useState(day(0)); const [msg, setMsg] = useState('');
  const { data, err } = useLoad(() => api.analytics(from, to), [from, to]);
  const exp = (m: string) => api.exportCsv(m, from, to).catch((x) => setMsg(api.errorText(x)));
  return <section><h2>Analytics</h2>{(err || msg) && <p role="alert">{err || msg}</p>}
    <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} /> to <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
    {data && <>
      <h4>Registrations</h4><Bars rows={data.registrations} k="count" /><h4>Sessions</h4><Bars rows={data.sessions} k="count" />
      <h4>Users in a call (daily)</h4><Bars rows={data.activeUsers} k="daily" /><p>Last day: weekly {data.activeUsers.at(-1)?.weekly}, monthly {data.activeUsers.at(-1)?.monthly}. "Active" means was in a call.</p>
      <h4>Sanctions per day</h4><Bars rows={data.sanctionsPerDay} k="count" />
      <p>Day-7 retention: {data.retentionDay7.pct ?? 'n/a'}% ({data.retentionDay7.retained}/{data.retentionDay7.cohort})</p>
      <h4>Reports by category</h4><ul>{data.reportsByCategory.map((r: any) => <li key={r.category}>{r.category}: {r.count}</li>)}</ul>
      <h4>Countries</h4><ul>{data.countries.map((r: any) => <li key={r.country}>{r.country}: {r.users}</li>)}</ul>
      {can(role, 'analytics.export') && <p>Export CSV: {['registrations', 'sessions', 'activeUsers', 'reportsByCategory', 'sanctionsPerDay', 'countries'].map((m) => <button key={m} onClick={() => exp(m)}>{m}</button>)}</p>}</>}
  </section>;
}

export function Settings() {
  const { data, load, err } = useLoad(api.settings); const [msg, setMsg] = useState('');
  const edit = async (key: string, critical: boolean, cur: unknown) => {
    const t = prompt(`New JSON value for ${key}`, JSON.stringify(cur ?? {})); if (t === null) return;
    let v: unknown; try { v = JSON.parse(t); } catch { setMsg('Not valid JSON'); return; }
    if (critical && prompt(`Critical setting. Type "${key}" to confirm`) !== key) { setMsg('Not confirmed'); return; }
    setMsg(''); try { await api.putSetting(key, v, critical ? key : undefined); await load(); } catch (x) { setMsg(api.errorText(x)); }
  };
  return <section><h2>Settings</h2>{(err || msg) && <p role="alert">{err || msg}</p>}
    <p style={{ fontSize: 12 }}>Only maintenance mode is enforced by the server today. The others are stored for the features that will read them.</p>
    <table><tbody>{data?.map((s) => <tr key={s.key}><th align="left">{s.key}{s.critical ? ' ⚠' : ''}</th><td><code>{JSON.stringify(s.value)}</code></td><td><button onClick={() => edit(s.key, s.critical, s.value)}>Edit</button></td></tr>)}</tbody></table></section>;
}
