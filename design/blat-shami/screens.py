# -*- coding: utf-8 -*-
"""Every real Marhaba screen, in «بلاط شامي», same element order as the Compose sources."""
from kit import *

PERSON = '<svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg>'

# ---------------------------------------------------------------- small pieces
def brand(large=False, tag="مكالمات فيديو مع ناس جدد"):
    d = 56 if large else 40
    face = lambda c: (f'<svg width="{d}" height="{d}" viewBox="0 0 56 56"><circle cx="28" cy="28" r="26" fill="{c}" stroke="currentColor" stroke-width="2.5"/>'
                      f'<circle cx="19" cy="23" r="3" fill="currentColor"/><circle cx="37" cy="23" r="3" fill="currentColor"/>'
                      f'<path d="M18 33a11 11 0 0 0 20 0" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/></svg>')
    dots = ''.join('<i style="width:5px;height:5px;border-radius:50%;background:currentColor;display:block"></i>' for _ in range(4))
    return (f'<div style="display:flex;flex-direction:column;align-items:center;gap:12px;color:var(--ink)">'
            f'<div style="display:flex;align-items:center;gap:8px">{face("var(--accent)")}'
            f'<div style="display:flex;gap:5px">{dots}</div>{face("var(--primary)")}</div>'
            f'<div class="d1" style="font-size:44px;line-height:52px;letter-spacing:1px">مرحبا</div>'
            + (f'<div class="s" style="font-size:13px">{tag}</div>' if tag else '') + '</div>')

def feat(icon, title, body):
    return (f'<div class="row" style="align-items:flex-start;padding:7px 0">'
            f'<div style="width:42px;height:42px;flex:none;border-radius:10px;border:1.5px solid var(--primary);'
            f'background:var(--soft);display:grid;place-items:center;color:var(--primary)">{ic(icon,21)}</div>'
            f'<div class="grow"><div class="card-t" style="font-size:14.5px">{title}</div>'
            f'<div class="s" style="margin-top:1px">{body}</div></div></div>')

def check(label, on=True):
    box = (f'<div style="width:22px;height:22px;flex:none;border-radius:6px;background:var(--primary);'
           f'border:1.5px solid var(--primary-deep);display:grid;place-items:center;color:var(--on-primary)">'
           f'{ic("check",14,2.4)}</div>') if on else (
           f'<div style="width:22px;height:22px;flex:none;border-radius:6px;background:var(--card);'
           f'border:1.5px solid var(--line-2)"></div>')
    return f'<div class="row" style="padding:6px 0">{box}<div class="grow p" style="font-size:13.5px;line-height:20px">{label}</div></div>'

def switch(on=True):
    knob = ('<span style="position:absolute;top:2.5px;inset-inline-start:2.5px;width:19px;height:19px;border-radius:50%;'
            'background:var(--on-primary)"></span>') if on else (
            '<span style="position:absolute;top:2.5px;inset-inline-end:2.5px;width:19px;height:19px;border-radius:50%;'
            'background:var(--card-2)"></span>')
    return (f'<div style="width:46px;height:26px;flex:none;border-radius:999px;position:relative;'
            f'background:{"var(--primary)" if on else "var(--line-2)"};border:1.5px solid '
            f'{"var(--primary-deep)" if on else "var(--line-2)"}">{knob}</div>')

def field(ph, icon=None, area=False, value=None, label=None):
    inner = f'{ic(icon,18) if icon else ""}<span class="{"ph" if not value else ""}">{value or ph}</span>'
    return ((f'<div class="label">{label}</div>' if label else '')
            + f'<div class="field{" area" if area else ""}">{inner}</div>')

def pills(items, on=0):
    return '<div class="chips">' + ''.join(
        f'<span class="chip{" on" if i==on else ""}">{t}</span>' for i, t in enumerate(items)) + '</div>'

def section(t):
    return f'<div class="sect"><i></i><span>{t}</span></div>'

# ---------------------------------------------------------------- 01 splash
def splash():
    return (f'<div class="scr">{statusbar()}'
            f'<div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:26px">'
            f'<div style="position:relative;display:grid;place-items:center">'
            f'<div style="position:absolute;width:220px;height:220px;border-radius:50%;'
            f'background:radial-gradient(circle,rgba(15,125,114,.20),transparent 68%)"></div>'
            f'<div style="position:absolute;width:290px;height:290px;border-radius:50%;border:1.5px dashed var(--soft-line);opacity:.75"></div>'
            f'{brand(large=True)}</div>'
            f'<div style="width:26px;height:26px;border-radius:50%;border:2.5px solid var(--soft-line);'
            f'border-top-color:var(--primary)"></div></div>'
            f'<div class="cap" style="text-align:center;padding-bottom:22px">مرحبا ١.٠ · للبالغين ١٨+</div></div>')

# ---------------------------------------------------------------- 02 consent
def consent():
    body = (f'<div class="body">'
            f'<div class="card framed" style="padding:15px">'
            + feat("cam", "الكاميرا والمايك بس أثناء المكالمة", "ولا نسجّل المكالمات أبداً")
            + '<div class="divider"></div>'
            + feat("shield", "أمان أولاً", "إبلاغ وحظر بأي لحظة، وإشراف على المخالفات")
            + '<div class="divider"></div>'
            + feat("bell", "الإشعارات", "نحتاج إذنها لنخبرك بطلبات الصداقة وقرارات الإشراف")
            + '</div>'
            f'<div class="card"><div class="h3" style="margin-bottom:2px">الموافقات</div>'
            + check("أوافق على شروط الاستخدام")
            + check("أوافق على سياسة الخصوصية")
            + check("ألتزم بإرشادات المجتمع: لا تحرش، لا عري، لا قاصرين، لا احتيال", False)
            + '</div>'
            f'<div class="cap">هذه صياغة أولية للشروط وسياسة الخصوصية، وتحتاج مراجعة قانونية قبل النشر.</div>'
            f'<div style="flex:1"></div>'
            f'<button class="btn pri" style="margin-bottom:16px">متابعة</button></div>')
    return f'<div class="scr">{statusbar()}{appbar("أهلاً بك في مرحبا", "دردشة فيديو عشوائية مع أشخاص جدد. للبالغين فقط (18+).")}{body}</div>'

