# «بلاط شامي» — the Marhaba design system

Style 6, approved by Ahmad on 31/12/2026 00:09 («تمام اعتمد هالنمط ٦»). It replaces the previous
skin on every screen. Layouts, hierarchy and element positions are unchanged: this is a skin.

- Tokens: `design/blat-shami/tokens.json`
- Compose: `apps/android/app/src/main/java/com/liqa/app/ui/theme/BlatShami.kt`
- Screen sources (rendered): `design/blat-shami/screens.py` (build) + `system.py` (tokens/CSS) + `kit.py` (icons/shell)
- Fonts: Noto Kufi Arabic (headings) + Almarai (body), both SIL OFL, in `apps/android/app/src/main/res/font/`

## 1. Idea

Damascene tile: cream plaster, teal glaze, terracotta grout line, Kufi lettering. The app is a video
app, so the tile pattern never sits behind a camera feed — it lives on the canvas, at 5–7% opacity,
as an eight-point star lattice (46 px tile). Cards read as glazed tiles: one border, one radius, an
inner hairline frame.

## 2. Colour

| token | light | dark |
| --- | --- | --- |
| bg | `#F7EFE0` cream plaster | `#121A17` night green |
| bg-2 | `#EFE3CC` | `#0D1412` |
| card | `#FFFDF7` glaze | `#1B2622` |
| card-2 | `#F5EAD6` | `#22302B` |
| ink | `#22302B` | `#F2E9D8` |
| ink-2 | `#4A5A53` | `#C6D2CB` |
| muted | `#5F6D65` | `#98A79F` |
| line | `#D8CBB2` | `#2F3D38` |
| line-2 | `#C3B394` | `#3C4C46` |
| primary | `#0C6F66` teal glaze | `#2FA89A` (lightened for contrast) |
| primary-deep | `#0A5A52` | `#1B7268` |
| on-primary | `#FFFDF7` | `#08130F` |
| accent | `#A34B24` terracotta | `#D9764A` |
| accent-soft | `#F6E2D6` | `#3A251C` |
| soft / soft-line | `#E3EFE9` / `#B9D8CE` | `#1F2E29` / `#34524A` |
| danger / danger-soft | `#A33A26` / `#F7DFD8` | `#E36B52` / `#3B211A` |
| video | `#20302B` | `#0B120F` |
| chrome (call panels) | `rgba(24,38,33,.86)` | `rgba(10,17,14,.88)` |

Rules: teal is the only action colour. Terracotta is structure, never a button fill (it marks
section ticks, unselected chip borders, the accent badge). Red is only for destructive actions and
moderation. Text is always `ink` on `card`, `on-primary` on `primary`.

## 3. Type

One scale, two families, nothing else:

| role | family | size/line | weight |
| --- | --- | --- | --- |
| display | Kufi | 30/40 | 700 |
| title | Kufi | 22/32 | 700 |
| section | Kufi | 16/24 | 600 |
| body | Almarai | 15/23 | 400 |
| small | Almarai | 12.5/19 | 400 |
| caption | Almarai | 11/16 | 400 |
| label (buttons) | Kufi | 14–16/22 | 600 |
| number | Almarai | 22–34 | 800 |

Numbers are always Almarai with tabular figures: Noto Kufi's Latin digits have wide side bearings
and read as `1 2` instead of `12`.

## 4. Measure

- radius: 10 (cards, buttons, fields, chips, nav) · 8 (small) · 14 (dialogs) · 6 (badges)
- border: 1.5 everywhere, 2 for emphasis (call chrome, danger cards)
- shadow: one soft shadow (`0 6px 16px rgba(34,48,43,.10)` light, `0 8px 20px rgba(0,0,0,.45)` dark). No hard offset shadows.
- screen padding 18, gap 12 / 8, card padding 14
- button 52 (40 small), field 48, nav 66, minimum touch target 48
- avatar: rounded tile, radius 9 (18 at 96, 22 at 120), 1.5 border + 2.5 inset hairline

## 5. Components

| component | spec |
| --- | --- |
| card | card fill, `line` border, radius 10, inner hairline frame inset 5 |
| primary button | teal fill, `primary-deep` border, radius 10, height 52, `on-primary` label |
| ghost button | transparent, teal border + teal label; danger variant red |
| chip | height 32, radius 8, terracotta border when off, teal fill + `on-primary` when on; `quiet` = line-2 border + muted label |
| segmented tabs | cream track (radius 10, 1.5 border, 5 padding), active segment teal, height 38 |
| badge | height 21, radius 6, teal (or terracotta) tint, 1.5 border |
| field | height 48, radius 8, `line-2` border, `card` fill, muted placeholder |
| nav bar | height 66, radius 12, teal border, five destinations, centre action raised 54 |
| avatar | tile with person glyph or photo, teal border + inner hairline |
| dialog | radius 14, card fill, inner hairline frame inset 6, actions = ghost + primary |
| sheet | top corners 18, 1.5 top border |
| empty state | 86 tile ring + title (Kufi 16) + body (12.5 muted) + optional primary button |
| skeleton | card-shaped blocks in `card-2`, no shimmer gradient |
| notice / alert | 8 radius, `soft` fill + `soft-line` border (info) or `danger-soft` + `danger` (warning) |

## 6. Video and the call

