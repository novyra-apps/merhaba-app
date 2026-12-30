# -*- coding: utf-8 -*-
"""«بلاط شامي» design system for the Marhaba app.

One token set, one component set, rendered on every real screen of the app
(same element order as the Compose sources in apps/android/.../ui).
"""
import os, sys

F = "file:///workspace/design/bs/fonts/"
EMOJI = open("/workspace/design/bs/fonts/emoji_local.css").read().replace("url(emoji", "url(file:///workspace/design/bs/fonts/emoji")
FONTFACE = f"""
@font-face{{font-family:'Kufi';src:url('{F}NotoKufiArabic.ttf');font-weight:100 900;font-display:block}}
@font-face{{font-family:'Almarai';src:url('{F}Almarai-Light.ttf');font-weight:300;font-display:block}}
@font-face{{font-family:'Almarai';src:url('{F}Almarai-Regular.ttf');font-weight:400;font-display:block}}
@font-face{{font-family:'Almarai';src:url('{F}Almarai-Bold.ttf');font-weight:700;font-display:block}}
@font-face{{font-family:'Almarai';src:url('{F}Almarai-ExtraBold.ttf');font-weight:800 900;font-display:block}}
{EMOJI}
"""

# ---------------------------------------------------------------- tokens
# name: (light, dark)
TOKENS = [
    ("bg",          "#F7EFE0", "#121A17"),
    ("bg-2",        "#EFE3CC", "#0D1412"),
    ("card",        "#FFFDF7", "#1B2622"),
    ("card-2",      "#F5EAD6", "#22302B"),
    ("ink",         "#22302B", "#F2E9D8"),
    ("ink-2",       "#4A5A53", "#C6D2CB"),
    ("muted",       "#5F6D65", "#98A79F"),
    ("line",        "#D8CBB2", "#2F3D38"),
    ("line-2",      "#C3B394", "#3C4C46"),
    ("primary",     "#0C6F66", "#2FA89A"),
    ("primary-deep","#0A5A52", "#1B7268"),
    ("on-primary",  "#FFFDF7", "#08130F"),
    ("accent",      "#A34B24", "#D9764A"),
    ("accent-soft", "#F6E2D6", "#3A251C"),
    ("soft",        "#E3EFE9", "#1F2E29"),
    ("soft-line",   "#B9D8CE", "#34524A"),
    ("danger",      "#A33A26", "#E36B52"),
    ("danger-soft", "#F7DFD8", "#3B211A"),
    ("video",       "#20302B", "#0B120F"),
    ("on-video",    "#FFFDF7", "#FFFDF7"),
    ("on-video-2",  "rgba(255,253,247,.80)", "rgba(255,253,247,.80)"),
    ("scrim",       "rgba(34,48,43,.55)", "rgba(4,9,7,.66)"),
    ("chrome",      "rgba(24,38,33,.86)", "rgba(10,17,14,.88)"),
    ("shadow",      "0 6px 16px rgba(34,48,43,.10)", "0 8px 20px rgba(0,0,0,.45)"),
    ("star-ink",    "rgba(12,111,102,.10)", "rgba(47,168,154,.13)"),
]

def vars_css(mode):
    i = 0 if mode == "light" else 1
    out = []
    for name, l, d in TOKENS:
        out.append(f"--{name}:{l if i==0 else d}")
    return ";".join(out)

# eight-point Damascene star lattice, drawn as an SVG data URI
STAR = ("url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='46' height='46' viewBox='0 0 46 46'>"
        "<g fill='none' stroke='%230C6F66' stroke-opacity='0.055' stroke-width='1'>"
        "<rect x='11' y='11' width='24' height='24'/>"
        "<rect x='11' y='11' width='24' height='24' transform='rotate(45 23 23)'/>"
        "<circle cx='23' cy='23' r='3'/></g></svg>\")")