# ---------------------------------------------------------------- 03 sign in
def signin():
    body = (f'<div class="body" style="gap:16px">'
            f'<div style="display:flex;justify-content:center;padding-top:18px">{brand(large=True, tag="دردشة فيديو عشوائية مع أشخاص جدد")}</div>'
            f'<div class="card framed" style="padding:16px">'
            f'<div class="h2" style="text-align:center">أهلاً بك في مرحبا</div>'
            f'<div class="s" style="text-align:center;margin:4px 0 14px">سجّل دخولك وابدأ مقابلة أشخاص من كل أنحاء العالم</div>'
            f'<button class="btn cream" style="border-color:var(--primary);color:var(--ink);font-weight:700">الدخول بحساب جوجل {ic("google",20)}</button>'
            + check("أؤكد أن عمري 18 سنة أو أكثر")
            + f'<div class="cap" style="text-align:center;margin-top:8px">بالمتابعة أنت توافق على شروط الاستخدام وسياسة الخصوصية</div>'
            f'<div class="divider"></div>'
            f'<div class="row"><span class="s">متصل الآن</span><div style="flex:1"></div>'
            f'<div style="display:flex"><div class="av a40" style="margin-inline-start:-8px;width:28px;height:28px;border-radius:8px"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
            f'<div class="av a40 solid" style="margin-inline-start:-8px;width:28px;height:28px;border-radius:8px"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
            f'<div class="av a40" style="margin-inline-start:-8px;width:28px;height:28px;border-radius:8px;background:var(--accent-soft);border-color:var(--accent);color:var(--accent)"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div></div></div>'
            f'</div>'
            f'<div style="flex:1"></div>'
            f'<div class="cap" style="text-align:center;padding-bottom:14px">مرحبا ١.٠</div></div>')
    return f'<div class="scr">{statusbar()}{body}</div>'

# ---------------------------------------------------------------- 04 onboarding
def onboarding():
    cols = ''
    for label, val in [("اليوم","14"),("الشهر","آذار"),("السنة","1998")]:
        cols += (f'<div style="flex:1"><div class="label">{label}</div>'
                 f'<div class="field" style="justify-content:center;font-family:var(--head);font-size:15px">{val}'
                 f'{ic("chev",15)}</div></div>')
    body = (f'<div class="body">'
            f'<div class="cap" style="font-size:12px">خطوة ٢ من ٥: تاريخ ميلادك</div>'
            f'<div class="card framed">'
            f'<div class="h2">تاريخ ميلادك</div>'
            f'<div class="s" style="margin:4px 0 12px">التطبيق للبالغين فقط (18+). عمرك بيظهر للآخرين، مو تاريخ ميلادك الكامل.</div>'
            f'<div style="display:flex;gap:8px">{cols}</div>'
            f'<div class="badge" style="margin-top:12px">عمرك: 28 سنة</div></div>'
            f'<div class="card" style="padding:12px"><div class="row">'
            f'<div style="width:34px;height:34px;border-radius:8px;background:var(--soft);display:grid;place-items:center;color:var(--primary)">{ic("lock",18)}</div>'
            f'<div class="grow s">تاريخ الميلاد الكامل ما بينعرض لأي شخص. العمر والجنس بس.</div></div></div>'
            f'<div style="flex:1"></div>'
            f'<div class="btn-row" style="margin-bottom:16px"><button class="btn ghost">رجوع</button><button class="btn pri">متابعة</button></div></div>')
    return f'<div class="scr">{statusbar()}{appbar("معلوماتك الأساسية", "اسمك وصورتك من حساب Google، وتقدر تعدلهم.", back=True)}{body}</div>'

# ---------------------------------------------------------------- 05 home
def home(with_nav=True, overlay=""):
    corner = ''.join(
        f'<div class="iconbtn teal" style="border-radius:12px;width:40px;height:40px;position:relative">'
        f'{ic(i,19)}{b}</div>' for i, b in [
            ("bell", '<span class="dotbadge" style="position:absolute;top:-6px;inset-inline-start:-6px">3</span>'),
            ("photo", ''), ("clock", '')])
    inner = (f'<div class="vid" style="position:absolute;inset:0">'
             f'<div class="grid-lines"></div>{sil("78%",".55")}'
             f'<div style="position:absolute;inset:0;background:linear-gradient(180deg,rgba(18,26,23,.55),transparent 34%,transparent 62%,rgba(18,26,23,.72))"></div>'
             f'</div>'
             f'<div style="position:relative;z-index:4;display:flex;flex-direction:column;height:100%">'
             f'{statusbar()}'
             f'<div style="display:flex;align-items:flex-start;justify-content:space-between;padding:8px 14px 0">'
             f'<div class="row" style="gap:8px">'
             f'<div class="av a46" style="border-color:var(--card)"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
             f'<div style="display:inline-flex;align-items:center;gap:5px;height:36px;padding:0 12px;border-radius:10px;'
             f'background:var(--card);border:1.5px solid var(--primary);color:var(--ink);font-family:var(--head);font-size:13px;font-weight:600">'
             f'{ic("star",16)} 25</div>'
             f'<div class="iconbtn" style="background:var(--card);border-color:var(--primary)">{ic("dots",19)}</div></div>'
             f'<div style="display:flex;flex-direction:column;gap:8px">{corner}</div></div>'
             f'<div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:0">'
             f'<div style="position:relative;display:grid;place-items:center">'
             f'<div style="position:absolute;width:190px;height:190px;border-radius:50%;border:1.5px solid rgba(255,253,247,.28)"></div>'
             f'<div style="position:absolute;width:160px;height:160px;border-radius:50%;border:1.5px dashed rgba(255,253,247,.35)"></div>'
             f'<div style="width:132px;height:132px;border-radius:50%;background:var(--primary);border:2.5px solid var(--on-primary);'
             f'box-shadow:0 10px 26px rgba(0,0,0,.35);display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;color:var(--on-primary)">'
             f'{ic("play",30)}<span style="font-family:var(--head);font-size:14px;font-weight:700">ابدأ المطابقة</span></div></div></div>'
             f'<div style="display:flex;justify-content:center;padding-bottom:6px">'
             f'<div style="display:inline-flex;align-items:center;gap:7px;height:38px;padding:0 14px;border-radius:10px;'
             f'background:var(--card);border:1.5px solid var(--primary);color:var(--ink);font-size:12.5px;font-weight:700">'
             f'{ic("filter",16)} بدون فلاتر: مع الجميع</div></div>'
             + (nav("home") if with_nav else '') + '</div>' + overlay)
    return f'<div class="scr plain" style="background:var(--video)">{inner}</div>'

# ---------------------------------------------------------------- 06 filters dialog
def filters_dialog():
    rows = ''
    for label, chips, on in [
        ("الجنس", ["الجميع", "ذكور", "إناث"], 0),
        ("المنطقة", ["العالم", "الشرق الأوسط", "أوروبا"], 0),
        ("لغات", ["العربية", "English", "Türkçe"], 0),
    ]:
        rows += (f'<div style="margin-top:12px"><div class="label">{label}</div>{pills(chips, on)}</div>')
    rows += ('<div style="margin-top:12px"><div class="label">خيارات</div>'
             '<div class="card" style="padding:11px;box-shadow:none"><div class="row">'
             '<div class="grow"><div class="card-t" style="font-size:13.5px">من بلدي فقط</div>'
             '<div class="s" style="font-size:11.5px">مطابقة مع أشخاص من نفس الدولة</div></div>'
             + switch(False) + '</div></div></div>')
    dlg = (f'<div class="scrim"><div class="dlg">'
           f'<div class="row" style="margin-bottom:4px"><div class="grow"><h2 style="margin:0">فلاتر المطابقة</h2>'
           f'<div class="s" style="font-size:11.5px">بتنحفظ وتنطبق على كل بحث</div></div>'
           f'<div class="iconbtn sm">{ic("close",16)}</div></div>'
           f'{rows}'
           f'<div class="acts"><button class="btn ghost">إعادة</button><button class="btn pri">تم</button></div>'
           f'</div></div>')
    return home(with_nav=True, overlay=dlg)

