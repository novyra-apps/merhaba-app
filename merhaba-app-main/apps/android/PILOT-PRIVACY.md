# Liqa private pilot: retention and privacy (proposal, needs owner approval)
Scope: the current one-email private pilot only. No strangers.

What is stored (Supabase Postgres, Europe/eu-west-1, plus a working SQLite copy on the Render host): profile (name, birth date, gender, interests, inferred country/language), avatar and post photos (inside the database, no moderation), friendships, likes, comments, direct messages (readable by the project owner, not end-to-end encrypted), notifications, blocks, reports, bans. Google email is held only in the host's local SQLite and is not copied to Postgres.
Not stored: video/audio (peer-to-peer WebRTC; peers can see each other's IP address). FLAG_SECURE hides screens from screenshots in the app; it does not stop a person recording with another device.

Proposal
- Retention: keep data while the pilot runs. Delete-my-data is implemented (`DELETE /api/me`, tested to survive kill -9 and be gone from Postgres). Per the code (social-store.js deleteAll): it removes the profile, avatar, posts (and their comments/likes), the user's likes and comments, friendships, notifications involving the user, and ALL direct messages the user sent or received (so the other person's copy of that conversation is removed too), and content reports the user filed about posts. It does NOT remove block entries, the live-call `reports` and `bans` tables, or other people's reports about this user. Decision for the owner: deleting a user's own filed post-reports removes safety evidence; I recommend keeping them, but I have not changed the code.
- No automatic expiry or automatic project deletion is promised. End of pilot is a manual owner decision (export, then delete the project).
- Supabase facts (owner docs): Free projects are paused after about 7 days of low activity and can be restored for up to 1 year (https://supabase.com/docs/guides/platform/free-project-pausing). Daily backups are a Pro plan feature; free projects are advised to export their data regularly (https://supabase.com/docs/guides/platform/backups). So there is NO automatic backup on the current plan. Backup plan = manual `pg_dump`/CLI `db dump` export by the owner before anything risky; nobody does this automatically.
- Reports: stored and visible to the owner only. There is no admin screen, no automated review and no promise of action. Auto-hide of posts is off by default (`POST_AUTOHIDE_REPORTERS=0`).
- Open: developer-notices have no admin write API; photo filters interpretation unconfirmed.

## Recommended evidence-retention scope (decision for the owner, code unchanged)
Keep for the pilot: live-call reports, bans, blocks and reports about a user, even after that user deletes their data, so a safety review is possible. Do not keep: profile, photos, posts, DMs, which delete-my-data removes. Open point: post-reports the user filed are currently deleted by delete-my-data; recommended to keep them, needs a one-line code change after approval.

> Note: this is our own draft, never legally reviewed. See docs/LEGAL-NOTE.md.