The camera feed keeps its own tokens: `video` behind, a top-down scrim
(`rgba(12,20,17,.62) → transparent → rgba(12,20,17,.82)`), and every floating control is a
`chrome` panel with a 1.5 `rgba(255,253,247,.22–.28)` border and radius 10–14. Buttons on video
keep the same shape and radius as buttons on cream. Teal = next/accept, terracotta = next-match,
red = leave/report. The self-view is a 96×132 tile with a 1.5 white-ish border.

## 7. RTL

Every screen is `dir=rtl`. The back chevron points right, the bottom bar reads profile → messages →
(raised matching) → friends → posts from right to left, chat bubbles put my messages on the left
(the app's own convention in `MerhabaThreadScreen`), and spacing uses logical properties
(`inset-inline-start/end`) so a future LTR build mirrors without a second stylesheet.

## 8. What changed beyond pure styling

1. **Dark variant built from scratch.** The app had one skin (`ألبوم النجوم`, purple canvas). «بلاط شامي» ships light + night as two instances of the same tokens; night is the default when the system is dark.
2. **Digits.** Section titles, counters and timers now set numbers in Almarai. In Kufi they read `1 2`, which looked broken in the tab labels and the post counter.
3. **Avatars** became tiles (radius 9 + inner hairline) instead of cream circles, so they match the card language; the initial is replaced by a person glyph wherever a photo is missing, because `أ` as an initial rendered as a bare stick.
4. **Canvas pattern** is capped at 5.5% light / 6.5% dark and never drawn behind a camera feed. Ahmad's earlier complaint was about busy, unclear backgrounds.
5. **Contrast fixes** where the old skin relied on cream-on-purple: on light, `منشوراتي وصوري` and other canvas headings were hard-coded white; they now use `ink`. Danger text on `danger-soft` uses the darker red for 4.5:1.
6. **New screens from the gaps agent are already tokenised** (see §9): other-user profile, appeal page, the suspended-account card, blocked list with names, and the appeal button inside a sanction notice.
7. **No layout, hierarchy or position changes.** Same headers, same card order, same nav.

## 9. Screens covered

splash · consent · sign-in · onboarding (date of birth) · home/matching · matching filters dialog ·
searching · call · incoming call · posts feed · messages · friends · thread · my profile ·
edit profile · settings (incl. suspended card + blocked list with names) · notices (incl. sanction
row with appeal) · coins · match history · camera filters · appeal · states (empty / loading /
alert / safety) · other-user profile.

Each is rendered in both modes at 412×915 @2x from `design/blat-shami/screens.py`
(`python3 screens.py` → `html/*.html`, then headless Chrome → `png/*.png`).

## 10. Open items

- The other agent's screens land on its own branch. When they do, the mapping is: header card →
  `BlatCard(framed = true)`, badges → `BlatBadge`, action pair → primary + cream button, safety card
  → `BlatCard` with a danger ghost pair, grid tiles → 10 radius + 1.5 `line-2` border. No new tokens
  are needed.
- Not merged, not deployed: branch `design/blat-shami`, live server untouched.

## Contrast pass (AA)

Every text/background pair in both modes was measured; values below were changed so body text is ≥ 4.5:1 and large text/icons ≥ 3:1.

| Token | Light before → after | Dark before → after |
| --- | --- | --- |
| primary | #0F7D72 → #0C6F66 (5.93:1 on card) | #34B3A2 → #2FA89A (5.41:1 on card) |
| primary-deep | — | #1E7F73 → #1B7268 |
| muted | #6C7A72 → #5F6D65 (5.35:1) | #98A79F (6.21:1, unchanged) |
| accent | #C4623A → #A34B24 (5.75:1) | #D9764A (4.93:1, unchanged) |
| danger | #B4452F → #A33A26 (6.47:1 on danger-soft) | #E36B52 (4.58:1 on danger-soft, unchanged) |
| pattern | rgba(12,111,102,.10) | rgba(47,168,154,.13) |

Weakest pair in dark mode: danger on danger-soft = 4.58:1.

## Text on the camera feed

Home shows the user's name over the live camera feed. On-video text uses `#FFFDF7` for the name and `rgba(255,253,247,.80)` for the subtitle with `text-shadow: 0 1px 4px rgba(0,0,0,.6)` so it holds on both a bright and a dark scene. The tile pattern is never drawn over the feed.

## Digits

Noto Kufi Arabic renders Latin digits with wide side bearings ("2 5"). Numerals use the head stack `'Kufi','Almarai','Emoji'` so figures fall back to Almarai ("25"). In Compose: `FontFamily` list with Almarai before the Arabic face for number spans, or `fontFeatureSettings` on the number style.

## Navigation bar

Every destination carries its own glyph above its label: account (person), messages (envelope), the raised middle action (search, on `on-primary`), friends (people), posts (list). The active destination is `primary` and bold; the others are `ink-2`, so the bar reads as one control rather than five words. The unread dot sits on the envelope instead of replacing it.

## On-video tokens in Compose

`BlatPalette.onVideo` (#FFFDF7) and `onVideo2` (the same at 80%) are the CSS `--on-video` / `--on-video-2` pair. They stay cream in light and dark: the call and the home feed put text straight on a camera frame, and a themed `onPrimary` would go dark in dark mode and disappear.
