/**
 * Text content filter. No external service and no cost: a word list plus a few patterns, run on every
 * piece of text a person can publish — a caption, a comment, a chat message, a display name.
 *
 * It is a first line, not a judge. It answers one question — is this text obviously against the rules —
 * and it never stores what it blocked: the audit row keeps the rule and the place, not the words.
 *
 * Arabic is matched after normalisation (harakat, alef/ya/ta-marbuta forms, tatweel, repeated letters),
 * because the same word is written several ways and a filter that only knows one spelling is theatre.
 */

import type { FastifyReply, FastifyRequest } from 'fastify';
import type { Db } from './db.js';
import { fail } from './http.js';

export type FilterContext = 'post' | 'comment' | 'message' | 'name' | 'bio';

export type FilterReason = 'sexual' | 'profanity' | 'hate' | 'link' | 'phone' | 'contact';

export interface FilterHit {
  /** Which rule caught it, for the audit trail. */
  rule: string;
  reason: FilterReason;
}

/** Reasons a person can be told about, in the order the app shows them. */
export const REASON_TEXT: Record<FilterReason, string> = {
  sexual: 'Sexual or explicit wording is not allowed here.',
  profanity: 'Insults and profanity are not allowed here.',
  hate: 'Hateful wording is not allowed here.',
  link: 'Links are not allowed here.',
  phone: 'Phone numbers and contact details are not allowed here.',
  contact: 'Asking to move the conversation off the app is not allowed here.',
};

const AR_DIACRITICS = /[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED]/g;
const TATWEEL = /\u0640/g;
const ZERO_WIDTH = /[\u200B-\u200F\u202A-\u202E\uFEFF]/g;

/** One spelling for matching: no harakat, no tatweel, unified letters, single spaces. */
export function normalize(text: string): string {
  return text
    .toLowerCase()
    .replace(ZERO_WIDTH, '')
    .replace(AR_DIACRITICS, '')
    .replace(TATWEEL, '')
    .replace(/[\u0623\u0625\u0622\u0671]/g, '\u0627')   // أ إ آ ٱ -> ا
    .replace(/\u0649/g, '\u064A')                          // ى -> ي
    .replace(/\u0629/g, '\u0647')                          // ة -> ه
    .replace(/\u0624/g, '\u0648')                          // ؤ -> و
    .replace(/\u0626/g, '\u064A')                          // ئ -> ي
    .replace(/(.)\1{2,}/g, '$1$1')                         // زززز -> زز
    .replace(/[\u2000-\u200A\s]+/g, ' ')
    .trim();
}

/** Words that are never allowed, in the shapes people actually type them. */
const SEXUAL = [
  'سكس', 'سيكس', 'جنس صريح', 'عاري', 'عارية', 'اباحي', 'اباحية', 'شهواني', 'محتوى للكبار',
  'porn', 'porno', 'nude', 'nudes', 'naked', 'sex chat', 'sexting', 'xxx', 'onlyfans', 'horny',
];
/** Heavy insults: blocked everywhere, in a message as much as in a name. */
const PROFANITY = [
  'شرموط', 'شرموطة', 'قحبة', 'قحب', 'عرص', 'منيوك', 'زبي', 'طيز', 'كس ام', 'كس اخت', 'خرا', 'خرائي',
  'يلعن', 'لعن الله', 'ابن الكلب', 'حيوان انت',
  'fuck', 'fucking', 'shit', 'bitch', 'bastard', 'asshole', 'dick', 'pussy', 'slut', 'whore', 'cunt',
  'retard',
];
/**
 * Words that are rude but ordinary in speech: a person may call a bad day "تافه" in a chat. They are
 * held only where a stranger reads them first — a display name and a post caption — not in a message.
 */
const MILD = ['حقير', 'وسخ', 'غبي', 'احمق', 'تافه', 'moron', 'idiot', 'stupid'];
const HATE = [
  'كره اليهود', 'اقتلوا', 'موتوا', 'ارهابي', 'كلب ابن', 'ابن الكلب', 'يهودي قذر', 'مسلم قذر', 'مسيحي قذر',
  'kike', 'nigger', 'faggot', 'tranny', 'chink', 'spic', 'kill all',
];
/** Asking to continue somewhere else, or handing out a way to reach them. */
const CONTACT = [
  'رقمي', 'رقمك', 'واتساب', 'واتس اب', 'وتساب', 'تلغرام', 'تلجرام', 'تليجرام', 'تيليجرام', 'سناب', 'سنابشات',
  'انستغرام', 'انستقرام', 'انستا', 'كلمني على', 'كلميني على', 'تواصل معي على', 'خاصني على', 'ضيفني',
  'whatsapp', 'whats app', 'telegram', 'snapchat', 'snap chat', 'instagram', 'insta', 'kik', 'signal app',
  'text me on', 'call me on', 'dm me',
];

