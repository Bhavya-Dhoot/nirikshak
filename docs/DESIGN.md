# Design

## Principles
1. Verdict first: the inspector should know PASS or FAIL from across the line.
2. Always show where it ran. The source chip is on every AI result.
3. Offline is a normal state, not an error.
4. One hand, gloves on: large targets, no typing unless something fails.

## Visual language
- Type: Inter (web), default Roboto/Google Sans (Android). Numbers tabular.
- Colours: ink `#0F172A`, surface `#F8FAFC`, pass `#15803D`, fail `#B91C1C`, review `#B45309`, on-device `#047857`, cloud `#1D4ED8`, queued `#B45309`. Dark theme on Android for dim floors.
- Verdict is colour + icon + word (PASS / पास, FAIL / फेल, REVIEW / जाँचें).

## Android screens
| Screen | Content | States |
|---|---|---|
| Join | App name, one line of purpose, "Join demo plant" | loading, error, no network (join needs network once) |
| Model | Status, base model name, download progress, warm-up, "what happens without it" | unavailable, downloadable, downloading, ready |
| Setup | Line, SKU, batch pickers | empty (no SKUs synced) |
| Inspect | Full-screen camera, frame guide, shutter, last verdict pill, offline banner + queue count | camera permission denied |
| Result | Verdict header, source chip + latency, extracted fields, checks list with evidence, actions: Add note, Explain in Hindi, Next pack | running, schema retry, queued second opinion, second opinion arrived (diff) |
| History | Today's inspections, sync state per row | empty |

## Web pages
| Page | Content |
|---|---|
| Join | "Join as supervisor" |
| Feed | Live table/cards, filters, counters (pass, fail, review, queued) |
| Batch | Header with status and hold/release, failure breakdown, timeline, inspections, CAPA panel |
| CAPA | Report sections, evidence links, approve button, source chip |
| Digest | Generate, token estimate vs budget, which path it took and why |
| Ledger | On-device share donut, reasons bar chart, latency per path, offline minutes, bytes to cloud, photos uploaded |
| Routing | Current Remote Config values, refresh, labelled demo override, live routing log tail |

## Microcopy
- Offline banner: "Offline. Inspections continue on this device. 3 cloud jobs waiting."
- No local model: "This device has no on-device model. Using cloud."
- Second opinion: "Critical result. Cloud second opinion queued."