# ---------------------------------------------------------------- 07 searching
def searching():
    rings = ('<svg viewBox="0 0 300 250" style="position:absolute;inset:0;width:100%;height:100%">'
             '<g fill="none" stroke="var(--line-2)" stroke-width="1.5">'
             '<circle cx="150" cy="125" r="104"/><circle cx="150" cy="125" r="76"/>'
             '<circle cx="150" cy="125" r="50" stroke-dasharray="9 11"/></g>'
             '<path d="M150 21a104 104 0 0 1 73 30" fill="none" stroke="var(--primary)" stroke-width="4" stroke-linecap="round"/></svg>')
    faces = ''
    for x, y, c in [(36, 52, "var(--accent)"), (232, 96, "var(--primary)"), (62, 182, "var(--danger)"), (218, 190, "var(--accent)")]:
        faces += (f'<div style="position:absolute;left:{x}px;top:{y}px;width:40px;height:40px;border-radius:10px;'
                  f'background:var(--card);border:1.5px solid {c};display:grid;place-items:center;color:{c}">{ic("user",20)}</div>')
    body = (f'<div class="body">'
            f'<div class="card framed" style="padding:0;overflow:hidden">'
            f'<div style="position:relative;height:250px;background:var(--soft)">{rings}'
            f'<div style="position:absolute;left:50%;top:125px;transform:translate(-50%,-50%);width:118px;height:118px;border-radius:50%;'
            f'background:var(--primary);border:2.5px solid var(--on-primary);box-shadow:0 8px 20px rgba(15,125,114,.35);'
            f'padding:4px"><div class="av" style="width:100%;height:100%;border-radius:50%;background:var(--card);color:var(--primary);font-size:34px"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div></div>'
            f'{faces}</div>'
            f'<div style="padding:14px"><div class="h2" style="text-align:center">نبحث لك عن شريك مناسب</div>'
            f'<div class="s" style="text-align:center;margin-top:3px">أول ما نلاقي شخص، المكالمة بتبلش لحالها</div>'
            f'<div style="display:flex;justify-content:center;margin-top:10px">'
            f'<span class="badge" style="border-color:var(--soft-line);background:var(--soft);color:var(--primary);font-size:11.5px">'
            f'<i style="width:6px;height:6px;border-radius:50%;background:#2FA36B;display:inline-block;margin-inline-end:5px"></i>0:42</span>'
            f'</div></div></div>'
            f'<div class="card" style="padding:12px"><div class="row">'
            f'<span class="card-t" style="font-size:13px">فلاتر البحث</span>'
            f'<span class="s grow" style="font-size:11.5px">بدون فلاتر: مع الجميع</span>'
            f'<span class="badge quiet">تعديل</span></div></div>'
            f'<div style="flex:1"></div>'
            f'<button class="btn danger" style="margin-bottom:6px">إلغاء البحث</button>'
            f'<div class="cap" style="text-align:center;padding-bottom:12px">✦ ابتسم، أول ثانيتين تحدد الانطباع.</div>'
            f'</div>')
    return f'<div class="scr">{statusbar()}{appbar("ندور على شخص جديد…", back=True)}{body}</div>'

# ---------------------------------------------------------------- 08 call
def call():
    side = lambda icon, label, tint, badge='': (
        f'<div style="display:flex;flex-direction:column;align-items:center;gap:4px">'
        f'<div style="width:46px;height:46px;border-radius:12px;background:var(--chrome);border:1.5px solid rgba(255,253,247,.28);'
        f'display:grid;place-items:center;color:{tint};position:relative">{ic(icon,21)}{badge}</div>'
        f'<span style="font-size:9.5px;color:rgba(255,253,247,.85);font-weight:700">{label}</span></div>')
    ctrl = lambda icon, label, bg, fg: (
        f'<div style="display:flex;flex-direction:column;align-items:center;gap:4px">'
        f'<div style="width:44px;height:44px;border-radius:12px;background:{bg};display:grid;place-items:center;color:{fg}">{ic(icon,21)}</div>'
        f'<span style="font-size:9.5px;color:rgba(255,253,247,.85);font-weight:700">{label}</span></div>')
    inner = (f'<div class="vid" style="position:absolute;inset:0"><div class="grid-lines"></div>{sil("86%",".6")}'
             f'<div style="position:absolute;inset:0;background:linear-gradient(180deg,rgba(12,20,17,.62),transparent 30%,transparent 60%,rgba(12,20,17,.82))"></div></div>'
             f'<div style="position:relative;z-index:4;display:flex;flex-direction:column;height:100%">{statusbar()}'
             # top row
             f'<div style="display:flex;align-items:center;justify-content:space-between;padding:6px 14px 0">'
             f'<div class="row" style="min-width:0;flex:1;overflow:hidden"><div class="av a40" style="flex:none;border-color:rgba(255,253,247,.75);background:rgba(255,253,247,.16);color:#FFFDF7"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
             f'<div><div style="font-family:var(--head);font-size:13.5px;font-weight:600;color:#FFFDF7;text-shadow:0 1px 4px rgba(0,0,0,.7)">سارة · 24 سنة · ♀ · 🇹🇷</div>'
             f'<div style="font-size:10.5px;color:var(--primary);font-weight:700">الملف الشخصي ‹</div></div></div>'
             f'<div style="display:inline-flex;align-items:center;gap:6px;height:30px;padding:0 10px;border-radius:8px;'
             f'background:var(--chrome);border:1.5px solid rgba(255,253,247,.28)">'
             f'<i style="width:6px;height:6px;border-radius:50%;background:var(--danger);display:block"></i>'
             f'<span class="num" style="font-size:12px;color:var(--accent)">02:14</span></div></div>'
             # self view
             f'<div style="display:flex;justify-content:flex-end;padding:10px 14px 0">'
             f'<div style="width:96px;height:132px;border-radius:14px;overflow:hidden;border:1.5px solid rgba(255,253,247,.45);background:var(--video)">'
             f'<div class="vid" style="width:100%;height:100%">{sil("92%",".5")}</div></div></div>'
             # side buttons
             f'<div style="display:flex;justify-content:space-between;padding:6px 14px 0">'
             f'<div style="display:flex;flex-direction:column;gap:10px">'
             + side("users", "إضافة صديق", "var(--primary)") + side("gift", "هدية", "#FFFDF7") +
             f'</div><div style="display:flex;flex-direction:column;gap:10px">'
             + side("flag", "إبلاغ", "var(--danger)") + side("flip", "قلب", "#FFFDF7") + side("sparkle", "فلاتر", "var(--accent)") +
             f'</div></div>'
             f'<div style="flex:1"></div>'
             # floating chat
             f'<div style="display:flex;flex-direction:column;align-items:flex-start;gap:6px;padding:0 14px 10px">'
             f'<div style="background:var(--chrome);border:1.5px solid rgba(255,253,247,.22);border-radius:10px;padding:7px 11px;'
             f'font-size:12.5px;color:#FFFDF7;max-width:250px">مرحبا! من إسطنبول 🇹🇷</div></div>'
             # control bar
             f'<div style="margin:0 14px 16px;background:var(--chrome);border:1.5px solid rgba(255,253,247,.22);border-radius:14px;'
             f'padding:11px 8px;display:flex;justify-content:space-between">'
             + ctrl("next", "التالي", "var(--accent)", "#FFFDF7")
             + ctrl("cam", "كاميرا", "rgba(255,253,247,.14)", "#FFFDF7")
             + ctrl("mic", "مايك", "rgba(255,253,247,.14)", "#FFFDF7")
             + ctrl("chat", "محادثة", "rgba(255,253,247,.14)", "#FFFDF7")
             + ctrl("close", "خروج", "var(--danger)", "#FFF8F3")
             + f'</div></div>')
    return f'<div class="scr plain" style="background:var(--video)">{inner}</div>'

