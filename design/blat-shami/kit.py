# -*- coding: utf-8 -*-
"""Icon set (24x24, stroke) and shared shell pieces for the «بلاط شامي» screens."""
from system import *

P = {
 "play": '<path d="M8 5.5l10 6.5-10 6.5z" fill="currentColor" stroke="none"/>',
 "bell": '<path d="M18 8.5a6 6 0 0 0-12 0c0 6.5-2.6 8.5-2.6 8.5h17.2S18 15 18 8.5"/><path d="M13.7 20.5a2 2 0 0 1-3.4 0"/>',
 "star": '<path d="M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.9-5.2-2.8-5.2 2.8 1-5.9L3.5 9.7l5.9-.9z"/>',
 "grid": '<rect x="3.6" y="3.6" width="7" height="7" rx="1.6"/><rect x="13.4" y="3.6" width="7" height="7" rx="1.6"/><rect x="3.6" y="13.4" width="7" height="7" rx="1.6"/><rect x="13.4" y="13.4" width="7" height="7" rx="1.6"/>',
 "video": '<rect x="2.6" y="6" width="12.4" height="12" rx="3"/><path d="M15 11l6.4-3.4v8.8L15 13"/>',
 "chat": '<path d="M20.5 12.2c0 4-3.8 7.2-8.5 7.2a10 10 0 0 1-2.6-.3L4.5 21l1.3-3.7A6.8 6.8 0 0 1 3.5 12.2c0-4 3.8-7.2 8.5-7.2s8.5 3.2 8.5 7.2z"/>',
 "user": '<circle cx="12" cy="8.4" r="3.7"/><path d="M4.8 20.4c0-3.7 3.2-6.2 7.2-6.2s7.2 2.5 7.2 6.2"/>',
 "users": '<circle cx="9" cy="8.6" r="3.3"/><path d="M2.8 20c0-3.3 2.8-5.6 6.2-5.6s6.2 2.3 6.2 5.6"/><path d="M16.2 6.1a3.1 3.1 0 0 1 0 6"/><path d="M17.6 14.9c2.2.6 3.6 2.3 3.6 4.4"/>',
 "mail": '<rect x="3" y="5.4" width="18" height="13.2" rx="2.4"/><path d="M4 7.4l8 5.4 8-5.4"/>',
 "cam": '<rect x="2.6" y="6" width="12.4" height="12" rx="3"/><path d="M15 11l6.4-3.4v8.8L15 13"/>',
 "camoff": '<path d="M3 3l18 18"/><path d="M15 10.6V9a3 3 0 0 0-3-3H6.6"/><path d="M2.6 8.4v7.2a3 3 0 0 0 3 3H12a3 3 0 0 0 2.6-1.5"/><path d="M21.4 7.6v8.8L15 13"/>',
 "mic": '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11.5a6.5 6.5 0 0 0 13 0"/><path d="M12 18v3"/>',
 "micoff": '<path d="M3 3l18 18"/><path d="M9 5.6A3 3 0 0 1 15 7v3.4"/><path d="M15 14.2A3 3 0 0 1 9 13V9"/><path d="M5.5 11.5a6.5 6.5 0 0 0 10.2 5.4"/><path d="M18.5 11.5c0 .6-.1 1.2-.3 1.7"/><path d="M12 18v3"/>',
 "next": '<path d="M5 5.5l8.5 6.5L5 18.5z" fill="currentColor" stroke="none"/><path d="M17.5 5v14"/>',
 "close": '<path d="M5.5 5.5l13 13M18.5 5.5l-13 13"/>',
 "flag": '<path d="M5 21V4.2c3.4-1.6 7.2 1.6 10.6 0V14c-3.4 1.6-7.2-1.6-10.6 0"/>',
 "gift": '<rect x="3.2" y="8.6" width="17.6" height="4.2" rx="1.4"/><path d="M4.8 12.8V20h14.4v-7.2"/><path d="M12 8.6V20"/><path d="M12 8.4C9.6 8.4 8 7.4 8 5.9A2 2 0 0 1 11.6 5c.4.9.4 3.4.4 3.4zM12 8.4c2.4 0 4-1 4-2.5A2 2 0 0 0 12.4 5c-.4.9-.4 3.4-.4 3.4z"/>',
 "flip": '<path d="M4 8.5A8 8 0 0 1 18.4 7"/><path d="M20 15.5A8 8 0 0 1 5.6 17"/><path d="M18.6 3.6v3.6H15"/><path d="M5.4 20.4v-3.6H9"/>',
 "sparkle": '<path d="M12 3.4l1.9 5.2 5.2 1.9-5.2 1.9L12 17.6l-1.9-5.2L5 10.5l5.1-1.9z"/><path d="M18.6 15.4l.8 2.2 2.2.8-2.2.8-.8 2.2-.8-2.2-2.2-.8 2.2-.8z"/>',
 "plus": '<path d="M12 5v14M5 12h14"/>',
 "check": '<path d="M4.8 12.6l4.8 4.8L19.2 6.8"/>',
 "refresh": '<path d="M20 11.4A8 8 0 0 0 6.6 6.6L4 9"/><path d="M4 12.6A8 8 0 0 0 17.4 17.4L20 15"/><path d="M4 4.4V9h4.6"/><path d="M20 19.6V15h-4.6"/>',
 "search": '<circle cx="11" cy="11" r="6.4"/><path d="M16 16l4.4 4.4"/>',
 "settings": '<circle cx="12" cy="12" r="3.1"/><path d="M12 2.8v2.6M12 18.6v2.6M4.5 7.4l2.2 1.3M17.3 15.3l2.2 1.3M4.5 16.6l2.2-1.3M17.3 8.7l2.2-1.3"/>',
 "list": '<path d="M8 6.4h12M8 12h12M8 17.6h12"/><circle cx="4.2" cy="6.4" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.2" cy="12" r="1.2" fill="currentColor" stroke="none"/><circle cx="4.2" cy="17.6" r="1.2" fill="currentColor" stroke="none"/>',
 "shield": '<path d="M12 3l7.4 2.8v5.6c0 4.3-3 7.7-7.4 9.6-4.4-1.9-7.4-5.3-7.4-9.6V5.8z"/><path d="M9 12l2.2 2.2 4-4.2"/>',
 "heart": '<path d="M12 20.2s-7.8-4.6-7.8-9.6A4.4 4.4 0 0 1 12 7.6a4.4 4.4 0 0 1 7.8 3c0 5-7.8 9.6-7.8 9.6z"/>',
 "heartfill": '<path d="M12 20.2s-7.8-4.6-7.8-9.6A4.4 4.4 0 0 1 12 7.6a4.4 4.4 0 0 1 7.8 3c0 5-7.8 9.6-7.8 9.6z" fill="currentColor"/>',
 "comment": '<path d="M20.5 11.8c0 3.9-3.8 7-8.5 7a10 10 0 0 1-2.6-.3L4.5 20.6l1.3-3.6a6.6 6.6 0 0 1-2.3-5.2c0-3.9 3.8-7 8.5-7s8.5 3.1 8.5 7z"/>',
 "send": '<path d="M20.6 3.4L10.4 13.6"/><path d="M20.6 3.4l-6.2 17.2-4-6.9-6.9-4z"/>',
 "chev": '<path d="M14.6 5.4L7.4 12l7.2 6.6"/>',
 "dots": '<circle cx="12" cy="5.4" r="1.5" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.5" fill="currentColor" stroke="none"/><circle cx="12" cy="18.6" r="1.5" fill="currentColor" stroke="none"/>',
 "lock": '<rect x="4.6" y="10.4" width="14.8" height="10" rx="2.6"/><path d="M8.2 10.2V7.8a3.8 3.8 0 0 1 7.6 0v2.4"/>',
 "warn": '<path d="M12 4.2l8.4 15H3.6z"/><path d="M12 9.6v4.6"/><circle cx="12" cy="17" r="1.1" fill="currentColor" stroke="none"/>',
 "edit": '<path d="M4.5 19.5l.9-4.2L16.2 4.5a2 2 0 0 1 2.8 0l.5.5a2 2 0 0 1 0 2.8L8.7 18.6z"/><path d="M14.6 6.2l3.2 3.2"/>',
 "photo": '<rect x="3" y="4.6" width="18" height="14.8" rx="2.6"/><circle cx="8.6" cy="9.8" r="1.6"/><path d="M4.2 17.4l4.8-4.6 3.6 3.4 3-2.6 4.2 3.8"/>',
 "filter": '<path d="M4 6.4h16M7 12h10M10 17.6h4"/>',
 "clock": '<circle cx="12" cy="12" r="8.4"/><path d="M12 7.6V12l3.2 2"/>',
 "eye": '<path d="M2.6 12S6 6.4 12 6.4 21.4 12 21.4 12 18 17.6 12 17.6 2.6 12 2.6 12z"/><circle cx="12" cy="12" r="2.6"/>',
 "translate": '<path d="M3.4 6h8M7.4 4v2c0 3.4-2 6.4-4 7.6"/><path d="M5 10.6c1.2 2 3 3.4 5 4"/><path d="M13 20l4-10 4 10"/><path d="M14.6 16.4h4.8"/>',
 "arrow": '<path d="M19 12H5"/><path d="M11 6l-6 6 6 6"/>',
 "google": '',
}

