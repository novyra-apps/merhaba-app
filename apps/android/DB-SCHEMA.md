# Liqa server database (SQLite)

One file: `liqa.db` (override with `DB_PATH`). Engine: Node's built-in
`node:sqlite` — zero native dependencies. WAL mode. All timestamps are ISO
strings (UTC).

## Tables

### users
One row per account, upserted on each verified-token hello (dev-mode
connections are anonymous and not recorded).

| column | type | meaning |
| --- | --- | --- |
| sub | TEXT PRIMARY KEY | Google account id (`sub` claim) |
| email | TEXT | from the verified token |
| name | TEXT | display name |
| gender | TEXT | self-declared filter value |
| region | TEXT | self-declared filter value |
| created_at | TEXT | first connection |
| last_seen | TEXT | most recent connection |

### reports
Append-only moderation log. Never deleted by the server.

| column | type | meaning |
| --- | --- | --- |
| id | INTEGER PRIMARY KEY AUTOINCREMENT | |
| at | TEXT | when the report was filed |
| room | TEXT | match room id |
| reason | TEXT | reporter's chosen reason |
| reporter_sub / reporter_name | TEXT | who reported |
| reported_sub / reported_name | TEXT | who was reported |

### bans
Suspensions and permanent bans.

| column | type | meaning |
| --- | --- | --- |
| sub | TEXT PRIMARY KEY | banned account |
| kind | TEXT | `suspended` (temporary) or `banned` (permanent) |
| reason | TEXT | human- or auto-written explanation |
| until | TEXT | expiry for suspensions; NULL for permanent |
| created_at | TEXT | |

Automatic action: 3 DISTINCT reporters against the same account within 24h →
`suspended` for 24h. Never an automatic permanent ban — `banned` rows are
written by a human (SQL insert or a future admin tool). A suspended user whose
record expires can sign in again; the expired row is deleted on the next
lookup.

### blocks
Per-user block lists, honored by the matcher (a blocker never matches the
blocked account again).

| column | type | meaning |
| --- | --- | --- |
| owner_sub | TEXT | who blocked |
| blocked_sub | TEXT | whom they blocked |
| at | TEXT | |
| PRIMARY KEY (owner_sub, blocked_sub) | | |

## Derived state (computed from the tables, not stored)

- Reports per reporter in the last hour (rate limit: 5)
- Reports per room (limit: 1 per reporter)
- Distinct reporters against an account in the last 24h (auto-suspension: 3)
- Active suspension lookup: `bans` row with kind `banned`, or `suspended`
  with `until` in the future

## Legacy migration

On first run with an empty database, the server looks for the pre-v0.2.0 JSON
files (`bans.json`, `blocks.json`, `reports.log`) in the server directory and
imports them (skipped bans/blocks/reports counts logged). The JSON files are
left in place; the import only runs against an empty database, so it cannot
double-import. Safe to delete the JSON files after verifying the import.