# ---------------------------------------------------------------- 09 incoming
def incoming():
    body = (f'<div class="body" style="justify-content:center;align-items:center;gap:0">'
            f'<div class="cap" style="font-size:12.5px">مكالمة واردة</div>'
            f'<div class="d2" style="margin-top:8px">سارة</div>'
            f'<div class="s" style="margin-top:4px">صديقك بيتصل فيك</div>'
            f'<div class="av a120" style="margin:26px 0 0"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
            f'<div class="badge" style="margin-top:14px">صديق</div>'
            f'<div style="display:flex;gap:28px;margin-top:44px">'
            f'<div style="display:flex;flex-direction:column;align-items:center;gap:8px">'
            f'<div style="width:68px;height:68px;border-radius:50%;background:var(--danger);border:2px solid rgba(0,0,0,.2);'
            f'display:grid;place-items:center;color:#FFF8F3">{ic("close",28)}</div>'
            f'<span style="font-size:12.5px;font-weight:700">رفض</span></div>'
            f'<div style="display:flex;flex-direction:column;align-items:center;gap:8px">'
            f'<div style="width:68px;height:68px;border-radius:50%;background:var(--primary);border:2px solid var(--primary-deep);'
            f'display:grid;place-items:center;color:var(--on-primary)">{ic("cam",28)}</div>'
            f'<span style="font-size:12.5px;font-weight:700">قبول</span></div></div></div>')
    return f'<div class="scr">{statusbar()}{body}</div>'

# ---------------------------------------------------------------- 10 posts
def postcard(name, initial, meta, caption, likes, comments, liked=False, mine=False):
    return (f'<div class="card framed" style="padding:12px">'
            f'<div class="row"><div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
            f'<div class="grow"><div class="nm">{name}</div><div class="mt">{meta}</div></div>'
            f'<span style="font-size:12px;font-weight:800;color:var(--primary)">{"حذف" if mine else "إضافة"}</span>'
            f'<div style="color:var(--muted);margin-inline-start:6px">{ic("dots",18)}</div></div>'
            f'<div style="margin-top:10px;height:210px;border-radius:10px;overflow:hidden;border:1.5px solid var(--line-2)">'
            f'<div class="vid" style="width:100%;height:100%"><div class="grid-lines"></div>{sil("86%",".35")}</div></div>'
            f'<div class="row" style="margin-top:9px;gap:14px">'
            f'<span style="display:inline-flex;align-items:center;gap:5px;color:{("var(--danger)" if liked else "var(--ink)")};font-size:12.5px;font-weight:700">'
            f'{ic("heartfill" if liked else "heart",18)} {likes}</span>'
            f'<span style="display:inline-flex;align-items:center;gap:5px;font-size:12.5px;font-weight:700">{ic("comment",18)} {comments}</span>'
            f'<div style="flex:1"></div><span class="cap">عرض التعليقات</span></div>'
            f'<div class="p" style="font-size:13.5px;line-height:20px;margin-top:4px">{caption}</div></div>')

def posts():
    body = (f'<div class="body tight">'
            f'<div class="row"><div class="iconbtn teal">{ic("refresh",19)}</div><div style="flex:1"></div>'
            f'<button class="btn pri sm" style="width:auto;padding:0 14px">{ic("plus",17)} صورة جديدة</button></div>'
            + pills(["الكل", "بلدي", "ذكور", "إناث", "دولة"], 0)
            + postcard("سارة", "س", "♀ 🇹🇷 · قبل ٥ د", "قهوة الصبح على البحر 🌊", 24, 6, liked=True)
            + postcard("عمر", "ع", "♂ 🇸🇾 · قبل ساعتين", "غروب حلب اليوم.", 12, 3)
            + '</div>')
    return f'<div class="scr">{statusbar()}{appbar("المنشورات")}{body}{nav("posts", unread=2)}</div>'

# ---------------------------------------------------------------- 11 messages
def chatrow(name, initial, presence, preview, time, unread=0, online=False):
    return (f'<div class="card" style="padding:12px"><div class="row">'
            f'<div class="av a46"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div><div class="grow">'
            f'<div class="nm">{name}</div>'
            f'<div class="pres{" on" if online else ""}"><i></i>{presence}</div>'
            f'<div class="mt" style="font-weight:{"700" if unread else "400"};color:var({"--ink" if unread else "--muted"})">{preview}</div></div>'
            f'<div class="end"><span class="cap">{time}</span>'
            + (f'<span class="dotbadge">{unread}</span>' if unread else '') + '</div></div></div>')

def messages():
    body = (f'<div class="body tight">'
            f'<div class="seg"><div class="si on">الدردشات</div><div class="si">الأصدقاء (<span class="num">2</span>)</div></div>'
            f'<div class="notice">{ic("mail",16)} عندك ٣ رسائل غير مقروءة.</div>'
            + chatrow("سارة", "س", "متصل الآن", "شو أخبارك؟ 😊", "قبل ٢ د", 2, True)
            + chatrow("عمر", "ع", "آخر ظهور قبل ٥ د", "تمام، منشوفك بكرا.", "قبل ٢٠ د", 1)
            + chatrow("ليان", "ل", "آخر ظهور قبل ٣ س", "🎁 هدية", "أمس")
            + '</div>')
    return f'<div class="scr">{statusbar()}{appbar("الرسائل")}{body}{nav("messages", unread=3)}</div>'