def ic(name, size=20, sw=1.7, cls=""):
    if name == "google":
        return (f'<svg class="{cls}" width="{size}" height="{size}" viewBox="0 0 24 24">'
                '<path fill="#4285F4" d="M21.6 12.2c0-.7-.1-1.4-.2-2H12v3.9h5.4a4.7 4.7 0 0 1-2 3.1v2.6h3.2c1.9-1.7 3-4.3 3-7.6z"/>'
                '<path fill="#34A853" d="M12 22c2.7 0 5-.9 6.6-2.4l-3.2-2.6c-.9.6-2 1-3.4 1a5.9 5.9 0 0 1-5.6-4.1H3.1v2.7A10 10 0 0 0 12 22z"/>'
                '<path fill="#FBBC05" d="M6.4 13.9a6 6 0 0 1 0-3.8V7.4H3.1a10 10 0 0 0 0 9.2z"/>'
                '<path fill="#EA4335" d="M12 6a5.4 5.4 0 0 1 3.8 1.5l2.8-2.8A10 10 0 0 0 3.1 7.4l3.3 2.7A5.9 5.9 0 0 1 12 6z"/></svg>')
    return (f'<svg class="{cls}" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" '
            f'stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">{P[name]}</svg>')

def statusbar():
    bars = '<span class="bars"><i style="height:4px"></i><i style="height:6px"></i><i style="height:8px"></i><i style="height:10px"></i></span>'
    wifi = ('<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round">'
            '<path d="M4 11.4a11 11 0 0 1 16 0"/><path d="M7.6 15a6 6 0 0 1 8.8 0"/><circle cx="12" cy="18.6" r="1.2" fill="currentColor" stroke="none"/></svg>')
    return f'<div class="status"><span>21:40</span><span class="sig">{bars}{wifi}<span class="batt"></span></span></div>'