/** URL shapes, including the short ones people use to get around a plain link block. */
const LINK_PATTERNS: RegExp[] = [
  /https?:\/\//i,
  /\bwww\./i,
  /\b[a-z0-9-]+\.(com|net|org|io|me|ly|co|tv|app|xyz|link|site|online|store|shop|info|pro)\b/i,
  /\b(t\.me|wa\.me|snapchat\.com|onlyfans\.com|instagr\.am|bit\.ly|tinyurl\.com|cutt\.ly)\b/i,
  /@[a-z0-9._]{3,}/i,                       // an @handle
];

/**
 * Phone numbers, in Latin or Arabic-Indic digits. Nine digits in a row is a number, not a price:
 * the shortest mobile number in the region is nine digits once the country code is dropped.
 */
const PHONE_PATTERNS: RegExp[] = [
  /(?:\+|00)?\d[\d\s\-().]{7,}\d/,
  /[\u0660-\u0669\u06F0-\u06F9][\u0660-\u0669\u06F0-\u06F9\s\-().]{7,}[\u0660-\u0669\u06F0-\u06F9]/,
];

const ARABIC_DIGITS = /[\u0660-\u0669\u06F0-\u06F9]/g;
const toLatinDigits = (s: string) => s.replace(ARABIC_DIGITS, (d) => String(d.charCodeAt(0) - (d >= '\u06F0' ? 0x06f0 : 0x0660)));

function countDigits(s: string): number {
  return (s.match(/\d/g) ?? []).length;
}

function hasWord(normalized: string, word: string): boolean {
  const w = normalize(word);
  if (!w) return false;
  // Latin words need a boundary so "class" does not hit "ass"; Arabic words are matched as they come,
  // because Arabic glue (و، ب، ال) attaches to the front and a boundary would miss most of them.
  if (/^[a-z ]+$/.test(w)) return new RegExp(`(^|[^a-z])${w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}([^a-z]|$)`, 'i').test(normalized);
  return normalized.includes(w);
}

/**
 * The whole check. Returns the first rule that matched, or null when the text is fine.
 * Name and bio are held to the same rules as a message: they are shown to strangers too.
 */
export function checkText(text: string, context: FilterContext = 'message'): FilterHit | null {
  const raw = text ?? '';
  if (!raw.trim()) return null;
  const n = normalize(raw);
  // Stretching a letter is the oldest trick there is: "شرمووووط". Both spellings are checked, the one
  // with the stretch halved and the one with it removed entirely.
  const flat = n.replace(/(.)\1+/g, '$1');
  const forms = flat === n ? [n] : [n, flat];
  const digits = toLatinDigits(raw);

  for (const w of SEXUAL) if (forms.some((f) => hasWord(f, w))) return { rule: 'sexual:' + w, reason: 'sexual' };
  for (const w of HATE) if (forms.some((f) => hasWord(f, w))) return { rule: 'hate:' + w, reason: 'hate' };
  for (const w of PROFANITY) if (forms.some((f) => hasWord(f, w))) return { rule: 'profanity:' + w, reason: 'profanity' };
  // The mild ones only where the words are a label on a person or a post, not in a conversation.
  if (context === 'name' || context === 'post') {
    for (const w of MILD) if (forms.some((f) => hasWord(f, w))) return { rule: 'profanity:' + w, reason: 'profanity' };
  }
  for (const w of CONTACT) if (forms.some((f) => hasWord(f, w))) return { rule: 'contact:' + w, reason: 'contact' };

  // A link or a number in a name is never legitimate; in a caption it is almost always an advert.
  for (const re of LINK_PATTERNS) if (re.test(raw)) return { rule: 'link', reason: 'link' };
  for (const re of PHONE_PATTERNS) {
    const m = digits.match(re);
    if (m && countDigits(m[0]) >= 9 && countDigits(m[0]) <= 15) return { rule: 'phone', reason: 'phone' };
  }
  return null;
}

/**
 * Runs the filter and, when it blocks, writes the audit row and answers 422 with a reason the app can
 * show. Returns true when the request was answered and the route should stop.
 *
 * The audit row holds the rule and the place, never the text: a moderation log that keeps the words
 * turns into a second copy of the abuse.
 */
export async function blockIfUnsafe(
  db: Db, req: FastifyRequest, reply: FastifyReply, uid: string, text: string, context: FilterContext,
): Promise<boolean> {
  const hit = checkText(text, context);
  if (!hit) return false;
  await db.query(
    'INSERT INTO audit_logs (admin_id, action, target_type, target_id, metadata, ip_address) VALUES (NULL,$1,$2,$3,$4::jsonb,$5)',
    ['content_blocked', 'user', uid, JSON.stringify({ context, rule: hit.rule, reason: hit.reason, length: text.length }),
      /^[0-9a-f.:]+$/i.test(req.ip) ? req.ip : null],
  );
  reply.status(422).send({ ok: false, error: { code: 'content_blocked', message: REASON_TEXT[hit.reason], reason: hit.reason } });
  return true;
}