# ---------------------------------------------------------------- 12 friends
def friends():
    body = (f'<div class="body tight">'
            f'<div class="card framed" style="padding:13px">'
            f'<div class="row"><div style="width:34px;height:34px;border-radius:9px;background:var(--soft);display:grid;place-items:center;color:var(--primary)">{ic("plus",18)}</div>'
            f'<div class="grow"><div class="card-t" style="font-size:14px">دعوة صديق</div>'
            f'<div class="s" style="font-size:11.5px">مرحبا بيصير أحلى مع صاحب. ابعتله رابط الدعوة.</div></div></div>'
            f'<div class="btn-row" style="margin-top:10px"><button class="btn pri sm">شارك رابط الدعوة</button>'
            f'<button class="btn ghost sm">عندي رمز</button></div></div>'
            f'<div class="seg"><div class="si on">الأصدقاء (<span class="num">6</span>)</div><div class="si">الطلبات (<span class="num">2</span>)</div></div>'
            + section('واردة (<span class="num">2</span>)')
            + f'<div class="card" style="padding:11px"><div class="row"><div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
              f'<div class="grow"><div class="nm">مريم</div><div class="mt">🇯🇴 · بتحب الموسيقى</div></div>'
              f'<div class="iconbtn sm teal">{ic("check",16)}</div><div class="iconbtn sm">{ic("close",15)}</div></div></div>'
            + f'<div class="card" style="padding:11px"><div class="row"><div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
              f'<div class="grow"><div class="nm">يوسف</div><div class="mt">🇱🇧 · مهندس</div></div>'
              f'<div class="iconbtn sm teal">{ic("check",16)}</div><div class="iconbtn sm">{ic("close",15)}</div></div></div>'
            + section('أصدقائي (<span class="num">6</span>)')
            + f'<div class="card" style="padding:11px"><div class="row"><div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
              f'<div class="grow"><div class="row" style="gap:7px"><span class="nm">سارة</span><span class="badge gold">صديق</span></div>'
              f'<div class="mt">🇹🇷 · بتحب السفر</div></div>'
              f'<div class="iconbtn sm teal">{ic("mail",16)}</div><div class="iconbtn sm">{ic("close",15)}</div></div></div>'
            + '</div>')
    return f'<div class="scr">{statusbar()}{appbar("الأصدقاء", "أضف أصدقاء من شاشة المكالمة")}{body}{nav("friends", unread=3, requests=2)}</div>'

# ---------------------------------------------------------------- 13 thread
def bubble(text, mine=False, time="21:38", tick="✓✓", translated=None):
    return (f'<div style="display:flex;justify-content:{"flex-end" if mine else "flex-start"}">'
            f'<div style="max-width:280px;display:flex;flex-direction:column;align-items:{("flex-start" if mine else "flex-end")}">'
            f'<div style="background:{("var(--primary)" if mine else "var(--card)")};color:{("var(--on-primary)" if mine else "var(--ink)")};'
            f'border:1.5px solid {("var(--primary-deep)" if mine else "var(--line-2)")};'
            f'border-radius:12px;border-top-{"start" if mine else "end"}-radius:4px;padding:9px 12px;font-size:13.5px;line-height:20px">{text}</div>'
            + (f'<div class="cap" style="margin-top:3px;max-width:250px">{translated}</div>' if translated else '')
            + f'<div class="cap" style="font-size:10px;margin-top:2px;{"color:var(--primary)" if tick=="✓✓" else ""}">{time} {tick if mine else ""}</div>'
            f'</div></div>')

def thread():
    body = (f'<div class="body" style="padding-top:0">'
            f'<div class="row" style="padding:2px 0 6px"><div class="back">{ic("arrow",19)}</div>'
            f'<div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div><div class="grow"><div class="nm">سارة</div>'
            f'<div class="pres on"><i></i>متصل الآن</div></div>'
            f'<div class="iconbtn sm teal">{ic("cam",17)}</div><div class="iconbtn sm">{ic("translate",17)}</div></div>'
            f'<div style="flex:1;display:flex;flex-direction:column;gap:7px;justify-content:flex-end">'
            f'<div style="display:flex;justify-content:center"><span class="badge quiet">اليوم</span></div>'
            + bubble("مرحبا سارة 👋 كيفك؟", mine=True)
            + bubble("أهلين! تمام، إنت كيفك؟")
            + bubble("من وين إنت؟", mine=True, time="21:40", tick="✓")
            + bubble("من إسطنبول 🇹🇷", translated="From Istanbul 🇹🇷")
            + bubble("أنا من حلب، صار سنتين بإسطنبول 🙂", mine=True, time="21:41", tick="✓✓")
            + bubble("حلو كتير! شو بتشتغل؟")
            + bubble("مهندس برمجيات. وإنتي؟", mine=True, time="21:42", tick="✓")
            + '</div>'
            f'<div class="row" style="padding:10px 0 14px;gap:7px">'
            f'<div class="iconbtn teal" style="width:44px;height:44px;border-radius:12px">{ic("plus",20)}</div>'
            f'<div class="field" style="flex:1;border-radius:12px"><span class="ph">اكتب رسالة</span></div>'
            f'<div style="width:46px;height:46px;flex:none;border-radius:12px;background:var(--primary);border:1.5px solid var(--primary-deep);'
            f'display:grid;place-items:center;color:var(--on-primary)">{ic("send",19)}</div></div>'
            f'</div>')
    return f'<div class="scr">{statusbar()}{body}</div>'