def appbar(title, sub=None, back=False, actions=None):
    left = f'<div class="back">{ic("arrow",19)}</div>' if back else ''
    subh = f'<div class="sub">{sub}</div>' if sub else ''
    act = ''
    if actions:
        act = ''.join(f'<div class="act">{ic(a,19)}{b}</div>' for a, b in actions)
    return f'<div class="appbar">{left}<div class="tt"><h1>{title}</h1>{subh}</div>{act}</div>'

def nav(active="home", unread=3, requests=0):
    items = [("profile","user","حسابي"),("messages","mail","الرسائل"),None,("friends","users","الأصدقاء"),("posts","grid","المنشورات")]
    out = []
    for it in items:
        if it is None:
            out.append(f'<div class="raise"><div class="k">{ic("search",24)}</div></div>')
            continue
        key, icon, label = it
        on = " on" if key == active else ""
        badge = ''
        if key == "messages" and unread:
            badge = f'<span class="dotbadge" style="position:absolute;top:2px;left:12px;min-width:14px;height:14px;font-size:8.5px;border-width:1.5px">{unread}</span>'
        if key == "friends" and requests:
            badge = f'<span class="dotbadge" style="position:absolute;top:2px;left:12px;min-width:14px;height:14px;font-size:8.5px;border-width:1.5px">{requests}</span>'
        out.append(f'<div class="navi{on}">{badge}<span class="top"></span>{ic(icon,21)}{label}</div>')
    return '<div class="nav">' + ''.join(out) + '</div>'

def sil(h="70%", op=".55"):
    """Camera placeholder: soft bokeh lights and a vignette, no cartoon person."""
    return ('<div style="position:absolute;inset:0;background:'
            'radial-gradient(closest-side at 74% 22%, rgba(226,158,110,.34), transparent 78%),'
            'radial-gradient(closest-side at 24% 62%, rgba(52,179,162,.20), transparent 76%),'
            'radial-gradient(closest-side at 62% 88%, rgba(196,98,58,.18), transparent 74%),'
            'linear-gradient(165deg,#35483F 0%,#1F2D28 56%,#141F1B 100%)"></div>'
            '<div style="position:absolute;inset:0;background:'
            'radial-gradient(circle at 30% 18%, rgba(255,253,247,.10) 0 2px, transparent 3px),'
            'radial-gradient(circle at 68% 34%, rgba(255,253,247,.07) 0 1.5px, transparent 2.5px),'
            'radial-gradient(circle at 46% 74%, rgba(255,253,247,.06) 0 1.5px, transparent 2.5px)"></div>'
            '<div style="position:absolute;inset:0;background:radial-gradient(120% 90% at 50% 40%, transparent 40%, rgba(8,14,11,.55) 100%)"></div>')

def page(mode, name, inner, extra=""):
    return (f'<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><style>'
            f'{FONTFACE}{page_css(mode)}{extra}</style></head><body>{inner}</body></html>')

def write_screen(mode, name, inner, extra=""):
    d = "/workspace/design/bs/html"
    os.makedirs(d, exist_ok=True)
    p = f"{d}/{name}-{mode}.html"
    open(p, "w", encoding="utf-8").write(page(mode, name, inner, extra))
    return p
