import React, { useState } from 'react';
import { createRoot } from 'react-dom/client';
import * as api from './api';
import { can, type Role } from './permissions';
import { Analytics, Appeals, Overview, Reports, Settings, Users } from './pages';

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

function App() {
  const [s, setS] = useState<api.Session | null>(null); const [tab, setTab] = useState('');
  const refresh = () => api.session().then(setS).catch(() => setS(null));
  if (!s) return <main style={{ fontFamily: 'sans-serif', padding: 24 }}><Login onDone={refresh} /></main>;
  const role = s.role as Role;
  const tabs: Array<[string, string, boolean]> = [['overview', 'Overview', can(role, 'analytics.read')], ['reports', 'Reports', can(role, 'reports.read')], ['users', 'Users', can(role, 'users.read') || can(role, 'users.read.limited')],
    ['appeals', 'Appeals', can(role, 'appeals.read')], ['analytics', 'Analytics', can(role, 'analytics.read')], ['settings', 'Settings', can(role, 'settings.write')]];
  const shown = tabs.filter((t) => t[2]); const cur = shown.find((t) => t[0] === tab)?.[0] ?? shown[0]?.[0];
  return <main style={{ fontFamily: 'sans-serif', padding: 24 }}>
    <p>Role: {role} <button onClick={() => { api.signOut(); setS(null); }}>Sign out</button></p>
    <nav>{shown.map(([k, l]) => <button key={k} disabled={k === cur} onClick={() => setTab(k)}>{l}</button>)}</nav>
    {cur === 'overview' && <Overview />}{cur === 'reports' && <Reports role={role} />}{cur === 'users' && <Users role={role} />}
    {cur === 'appeals' && <Appeals role={role} />}{cur === 'analytics' && <Analytics role={role} />}{cur === 'settings' && <Settings />}
    {!cur && <p>No screens for this role.</p>}
  </main>;
}
createRoot(document.getElementById('root')!).render(<App />);