# ---------------------------------------------------------------- 14 profile
def profile():
    grid = ''.join(
        '<div style="height:104px;border-radius:9px;overflow:hidden;border:1.5px solid var(--line-2);position:relative">'
        '<div class="vid" style="width:100%;height:100%">' + sil("80%", ".3") + '</div>'
        '<div style="position:absolute;bottom:4px;inset-inline-start:5px;display:inline-flex;align-items:center;gap:3px;'
        'color:#FFFDF7;font-size:10px;font-weight:800">' + ic("heartfill",11) + f' {8+i}</div></div>' for i in range(6))
    body = (f'<div class="body">'
            f'<div class="card framed" style="padding:16px;display:flex;flex-direction:column;align-items:center">'
            f'<div class="av a96"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
            f'<div class="d2" style="margin-top:10px;font-size:22px">أحمد حلاق</div>'
            f'<div style="display:flex;gap:6px;margin-top:8px"><span class="badge">🇹🇷 تركيا</span>'
            f'<span class="badge gold">♂</span><span class="badge quiet">29 سنة</span></div>'
            f'<div class="s" style="text-align:center;margin-top:9px;font-size:12.5px">مهندس، بحب القهوة والسفر والتصوير.</div></div>'
            f'<div style="display:flex;gap:10px">'
            f'<div class="card" style="flex:1;padding:11px;text-align:center"><div class="d2 num" style="font-size:20px">12</div><div class="cap">منشور</div></div>'
            f'<div class="card" style="flex:1;padding:11px;text-align:center"><div class="d2 num" style="font-size:20px">6</div><div class="cap">أصدقاء</div></div></div>'
            f'<div class="btn-row"><button class="btn pri sm">تعديل الملف</button><button class="btn cream sm">الإعدادات</button></div>'
            f'<div class="row" style="margin-top:2px"><span class="h3 grow">منشوراتي وصوري</span>'
            f'<span class="chip quiet" style="height:30px">تحديث</span></div>'
            f'<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px">{grid}</div>'
            f'</div>')
    return f'<div class="scr">{statusbar()}{appbar("ملفي الشخصي")}{body}{nav("profile", unread=3)}</div>'

# ---------------------------------------------------------------- 15 edit profile
def editprofile():
    body = (f'<div class="body">'
            + field("الاسم", "user", value="أحمد حلاق", label="الاسم")
            + f'<div><div class="label">نبذة</div><div class="field area">مهندس، بحب القهوة والسفر والتصوير.</div></div>'
            + f'<div><div class="label">اهتماماتك</div>' + pills(["موسيقى", "سفر", "رياضة", "أفلام", "طبخ"], 1) + '</div>'
            + f'<div><div class="label">جنسك</div><div class="seg"><div class="si on">ذكر</div><div class="si">أنثى</div><div class="si">إخفاء</div></div></div>'
            + f'<div class="card" style="padding:12px"><div class="row"><div class="grow">'
              f'<div class="card-t" style="font-size:13.5px">أظهر جنسي للآخرين</div>'
              f'<div class="s" style="font-size:11.5px">إذا أطفيتها ما بيشوفها أحد بملفك</div></div>' + switch(True) + '</div></div>'
            + f'<div style="flex:1"></div>'
            + f'<button class="btn pri" style="margin-bottom:8px">حفظ التعديلات</button>'
            + f'<div class="btn-row" style="margin-bottom:14px"><button class="btn ghost sm">تسجيل الخروج</button>'
              f'<button class="btn ghost sm" style="border-color:var(--danger);color:var(--danger)">حذف حسابي</button></div>'
            + f'</div>')
    return f'<div class="scr">{statusbar()}{appbar("تعديل الملف", back=True)}{body}</div>'

# ---------------------------------------------------------------- 16 settings
def settings():
    def cardrow(title, body, right):
        return (f'<div class="card" style="padding:13px"><div class="row"><div class="grow">'
                f'<div class="card-t" style="font-size:14px">{title}</div>'
                f'<div class="s" style="font-size:11.5px;margin-top:2px">{body}</div></div>{right}</div></div>')
    body = (f'<div class="body tight">'
            + cardrow("الإشعارات", "بتوصلك إشعارات عند وجود شي جديد. النص على شاشة القفل عام بلا تفاصيل.", switch(True))
            + f'<div class="card" style="padding:13px"><div class="card-t" style="font-size:14px">الترجمة</div>'
              f'<div class="s" style="font-size:11.5px;margin-top:3px">الترجمة بتصير على جهازك بالكامل، والنص ما بيطلع منه. أول مرة بتستخدم لغة، بينزل نموذجها على الواي فاي بس، وبعدها بيشتغل بلا إنترنت.</div>'
              f'<div class="cap" style="margin-top:5px">الترجمة بواسطة Google ML Kit.</div></div>'
            + f'<div class="card" style="padding:13px;border-color:var(--danger);background:var(--danger-soft)">'
              f'<div class="row"><div style="width:34px;height:34px;flex:none;border-radius:9px;background:var(--card);border:1.5px solid var(--danger);'
              f'display:grid;place-items:center;color:var(--danger)">{ic("warn",18)}</div>'
              f'<div class="grow"><div class="card-t" style="font-size:14px;color:var(--danger)">حسابك موقوف</div>'
              f'<div class="s" style="font-size:11.5px;margin-top:2px;color:var(--ink-2)">إيقاف مؤقت حتى 2027-01-07. بتقدر تقدّم اعتراض واحد.</div></div></div>'
              f'<button class="btn ghost sm" style="margin-top:9px;border-color:var(--danger);color:var(--danger)">الاعتراض على القرار</button></div>'
            + f'<div class="card" style="padding:13px"><div class="row"><div class="grow">'
              f'<div class="card-t" style="font-size:14px">قائمة الحظر</div>'
              f'<div class="s" style="font-size:11.5px;margin-top:2px">الأشخاص اللي حظرتهم ما بيشوفوا منشوراتك وما بيقدروا يراسلوك.</div></div>'
              f'<span class="badge quiet num">2</span></div>'
              f'<div class="divider"></div>'
              f'<div class="row" style="padding:3px 0"><div class="av a40">{PERSON}</div>'
              f'<div class="grow"><div class="nm" style="font-size:13.5px">مريم</div><div class="mt">🇯🇴 · محظورة</div></div>'
              f'<span class="chip quiet" style="height:28px">إلغاء الحظر</span></div>'
              f'<div class="row" style="padding:3px 0"><div class="av a40">{PERSON}</div>'
              f'<div class="grow"><div class="nm" style="font-size:13.5px">كريم</div><div class="mt">🇪🇬 · محظور</div></div>'
              f'<span class="chip quiet" style="height:28px">إلغاء الحظر</span></div></div>'
            + cardrow("حسابك", "تعديل الملف الشخصي، تسجيل الخروج، أو حذف الحساب.", '<span class="chip quiet">فتح</span>')
            + f'<div class="card" style="padding:13px"><div class="row"><div class="grow">'
              f'<div class="card-t" style="font-size:14px">الخصوصية والبيانات</div>'
              f'<div class="s" style="font-size:11.5px;margin-top:2px">إعدادات الخصوصية، تنزيل بياناتك، وحذف الحساب.</div></div>'
              f'<span class="chip quiet">فتح</span></div></div>'
            + f'<div style="flex:1"></div><div class="cap" style="text-align:center;padding-bottom:12px">مرحبا ١.٠</div></div>')
    return f'<div class="scr">{statusbar()}{appbar("الإعدادات", back=True)}{body}</div>'

