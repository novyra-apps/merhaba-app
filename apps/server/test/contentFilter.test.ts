import { describe, expect, it } from 'vitest';
import { checkText, normalize } from '../src/contentFilter.js';

describe('content filter', () => {
  it('lets ordinary Arabic and English through', () => {
    const fine = [
      'قهوة الصبح ☕',
      'مرحبا! كيفك؟',
      'شكلها زاكية، من وين؟',
      'أحب القهوة والمشي بالليل',
      'هلا والله، من إسطنبول 🇹🇷',
      'Good morning, how are you?',
      'I love this photo',
      'شكراً على ٢٠٢٦ سنة حلوة',
      'سعرها 100 ليرة',
      'class assignment done',
    ];
    for (const t of fine) expect(checkText(t, 'comment'), t).toBeNull();
  });

  it('catches the words in both languages', () => {
    expect(checkText('you are a bitch', 'message')?.reason).toBe('profanity');
    expect(checkText('شرموط', 'message')?.reason).toBe('profanity');
    expect(checkText('محتوى إباحي', 'post')?.reason).toBe('sexual');
    expect(checkText('nudes?', 'message')?.reason).toBe('sexual');
  });

  it('sees through the usual spelling tricks', () => {
    // harakat, tatweel, alef forms, repeated letters, zero-width characters
    expect(checkText('شَرْمُوط', 'message')?.reason).toBe('profanity');
    expect(checkText('شرمووووط', 'message')?.reason).toBe('profanity');
    expect(checkText('شـرـمـوط', 'message')?.reason).toBe('profanity');
    expect(checkText('شرمو\u200Bط', 'message')?.reason).toBe('profanity');
    expect(checkText('إباحي', 'post')?.reason).toBe('sexual');
  });

  it('blocks links and numbers', () => {
    expect(checkText('شوف https://x.com/a', 'post')?.reason).toBe('link');
    expect(checkText('www.spam.example', 'post')?.reason).toBe('link');
    expect(checkText('t.me/someone', 'message')?.reason).toBe('link');
    expect(checkText('اتصل بي 0537 300 50 09', 'message')?.reason).toBe('phone');
    expect(checkText('+90 537 300 5009', 'message')?.reason).toBe('phone');
    expect(checkText('٠٥٣٧٣٠٠٥٠٠٩', 'message')?.reason).toBe('phone');
  });

  it('blocks asking to move the conversation elsewhere', () => {
    expect(checkText('كلمني على واتساب', 'message')?.reason).toBe('contact');
    expect(checkText('ضيفني على السناب', 'message')?.reason).toBe('contact');
    expect(checkText('dm me on instagram', 'message')?.reason).toBe('contact');
  });

  it('keeps the mild words out of conversations and on the label', () => {
    // A person may say this to a friend; nobody may wear it as their name.
    expect(checkText('يوم تافه', 'message')).toBeNull();
    expect(checkText('you are stupid', 'message')).toBeNull();
    expect(checkText('تافه', 'name')?.reason).toBe('profanity');
    expect(checkText('غبي', 'post')?.reason).toBe('profanity');
    // The heavy ones are blocked wherever they are written.
    expect(checkText('شرموط', 'message')?.reason).toBe('profanity');
    expect(checkText('fuck you', 'comment')?.reason).toBe('profanity');
  });

  it('holds a name to the same rules', () => {
    expect(checkText('شرموط', 'name')?.reason).toBe('profanity');
    expect(checkText('sara.99', 'name')).toBeNull();
    expect(checkText('سارة', 'name')).toBeNull();
  });

  it('normalises without changing what is said', () => {
    expect(normalize('  أهلاً   وسهلاً  ')).toBe('اهلا وسهلا');
    expect(normalize('مُحَمَّد')).toBe('محمد');
  });

  it('says nothing about an empty message', () => {
    expect(checkText('', 'message')).toBeNull();
    expect(checkText('   ', 'post')).toBeNull();
  });
});
