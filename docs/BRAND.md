# Nirikshak brand: the inspector's notebook

Style basis: **Sketchnote** (visual notes drawn on dot-grid paper with a black fineliner, a grey marker and one
yellow highlighter), from the brag-scaled style library, adapted for a working product. The story it tells: today
inspectors fall back to a paper clipboard; Nirikshak is that notebook, made smart. Verdicts are **QC rubber stamps**,
a real object on a factory floor, so their meaning never depends on the doodle style.

Product rule over style rule: data must stay legible at a glance, verdicts must read from across a line, every
colour meaning is also carried by an icon and a word, and nothing animates without a reason.

## Design read and dials
- Page kind: operational tool. Web = supervisor console on a Chrome laptop. Android = one-hand inspector app, gloves.
- Vibe: warm, hand-made, trustworthy; a well-kept notebook, not a children's book.
- Dials: Variance 6 / Motion 3 / Density 6 (web tables and ledger may go to 7).

## Palette
| Token | Light (paper) | Dark ("night shift") | Use |
|---|---|---|---|
| `paper` | `#FBF8F1` | `#1F1E1C` | page background |
| `paper-raised` | `#FFFDF8` | `#2A2926` | cards / boxes |
| `dot` | `#D9D3C7` | `#3A3833` | dot grid, 1.3 px dots, 24 px pitch (Android 20 dp) |
| `ink` | `#1C1B19` | `#F2EEE6` | fineliner: text, outlines, icons |
| `ink-soft` | `#55524C` | `#B9B4AA` | secondary text |
| `marker-1/2/3` | `#ECE8DF` / `#D3CEC4` / `#A39E94` | `#34322E` / `#45423D` / `#6A665E` | grey marker: shadows, fills, hover |
| `highlight` | `#FFE14D` (multiply, ~85%) | `#E8C93A` (~55%) | ONE thing per screen that matters |
| `stamp-pass` | `#1E7B3A` | `#4CC27A` | PASS stamp ink |
| `stamp-fail` | `#C0281E` | `#FF6B5E` | FAIL stamp ink |
| `stamp-review` | `#B86A00` | `#F0A23A` | REVIEW stamp ink |
| `src-device` | `#047857` | `#34D399` | inference chip: On-device |
| `src-cloud` | `#1D4ED8` | `#7AA2FF` | inference chip: Cloud |
| `src-nolocal` | `#475569` | `#A3B1C6` | inference chip: Cloud (no local model) |
| `src-queued` | `#B45309` | `#F0A23A` | inference chip: Queued for cloud |
Contrast: body text and stamp inks must meet WCAG AA on their paper. Android defaults to dark ("night shift"); web follows `prefers-color-scheme` with light default.

## Type
- **Hand lettering: Kalam** (Google Fonts, SIL OFL 1.1; Latin + Devanagari). Page titles, banners, section labels, buttons, verdict stamps, chip labels, Hindi secondary labels. Weights 400 / 700.
- **Data: Inter** (tabular numbers) for tables, form fields, extracted values, evidence strings, numbers in the ledger. Devanagari body falls back to Noto Sans Devanagari.
- Never set long paragraphs or table cells in Kalam.

## Marks (the drawing vocabulary)
- **Wobbly box**: hand-drawn rounded rectangle, 1.6–2 px fineliner, corners overshoot 2–4 px, lines never quite close. Deterministic per element (seeded), so it does not "boil" between renders.
- **Marker shadow**: a grey `marker-2` block offset 4 px down-right under raised boxes, with a ragged edge (instead of a drop shadow).
- **Banner**: ribbon banner behind page titles (fineliner outline, folded ends, `marker-1` fill).
- **Highlighter**: a slightly tilted yellow swipe behind the key number or word, multiply blend, ragged ends. Max one per view.
- **Fat arrow**: hand-drawn arrow for flows (device -> queue -> cloud on the Ledger and Routing pages).
- **Numbered circle**: step numbers and counts, circle overlapping past closure.
- **Stamp** (verdicts): double rectangle border, uppercase Kalam 700 word + Hindi, rotated -3 to -6 degrees, ink texture (slightly uneven fill/opacity), stamp-ink colour, icon (check / cross / eye) inside. PASS / पास, FAIL / फेल, REVIEW / जाँचें.
- **Tag** (inference chip): a hand-outlined luggage-tag shape in the source colour, icon (phone / cloud / cloud-off / hourglass) + text computed from data, never hard-coded.
- **Sticky note** (offline banner, tips): pale yellow note, slight rotation, tape strip on top.
- **Doodle icons**: one hand-drawn icon set (magnifier, pack, seal, leaf/veg mark, calendar, phone, cloud, cloud-off, hourglass, sync, check, cross, eye, arrow, camera, flag). Same fineliner weight as boxes.
- Dot grid on the page background only, never under data tables (tables sit on `paper-raised`).

## Logo
A magnifying glass drawn as one fineliner loop with a tick inside the lens and a short pencil-like handle, sitting over the
corner of a small pack outline. Wordmark "Nirikshak" in Kalam 700 with "निरीक्षक" below in Kalam 400. Single colour
`ink`, with a `highlight` swipe behind the tick. Deliver as SVG (web favicon + header) and an Android adaptive icon
(vector foreground on `paper` background).

## Motion (motivated only; respect reduced motion)
- **Draw-on**: stroke-dashoffset reveal of the logo and of a new verdict stamp's border (~350 ms).
- **Stamp thunk**: a verdict arriving scales 1.12 -> 1.0 and settles its rotation (~180 ms, ease-out); this is the one moment of delight.
- **New live row**: a highlighter swipe fades in behind the row and fades out over ~2.5 s (web feed).
- Progress for downloads and AI calls: a pencil line drawn across a track.
- No scroll effects, no parallax, no page transitions, no WebGL, no animation libraries.

## Voice
Short, plain, factual. Notebook asides are allowed sparingly as handwritten notes ("photo stayed on this phone").
English first, Hindi secondary on verdicts and primary buttons. No jokes on failure states.