# ---------------------------------------------------------------- 17 notices
def notices():
    def row(icon, tint, title, body, time, unread):
        return (f'<div class="card" style="padding:12px"><div class="row">'
                f'<div style="width:38px;height:38px;flex:none;border-radius:10px;background:var(--soft);border:1.5px solid {tint};'
                f'display:grid;place-items:center;color:{tint}">{ic(icon,18)}</div>'
                f'<div class="grow"><div class="row" style="gap:6px">'
                + (f'<i style="width:7px;height:7px;border-radius:50%;background:var(--danger);display:block"></i>' if unread else '')
                + f'<span class="nm">{title}</span></div>'
                f'<div class="mt" style="white-space:normal">{body}</div>'
                f'<div class="cap" style="margin-top:2px">{time}</div></div></div></div>')
    body = (f'<div class="body tight">'
            f'<div class="row"><div style="flex:1"><div class="seg"><div class="si on">التطبيق</div><div class="si">النظام</div></div></div>'
            f'<span style="font-size:11.5px;font-weight:800;color:var(--primary)">تحديد الكل كمقروء</span></div>'
            + row("plus", "var(--primary)", "طلب صداقة", "وصلك طلب صداقة جديد. افتح تبويب الأصدقاء لقبوله.", "قبل ٥ د", True)
            + row("star", "var(--accent)", "قُبل طلب الصداقة", "صار عندك صديق جديد. افتح الرسائل وابدأ المحادثة.", "قبل ٢٠ د", True)
            + row("heart", "var(--danger)", "إعجاب بمنشورك", "شخص أعجبه منشورك.", "قبل ساعة", False)
            + row("mail", "var(--primary)", "رسالة جديدة", "وصلك رد على رسالتك. افتح المحادثات لتقرأها.", "أمس", False)
            + f'<div class="card" style="padding:12px;border-color:var(--danger)"><div class="row">'
              f'<div style="width:38px;height:38px;flex:none;border-radius:10px;background:var(--danger-soft);border:1.5px solid var(--danger);'
              f'display:grid;place-items:center;color:var(--danger)">{ic("warn",18)}</div>'
              f'<div class="grow"><div class="nm">تنبيه على حسابك</div>'
              f'<div class="mt" style="white-space:normal">في إجراء على حسابك. افتح النظام لمعرفة التفاصيل.</div>'
              f'<button class="btn ghost sm" style="margin-top:8px;border-color:var(--danger);color:var(--danger);height:34px;font-size:12.5px">الاعتراض على القرار</button></div></div></div>'
            + '</div>')
    return f'<div class="scr">{statusbar()}{appbar("الإشعارات", back=True)}{body}</div>'

# ---------------------------------------------------------------- 18 coins
def coins():
    body = (f'<div class="body tight">'
            f'<div class="card framed" style="padding:16px;display:flex;flex-direction:column;align-items:center">'
            f'<div style="width:58px;height:58px;border-radius:14px;background:var(--accent-soft);border:1.5px solid var(--accent);'
            f'display:grid;place-items:center;color:var(--accent)">{ic("star",26)}</div>'
            f'<div class="d1 num" style="color:var(--accent);margin-top:6px;font-size:32px">25</div>'
            f'<div class="s">رصيدك الحالي</div></div>'
            f'<div class="card"><div class="card-t">مكافأة يومية</div>'
            f'<div class="s" style="margin-top:3px">اجمع 25 عملة مجاناً كل يوم واستخدمها بإرسال الهدايا أثناء المكالمة.</div>'
            f'<button class="btn pri sm" style="margin-top:10px">اجمع 25 عملة</button></div>'
            f'<div class="card"><div class="card-t">أسعار الهدايا</div>'
            f'<div style="display:flex;justify-content:space-between;margin-top:10px;text-align:center">'
            + ''.join(f'<div><div style="font-size:24px">{e}</div><div style="font-family:var(--head);font-size:11px;color:var(--accent);font-weight:700">{p}</div></div>'
                      for e, p in [("🌹","5"),("🎁","10"),("🧸","15"),("💎","25")])
            + f'</div></div>'
            f'<div class="card" style="padding:13px"><div class="card-t" style="font-size:14px">الشراء غير متوفر</div>'
            f'<div class="s" style="font-size:11.5px;margin-top:2px">مرحبا تطبيق مجاني بالكامل: لا توجد مشتريات ولا اشتراكات. العملات تنحصل فقط من المكافأة اليومية.</div></div>'
            f'</div>')
    return f'<div class="scr">{statusbar()}{appbar("العملات", back=True)}{body}</div>'

# ---------------------------------------------------------------- 19 history
def history():
    rows = ''
    for n, i, meta, t in [("سارة","س","24 سنة ♀ 🇹🇷","قبل ١٠ د · 3:42"),
                          ("عمر","ع","27 سنة ♂ 🇸🇾","أمس · 1:05"),
                          ("ليان","ل","22 سنة ♀ 🇯🇴","أمس · 0:48"),
                          ("كريم","ك","30 سنة ♂ 🇪🇬","قبل ٣ أيام · 6:12")]:
        rows += (f'<div class="card" style="padding:12px"><div class="row"><div class="av a40"><svg class="pg" viewBox="0 0 24 24"><circle cx="12" cy="9.2" r="3.7" fill="currentColor"/><path d="M4.4 21c0-4.1 3.4-6.8 7.6-6.8s7.6 2.7 7.6 6.8z" fill="currentColor"/></svg></div>'
                 f'<div class="grow"><div class="nm">{n}، {meta}</div><div class="mt">{t}</div></div>'
                 f'<span class="chip quiet" style="height:28px">مكالمة</span></div></div>')
    body = f'<div class="body tight">{rows}</div>'
    return f'<div class="scr">{statusbar()}{appbar("سجل المطابقة", back=True)}{body}</div>'

# ---------------------------------------------------------------- 20 photo filters
def photofilters():
    body = (f'<div class="body">'
            f'<div class="s">جرّب الفلتر على كاميرتك هنا. الفلتر المختار بيظهر للطرف الآخر وقت المكالمة.</div>'
            f'<div style="height:290px;border-radius:12px;overflow:hidden;border:1.5px solid var(--primary)">'
            f'<div class="vid" style="width:100%;height:100%">{sil("92%",".55")}'
            f'<div style="position:absolute;top:10px;inset-inline-start:10px;background:var(--chrome);border-radius:8px;'
            f'padding:5px 9px;font-size:11px;color:#FFFDF7;font-weight:700">معاينة مباشرة</div></div></div>'
            + f'<div style="display:flex;gap:7px;flex-wrap:wrap">'
            + ''.join(f'<span class="chip{" on" if i==1 else ""}">{l}</span>' for i, l in enumerate(["بدون","ناعم","مشرق","دافئ","أبيض وأسود"]))
            + '</div>'
            + f'<div class="cap">الفلاتر تشتغل على جهازك وما بتنرفع أي صورة لأي مكان.</div>'
            + f'<div style="flex:1"></div><button class="btn pri" style="margin-bottom:14px">حفظ الفلتر</button></div>')
    return f'<div class="scr">{statusbar()}{appbar("فلاتر الكاميرا", back=True)}{body}</div>'

