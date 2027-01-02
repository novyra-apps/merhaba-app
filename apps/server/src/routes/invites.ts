import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { randomBytes } from 'node:crypto';
import type { Db } from '../db.js';
import { fail, requireUser } from '../http.js';
import { notify } from '../notify.js';
import { publicProfile } from './profile.js';
import { INVITE_BONUS, awardOnce } from '../coinEconomy.js';

const PCOLS = 'id, display_name, bio, country, language, gender, gender_visible, profile_image, birth_year';
/** No 0/O/1/I: the code is read aloud and typed by hand. */
const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const code = () => Array.from(randomBytes(8), (b) => ALPHABET[b % ALPHABET.length]).join('');
const claimBody = z.object({ code: z.string().trim().min(4).max(16) }).strict();
const esc = (s: string) => s.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] as string));

/** Public invite page: what a friend sees after opening the link, before the app is installed. */
function page(inviterName: string, c: string, host: string): string {
  const name = esc(inviterName || 'صديقك');
  return `<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>دعوة إلى مرحبا</title>
<style>body{background:#12071f;color:#fff;font-family:system-ui,-apple-system,"Segoe UI",sans-serif;margin:0;padding:32px 20px;text-align:center}
.card{max-width:420px;margin:0 auto}h1{font-size:24px;margin:18px 0 8px}p{color:#c9bfd8;line-height:1.7}
.code{display:inline-block;margin:14px 0;padding:14px 22px;border-radius:14px;background:linear-gradient(135deg,#7b3ff2,#e0468b);font-size:26px;font-weight:700;letter-spacing:4px}
a.btn{display:block;margin:22px 0 10px;padding:15px;border-radius:14px;background:#7b3ff2;color:#fff;text-decoration:none;font-weight:700}
small{color:#8f84a3;display:block;margin-top:18px;line-height:1.6}</style></head><body><div class="card">
<h1>${name} دعاك إلى مرحبا</h1>
<p>تطبيق دردشة فيديو عشوائية عربي. حمّل التطبيق، سجّل بجوجل، وبعدها أدخل هذا الرمز لتضيف ${name} إلى أصدقائك.</p>
<div class="code">${esc(c)}</div>
<a class="btn" href="https://merhaba-server.onrender.com/app">تحميل التطبيق</a>
<small>الرابط يفتح التطبيق مباشرة إذا كان مثبتاً. إذا ما نزل، اطلب من ${name} يرسل لك ملف التطبيق.</small>
</div></body></html>`;
}

export function inviteRoutes(app: FastifyInstance, db: Db, secret: string) {
  // Create (or reuse) my invite code.
  app.post('/v1/invites', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const mine = (await db.query(
      'SELECT code FROM invites WHERE inviter_id=$1 AND used_by IS NULL ORDER BY created_at DESC LIMIT 1', [uid])).rows[0];
    let c = mine?.code as string | undefined;
    if (!c) {
      for (let i = 0; i < 5 && !c; i++) {
        const candidate = code();
        const taken = (await db.query('SELECT 1 FROM invites WHERE code=$1', [candidate])).rows[0];
        if (!taken) c = candidate;
      }
      if (!c) return fail(reply, 503, 'unavailable', 'could not allocate an invite code');
      await db.query('INSERT INTO invites (code, inviter_id) VALUES ($1,$2)', [c, uid]);
    }
    const host = req.headers.host ?? 'merhaba-server.onrender.com';
    const url = `https://${host}/invite/${c}`;
    const me = (await db.query('SELECT display_name FROM users WHERE id=$1', [uid])).rows[0];
    return { ok: true, data: { code: c, url, text: `${me?.display_name ?? 'صديقك'} دعاك إلى مرحبا. حمّل التطبيق من ${url} وأدخل الرمز ${c} لتضيفه إلى أصدقائك.` } };
  });

  // Claim a code: the two become friends. Both sides acted (the inviter shared, the claimer entered it).
  app.post('/v1/invites/claim', async (req, reply) => {
    const uid = await requireUser(req, reply, db, secret); if (!uid) return;
    const b = claimBody.safeParse(req.body);
    if (!b.success) return fail(reply, 400, 'invalid_request', 'code is required');
    const inv = (await db.query('SELECT code, inviter_id, used_by FROM invites WHERE code=$1', [b.data.code.toUpperCase()])).rows[0];
    if (!inv) return fail(reply, 404, 'not_found', 'Invite code not found');
    // One code, one friend: a shared code that many people could claim would pay a bonus out each time.
    // The person who already used it gets the same answer as before, and the ledger pays nobody twice.
    if (inv.used_by && inv.used_by !== uid) return fail(reply, 409, 'invite_used', 'That invite code was already used');
    const inviter = inv.inviter_id as string;
    if (inviter === uid) return fail(reply, 400, 'invalid_request', 'That is your own code');
    const blocked = (await db.query('SELECT 1 FROM blocks WHERE (blocker_id=$1 AND blocked_user_id=$2) OR (blocker_id=$2 AND blocked_user_id=$1)', [uid, inviter])).rows[0];
    if (blocked) return fail(reply, 403, 'blocked', 'Messaging is not allowed');
    const existing = (await db.query(
      'SELECT status FROM friendships WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1)', [uid, inviter])).rows[0];
    if (!existing) {
      await db.query("INSERT INTO friendships (requester_id, addressee_id, status, responded_at) VALUES ($1,$2,'accepted',now())", [uid, inviter]);
    } else if (existing.status !== 'accepted') {
      await db.query("UPDATE friendships SET status='accepted', responded_at=now() WHERE (requester_id=$1 AND addressee_id=$2) OR (requester_id=$2 AND addressee_id=$1)", [uid, inviter]);
    }
    await db.query('UPDATE invites SET used_by=$1, used_at=now() WHERE code=$2', [uid, inv.code]);
    // Both people acted: one shared the link, the other used it. Both are paid, once per invite.
    const toClaimer = await awardOnce(db, uid, INVITE_BONUS, 'invite_bonus', { inviteCode: inv.code });
    const toInviter = await awardOnce(db, inviter, INVITE_BONUS, 'invite_bonus', { inviteCode: inv.code });
    const me = (await db.query('SELECT display_name FROM users WHERE id=$1', [uid])).rows[0];
    await notify(db, inviter, 'invite_claimed', 'دعوة انقبلت', `${me?.display_name ?? 'شخص'} أضافك عبر رابط الدعوة. أصبحتما صديقين.`);
    const p = (await db.query(`SELECT ${PCOLS} FROM users WHERE id=$1`, [inviter])).rows[0];
    return { ok: true, data: { friend: p ? publicProfile(p) : null, alreadyFriends: !!existing && existing.status === 'accepted',
      coins: { you: toClaimer, inviter: toInviter, perInvite: INVITE_BONUS } } };
  });

  // Public page for the shared link.
  app.get<{ Params: { code: string } }>('/invite/:code', async (req, reply) => {
    const inv = (await db.query(
      'SELECT i.code, u.display_name FROM invites i JOIN users u ON u.id=i.inviter_id WHERE i.code=$1', [req.params.code.toUpperCase()])).rows[0];
    reply.type('text/html; charset=utf-8');
    if (!inv) return reply.status(404).send('<!doctype html><meta charset="utf-8"><p dir="rtl">الرابط غير صالح.</p>');
    return reply.send(page(inv.display_name ?? '', inv.code, req.headers.host ?? 'merhaba-server.onrender.com'));
  });
}
