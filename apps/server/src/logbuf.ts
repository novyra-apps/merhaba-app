/** A small in-memory ring of recent server trouble, so the owner can see it without a log service. */
export interface LogLine { at: string; level: 'error' | 'warn'; method: string; url: string; status: number; message: string }
const MAX = 200;
const buf: LogLine[] = [];

export function recordLog(line: Omit<LogLine, 'at'>) {
  buf.push({ at: new Date().toISOString(), ...line });
  while (buf.length > MAX) buf.shift();
}

/** Newest first. */
export function recentLogs(limit = 100): LogLine[] {
  return buf.slice(-Math.min(Math.max(limit, 1), MAX)).reverse();
}

export function logCount(): number {
  return buf.length;
}
