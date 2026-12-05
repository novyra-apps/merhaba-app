import React from 'react';
import { createRoot } from 'react-dom/client';

function App() {
  return <main style={{ fontFamily: 'sans-serif', padding: 24 }}>
    <h1>MERHABA Admin</h1>
    <p>Foundation only. No screens are connected to the backend yet (phase 08).</p>
  </main>;
}
createRoot(document.getElementById('root')!).render(<App />);