# ---------------------------------------------------------------- 21 appeal
def appeal():
    body = (f'<div class="body">'
            f'<div class="alertbar">{ic("warn",16)} حسابك مقيّد مؤقتاً — ما بتقدر تبدأ مكالمات.</div>'
            f'<div class="card framed"><div class="card-t">سبب التقييد</div>'
            f'<div class="s" style="margin-top:4px">بلاغات متكررة عن محتوى غير لائق.</div>'
            f'<div class="divider"></div>'
            f'<div class="row"><span class="s">ينتهي</span><div style="flex:1"></div><span class="mono" style="font-size:12.5px">2027-01-07 14:30</span></div></div>'
            + f'<div><div class="label">لماذا تعتقد أن القرار خاطئ؟</div><div class="field area"><span class="ph">اكتب اعتراضك هنا…</span></div></div>'
            + f'<div style="flex:1"></div>'
            + f'<button class="btn pri" style="margin-bottom:8px">إرسال الاعتراض</button>'
            + f'<button class="btn ghost" style="margin-bottom:14px">رجوع</button></div>')
    return f'<div class="scr">{statusbar()}{appbar("حسابك مقيّد", "تقديم اعتراض واحد على القرار")}{body}</div>'

# ---------------------------------------------------------------- 22 states
def states():
    body = (f'<div class="body tight">'
            f'<div class="empty"><div class="ring">{ic("mail",32)}</div>'
            f'<div class="t">لا توجد دردشات بعد</div>'
            f'<div class="b">المراسلة النصية بين الأصدقاء. أضف أصدقاء وابدأ المحادثة من تبويب الأصدقاء.</div>'
            f'<button class="btn pri sm" style="width:auto;padding:0 18px">أصدقائي</button></div>'
            f'<div class="sk"><div class="row"><div class="b" style="width:40px;height:40px;border-radius:9px"></div>'
            f'<div class="grow"><div class="b" style="width:120px;height:12px"></div>'
            f'<div class="b" style="width:70px;height:10px;margin-top:6px"></div></div></div>'
            f'<div class="b" style="height:120px;margin-top:12px;border-radius:9px"></div></div>'
            f'<div class="alertbar">{ic("warn",16)} تعذر تحميل المنشورات — تحقق من الاتصال.</div>'
            f'<div class="notice">{ic("shield",16)} لا تشارك رقمك أو عنوانك مع الغرباء.</div>'
            f'<div style="flex:1"></div>'
            f'<div class="cap" style="text-align:center;padding-bottom:10px">حالات: فاضي · تحميل · تنبيه · أمان</div></div>')
    return f'<div class="scr">{statusbar()}{appbar("الحالات", "نفس المكوّنات بكل الشاشات")}{body}</div>'


# ---------------------------------------------------------------- 23 other person's profile
def otherprofile():
    grid = ''.join(
        '<div style="height:104px;border-radius:9px;overflow:hidden;border:1.5px solid var(--line-2);position:relative">'
        '<div class="vid" style="width:100%;height:100%"></div>'
        '<div style="position:absolute;bottom:4px;inset-inline-start:5px;display:inline-flex;align-items:center;gap:3px;'
        'color:#FFFDF7;font-size:10px;font-weight:800">' + ic("heartfill",11) + f' {5+i}</div></div>' for i in range(9))
    body = (f'<div class="body">'
            f'<div class="card framed" style="padding:16px;display:flex;flex-direction:column;align-items:center">'
            f'<div class="av a96">{PERSON}</div>'
            f'<div class="d2" style="margin-top:10px;font-size:22px">سارة</div>'
            f'<div style="display:flex;gap:6px;margin-top:8px"><span class="badge gold">♀</span>'
            f'<span class="badge quiet">24 سنة</span><span class="badge">🇹🇷 تركيا</span></div>'
            f'<div class="s" style="text-align:center;margin-top:9px;font-size:12.5px">بتحب السفر والقهوة والموسيقى. هون لتتعرف على ناس جدد.</div>'
            f'<div style="display:flex;gap:6px;margin-top:10px;flex-wrap:wrap;justify-content:center">'
            f'<span class="chip quiet" style="height:27px;font-size:11.5px">سفر</span>'
            f'<span class="chip quiet" style="height:27px;font-size:11.5px">موسيقى</span>'
            f'<span class="chip quiet" style="height:27px;font-size:11.5px">قهوة</span></div>'
            f'<div class="cap" style="margin-top:10px">12 منشور · عضو منذ ٣ أشهر</div></div>'
            f'<div class="btn-row"><button class="btn pri sm">{ic("plus",17)} إضافة صديق</button>'
            f'<button class="btn cream sm">{ic("chat",17)} مراسلة</button></div>'
            f'<div class="card" style="padding:13px"><div class="row" style="align-items:flex-start">'
            f'<div style="width:34px;height:34px;flex:none;border-radius:9px;background:var(--soft);border:1.5px solid var(--primary);'
            f'display:grid;place-items:center;color:var(--primary)">{ic("shield",18)}</div>'
            f'<div class="grow"><div class="card-t" style="font-size:14px">الأمان</div>'
            f'<div class="s" style="font-size:11.5px;margin-top:2px">إذا صار شي غير مريح، أبلغنا أو احظر الشخص. الحظر بيمنع المراسلة والمنشورات فوراً.</div></div></div>'
            f'<div class="btn-row" style="margin-top:10px"><button class="btn ghost sm" style="border-color:var(--danger);color:var(--danger)">إبلاغ</button>'
            f'<button class="btn ghost sm">حظر</button></div></div>'
            f'<div class="row" style="margin-top:2px"><span class="h3 grow">منشوراته (<span class="num">12</span>)</span>'
            f'<span class="cap">الأحدث</span></div>'
            f'<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px">{grid}</div>'
            f'</div>')
    return f'<div class="scr">{statusbar()}{appbar("الملف الشخصي", back=True)}{body}</div>'

SCREENS = [
    ("01-splash", splash), ("02-consent", consent), ("03-signin", signin), ("04-onboarding", onboarding),
    ("05-home", home), ("06-filters", filters_dialog), ("07-searching", searching), ("08-call", call),
    ("09-incoming", incoming), ("10-posts", posts), ("11-messages", messages), ("12-friends", friends),
    ("13-thread", thread), ("14-profile", profile), ("15-editprofile", editprofile), ("16-settings", settings),
    ("17-notices", notices), ("18-coins", coins), ("19-history", history), ("20-photofilters", photofilters),
    ("21-appeal", appeal), ("22-states", states), ("23-otherprofile", otherprofile),
]

if __name__ == "__main__":
    for mode in ("light", "dark"):
        for name, fn in SCREENS:
            p = write_screen(mode, name, fn())
            print("wrote", p)