STAR_D = ("url(\"data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' width='46' height='46' viewBox='0 0 46 46'>"
        "<g fill='none' stroke='%232FA89A' stroke-opacity='0.065' stroke-width='1'>"
        "<rect x='11' y='11' width='24' height='24'/>"
        "<rect x='11' y='11' width='24' height='24' transform='rotate(45 23 23)'/>"
        "<circle cx='23' cy='23' r='3'/></g></svg>\")")

BASE = """
*{box-sizing:border-box;margin:0;padding:0;-webkit-font-smoothing:antialiased}
html,body{width:412px;height:915px;overflow:hidden}
html,body{margin:0;padding:0}
body{direction:rtl;font-family:var(--font);font-size:15px;line-height:23px;color:var(--ink);background:var(--bg)}
.scr{position:relative;width:412px;height:915px;display:flex;flex-direction:column;overflow:hidden;
  background-color:var(--bg);background-image:var(--star);background-size:46px 46px;background-position:0 0}
.scr.plain{background-image:none}

/* ---------- status bar ---------- */
.status{height:34px;flex:none;display:flex;align-items:center;justify-content:space-between;padding:0 20px;opacity:.72;
  font-family:var(--font);font-size:11.5px;font-weight:700;letter-spacing:.2px;color:var(--ink);opacity:.9;position:relative;z-index:6}
.status .sig{display:flex;align-items:center;gap:6px}
.status .bars{display:flex;align-items:flex-end;gap:2px;height:10px}
.status .bars i{width:3px;background:currentColor;border-radius:1px;display:block}
.status .batt{width:20px;height:10px;border:1.4px solid currentColor;border-radius:2px;position:relative}
.status .batt:after{content:'';position:absolute;top:1.4px;bottom:1.4px;inset-inline-start:6px;inset-inline-end:1.4px;background:currentColor;border-radius:1px}

/* ---------- app bar ---------- */
.appbar{flex:none;display:flex;align-items:center;gap:10px;padding:6px 18px 12px;position:relative;z-index:5}
.appbar .tt{flex:1;min-width:0}
.appbar h1{font-family:var(--head);font-size:22px;line-height:32px;font-weight:700;letter-spacing:-.2px;color:var(--ink)}
.appbar .sub{font-size:12.5px;line-height:19px;color:var(--muted);margin-top:1px}
.back{width:38px;height:38px;flex:none;border-radius:10px;border:1.5px solid var(--primary);background:var(--card);
  display:grid;place-items:center;color:var(--primary)}
.back svg{width:19px;height:19px}
.appbar .act{width:38px;height:38px;flex:none;border-radius:10px;border:1.5px solid var(--line-2);background:var(--card);
  display:grid;place-items:center;color:var(--ink);position:relative}
.appbar .act svg{width:19px;height:19px}

/* ---------- body ---------- */
.body{flex:1;min-height:0;padding:0 18px;display:flex;flex-direction:column;gap:12px;overflow:hidden;position:relative;z-index:3}
.body.tight{gap:9px}
.scroll{overflow:hidden}

/* ---------- card ---------- */
.card{background:var(--card);border:1.5px solid var(--line);border-radius:10px;box-shadow:var(--shadow);
  padding:14px;position:relative}
.card.framed:after{content:'';position:absolute;inset:5px;border:1px solid var(--star-ink);border-radius:6px;pointer-events:none}
.card.tap{border-color:var(--line-2)}
.card-hd{display:flex;align-items:center;gap:10px}
.card-t{font-family:var(--head);font-size:15.5px;line-height:23px;font-weight:600;color:var(--ink)}
.card-b{font-size:12.5px;line-height:19px;color:var(--muted);margin-top:2px}
.card-b.ink{color:var(--ink-2)}
.divider{height:1px;background:var(--line);margin:10px 0}

/* ---------- type ---------- */
.d1{font-family:var(--head);font-size:30px;line-height:40px;font-weight:700}
.d2{font-family:var(--head);font-size:24px;line-height:34px;font-weight:700}
.h2{font-family:var(--head);font-size:19px;line-height:28px;font-weight:600}
.h3{font-family:var(--head);font-size:16px;line-height:24px;font-weight:600}
.p{font-size:14px;line-height:22px}
.s{font-size:12.5px;line-height:19px;color:var(--muted)}
.cap{font-size:11px;line-height:16px;color:var(--muted)}
.mono{font-family:var(--head);font-variant-numeric:tabular-nums}
.num{font-family:var(--font);font-weight:800;font-variant-numeric:tabular-nums;letter-spacing:0}
.sect{display:flex;align-items:center;gap:8px;margin:2px 0 -2px}
.sect i{width:4px;height:15px;border-radius:1px;background:var(--accent);display:block}
.sect span{font-family:var(--head);font-size:15px;font-weight:600;color:var(--ink)}

/* ---------- buttons ---------- */
.btn{height:52px;border-radius:10px;display:flex;align-items:center;justify-content:center;gap:8px;
  font-family:var(--head);font-size:16px;font-weight:600;border:1.5px solid transparent;width:100%;flex:none}
.btn svg{width:19px;height:19px}
.btn.pri{background:var(--primary);color:var(--on-primary);border-color:var(--primary-deep);
  box-shadow:0 4px 10px rgba(12,111,102,.22), inset 0 1px 0 rgba(255,255,255,.18)}
.btn.ghost{background:transparent;color:var(--primary);border-color:var(--primary)}
.btn.cream{background:var(--card);color:var(--ink);border-color:var(--line-2);box-shadow:var(--shadow)}
.btn.danger{background:var(--danger);color:#FFF8F3;border-color:rgba(0,0,0,.18)}
.btn.sm{height:40px;font-size:14px;border-radius:8px}
.btn.wide{width:100%}
.btn-row{display:flex;gap:10px}
.btn-row .btn,.acts .btn{flex:1;width:auto;min-width:0}
.iconbtn{width:40px;height:40px;flex:none;border-radius:10px;border:1.5px solid var(--line-2);background:var(--card);
  display:grid;place-items:center;color:var(--ink)}
.iconbtn svg{width:19px;height:19px}
.iconbtn.teal{border-color:var(--primary);color:var(--primary)}
.iconbtn.sm{width:34px;height:34px;border-radius:8px}
.iconbtn.sm svg{width:16px;height:16px}

/* ---------- chips + segmented ---------- */
.chips{display:flex;gap:7px;flex-wrap:wrap}
.chip{height:32px;padding:0 12px;border-radius:8px;border:1.5px solid var(--accent);background:var(--card);
  display:inline-flex;align-items:center;gap:5px;font-size:12.5px;font-weight:700;color:var(--ink);white-space:nowrap}
.chip svg{width:14px;height:14px}
.chip.on{background:var(--primary);border-color:var(--primary-deep);color:var(--on-primary)}
.chip.quiet{border-color:var(--line-2);color:var(--muted);font-weight:400}
.seg{display:flex;gap:6px;padding:5px;border:1.5px solid var(--line-2);border-radius:10px;background:var(--card)}
.seg .si{flex:1;height:38px;border-radius:7px;display:grid;place-items:center;font-family:var(--head);
  font-size:13.5px;font-weight:600;color:var(--muted)}
.seg .si.on{background:var(--primary);color:var(--on-primary)}
.badge{display:inline-flex;align-items:center;height:21px;padding:0 8px;border-radius:6px;border:1.5px solid var(--primary);
  background:var(--soft);color:var(--primary);font-size:10.5px;font-weight:800;white-space:nowrap}
.badge.gold{border-color:var(--accent);background:var(--accent-soft);color:var(--accent)}
.badge.quiet{border-color:var(--line-2);background:var(--card-2);color:var(--muted)}
.dotbadge{min-width:19px;height:19px;padding:0 5px;border-radius:999px;background:var(--danger);color:#FFF8F3;
  font-size:10px;font-weight:800;display:grid;place-items:center;border:1.5px solid var(--card)}

/* ---------- avatar (tile) ---------- */
.av{border-radius:9px;border:1.5px solid var(--primary);background:var(--soft);color:var(--primary);
  display:grid;place-items:center;font-family:var(--head);font-weight:700;flex:none;position:relative;overflow:hidden}
.av:after{content:'';position:absolute;inset:2.5px;border:1px solid rgba(12,111,102,.18);border-radius:5px}
.av.a40{width:40px;height:40px;font-size:14px}
.av .pg{width:58%;height:58%;display:block;opacity:.6}
.av.a46{width:46px;height:46px;font-size:15px}
.av.a56{width:56px;height:56px;font-size:18px}
.av.a96{width:96px;height:96px;font-size:30px;border-radius:18px}
.av.a120{width:120px;height:120px;font-size:38px;border-radius:22px}
.av.solid{background:var(--primary);color:var(--on-primary);border-color:var(--primary-deep)}
.av.solid:after{border-color:rgba(255,253,247,.22)}

/* ---------- list rows ---------- */
.row{display:flex;align-items:center;gap:10px;min-width:0}
.row .grow{flex:1;min-width:0}
.row .nm{font-family:var(--head);font-size:14.5px;font-weight:600;color:var(--ink);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.row .mt{font-size:12px;line-height:18px;color:var(--muted);margin-top:1px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.row .end{display:flex;flex-direction:column;align-items:flex-end;gap:4px;flex:none}
.pres{display:inline-flex;align-items:center;gap:5px;font-size:11px;color:var(--muted)}
.pres i{width:6px;height:6px;border-radius:999px;background:var(--muted);display:block}
.pres.on i{background:#2FA36B}
.pres.on{color:#2F8F5F}

/* ---------- input ---------- */
.field{height:48px;border-radius:8px;border:1.5px solid var(--line-2);background:var(--card);display:flex;
  align-items:center;gap:8px;padding:0 12px;font-size:14px;color:var(--ink)}
.field .ph{color:var(--muted)}
.field.area{height:auto;min-height:88px;align-items:flex-start;padding:11px 12px;font-size:13.5px;line-height:21px}
.field svg{width:18px;height:18px;color:var(--muted);flex:none}
.label{font-size:12px;font-weight:700;color:var(--ink-2);margin-bottom:5px}

/* ---------- bottom nav ---------- */
.nav{flex:none;margin:8px 14px 10px;height:66px;border-radius:12px;border:1.5px solid var(--primary);
  background:var(--card);box-shadow:var(--shadow);display:flex;align-items:center;position:relative;z-index:5}
.navi{flex:1;height:100%;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;
  font-family:var(--head);font-size:10px;font-weight:600;color:var(--muted);position:relative}
.navi svg{width:21px;height:21px}
.navi.on{color:var(--primary)}
.navi .top{position:absolute;top:6px;width:5px;height:5px;background:var(--accent);transform:rotate(45deg);opacity:0}
.navi.on .top{opacity:1}
.nav .raise{width:64px;flex:none;display:grid;place-items:center;position:relative}
.nav .raise .k{width:54px;height:54px;border-radius:50%;background:var(--primary);border:1.5px solid var(--primary-deep);
  display:grid;place-items:center;color:var(--on-primary);box-shadow:0 6px 14px rgba(12,111,102,.30);transform:translateY(-9px)}
.nav .raise svg{width:24px;height:24px}

/* ---------- empty / skeleton / notice ---------- */
.empty{display:flex;flex-direction:column;align-items:center;text-align:center;gap:9px;padding:26px 10px}
.empty .ring{width:86px;height:86px;border-radius:22px;border:1.5px solid var(--primary);background:var(--soft);
  display:grid;place-items:center;color:var(--primary);position:relative}
.empty .ring:after{content:'';position:absolute;inset:6px;border:1px solid rgba(12,111,102,.20);border-radius:16px}
.empty .ring svg{width:32px;height:32px}
.empty .t{font-family:var(--head);font-size:16px;font-weight:600;color:var(--ink)}
.empty .b{font-size:12.5px;line-height:19px;color:var(--muted);max-width:250px}
.sk{background:var(--card);border:1.5px solid var(--line);border-radius:10px;padding:14px;box-shadow:var(--shadow)}
.sk .b{background:var(--card-2);border-radius:6px}
.notice{display:flex;align-items:center;gap:8px;border-radius:8px;border:1.5px solid var(--soft-line);
  background:var(--soft);padding:9px 11px;font-size:12px;font-weight:700;color:var(--primary)}
.notice svg{width:16px;height:16px;flex:none}
.alertbar{display:flex;align-items:center;gap:8px;border-radius:8px;border:1.5px solid var(--danger);
  background:var(--danger-soft);padding:9px 11px;font-size:12px;font-weight:700;color:var(--danger)}
.alertbar svg{width:16px;height:16px;flex:none}

/* ---------- dialog / sheet ---------- */
.scrim{position:absolute;inset:0;background:var(--scrim);z-index:20;display:grid;place-items:center;padding:24px}
.dlg{width:100%;background:var(--card);border:1.5px solid var(--line-2);border-radius:14px;box-shadow:0 18px 40px rgba(0,0,0,.28);
  padding:18px;position:relative}
.dlg:after{content:'';position:absolute;inset:6px;border:1px solid var(--star-ink);border-radius:9px;pointer-events:none}
.dlg h2{font-family:var(--head);font-size:17px;line-height:26px;font-weight:700;color:var(--ink);margin-bottom:8px}
.dlg .txt{font-size:13px;line-height:21px;color:var(--ink-2)}
.dlg .acts{display:flex;gap:10px;margin-top:14px}
.dlg .acts .btn{height:44px;font-size:14px}
.sheet{position:absolute;inset-inline:0;bottom:0;z-index:20;background:var(--card);border-top:1.5px solid var(--line-2);
  border-radius:18px 18px 0 0;padding:14px 18px 18px;box-shadow:0 -12px 30px rgba(0,0,0,.18)}
.sheet .grab{width:40px;height:4px;border-radius:2px;background:var(--line-2);margin:0 auto 12px}
.sheet h2{font-family:var(--head);font-size:16px;font-weight:700;margin-bottom:10px}

/* ---------- video surface ---------- */
.vid{position:relative;overflow:hidden;background:
  radial-gradient(120px 90px at 74% 24%, rgba(214,140,96,.42), transparent 72%),
  radial-gradient(150px 120px at 22% 64%, rgba(47,168,154,.26), transparent 72%),
  linear-gradient(165deg,#33463F 0%,#1D2B26 58%,#141F1B 100%)}
.vid .sil{position:absolute;bottom:0;left:50%;transform:translateX(-50%);height:82%;opacity:.5;filter:blur(2px)}
.vid .grid-lines{position:absolute;inset:0;opacity:.35;
  background-image:linear-gradient(rgba(255,255,255,.05) 1px,transparent 1px),linear-gradient(90deg,rgba(255,255,255,.05) 1px,transparent 1px);
  background-size:32px 32px}
"""

def page_css(mode):
    star = STAR if mode == "light" else STAR_D
    return (f":root{{{vars_css(mode)};--star:{star};--r:10px;--font:'Almarai','Emoji',sans-serif;--head:'Kufi','Almarai','Emoji',sans-serif}}"
            + BASE
            + ("" if mode == "light" else """
body{color-scheme:dark}
.btn.pri{box-shadow:0 6px 16px rgba(0,0,0,.35), inset 0 1px 0 rgba(255,255,255,.14)}
.card{box-shadow:0 8px 20px rgba(0,0,0,.35)}
"""))
