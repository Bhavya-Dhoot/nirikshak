# Nirikshak - Product Requirements Document

Version 1.0 | #BuildHybridAI 2026 | Platforms: Android (hero), Web/Chrome (supervisor console)

## 1. Summary
Nirikshak is an offline-first QC inspector for small food and FMCG factories. An inspector photographs a pack; on-device Gemini Nano extracts the printed label fields and seal state into JSON; deterministic rules decide PASS / FAIL / NEEDS REVIEW in about a second, with no network. Critical or uncertain results are queued for a cloud second opinion. When failures cluster on a batch, cloud Gemini writes a root-cause and corrective-action (CAPA) report that a supervisor reviews in a Chrome console. Every result shows whether it ran on-device or in the cloud, and the routing policy is tuned live from Remote Config.

**Pitch lines**
- "The QC inspector that keeps working in a dead zone."
- "On-device eyes on every pack, cloud brains on every batch."

## 2. Problem
- Small food plants inspect packs by eye and record on paper, often back-filled at shift end. Label and seal defects are found days later by a distributor or retailer.
- Factory floors are tin-roofed, crowded with machinery and have dead zones. Cloud-only QC tools stall there, and per-seat or per-image pricing does not fit an MSME.
- Scale and harm (present as estimates, with sources in the README):
  - India's Udyam portal: over 7.83 crore registered enterprises (Feb 2026, PIB / Ministry of MSME); about 1.17 crore in manufacturing (MSME Annual Report 2024-25).
  - WHO (2015): each year about 600 million people fall ill and 420,000 die from unsafe food.
  - World Bank paper on India's food-safety system, citing Kristkova et al. (2017): about 100 million foodborne disease cases a year in India, costing up to US$15 billion annually.
  - Cost of poor quality is commonly put at 15-20% of sales revenue (an ASQ rule of thumb, not a survey result).

## 3. Why hybrid is necessary here
| Need | Only on-device can | Only cloud can |
|---|---|---|
| Inspect in a dead zone | Run with no network | - |
| 200+ packs per shift | Zero marginal cost, about 1 s latency | - |
| Label photos are trade-sensitive | Keep photos on the phone | - |
| Recall-level decisions | - | Stronger model for a second opinion |
| Batch root cause over many inspections | - | Long context and reasoning |
| Hindi SOP explanation, regulation lookup | - | Multilingual quality, grounding |

## 4. Users
- **Line inspector (Android).** Mid-range to flagship phone, gloves, poor signal, 200+ packs a shift. Needs: one-hand flow, verdict in seconds, no typing unless something fails.
- **QA supervisor (Chrome laptop).** Reviews deviations, approves CAPA, decides batch hold or release.
- **Plant owner.** Wants zero recalls and a clean audit trail; reads the routing ledger for cost.

## 5. User stories and acceptance criteria
### Inspector (Android)
| ID | Story | Acceptance |
|---|---|---|
| A1 | Join the demo plant without creating an account | Anonymous sign-in; "Join demo plant" with invite code `DEMO-PLANT` creates the member doc as inspector |
| A2 | See whether the on-device model is ready | Model screen shows status (unavailable / downloadable / downloading with % / available), base model name, a Download button, and warm-up state |
| A3 | Pick line, SKU, batch | Three taps maximum; last choice remembered |
| A4 | Photograph a pack and get a verdict | Verdict card within 3 s on-device on a supported phone; shows extracted fields, each rule's pass/fail with evidence, severity, confidence, latency, and the inference-source chip |
| A5 | Keep working offline | In airplane mode A4 still works; card shows "Saved offline"; header shows offline banner and queue count |
| A6 | Log a defect note | Typed note is classified into the defect taxonomy on-device; inspector can override the class |
| A7 | Escalate | CRITICAL or confidence below threshold creates a `secondOpinion` cloud job; card shows "Cloud second opinion queued" then the cloud result with a diff against the on-device result |
| A8 | Understand a failure | "Explain in Hindi" calls cloud and shows a short SOP explanation; disabled with a reason when offline |
| A9 | See history | Today's inspections list with verdict, source chip, sync state |

### Supervisor (Web)
| ID | Story | Acceptance |
|---|---|---|
| W1 | Watch the floor live | Feed updates in real time from Firestore; filters by line, SKU, verdict |
| W2 | Review a batch | Batch page: pass rate, failures by defect class, timeline, inspections table |
| W3 | Get a CAPA report | Auto-generated when `failCount >= capa_trigger_fail_count`; also a "Generate CAPA" button; shows root causes with linked evidence inspections, containment, corrective and preventive actions, hold recommendation |
| W4 | Approve CAPA and hold or release the batch | Supervisor role only; writes approver and time; batch status updates on the phone |
| W5 | Shift digest | Summary of the shift; routed on-device when under the web token budget, else cloud; chip shows which |
| W6 | Routing ledger | Share on-device vs cloud, count by reason, median latency per path, offline minutes, estimated cloud calls avoided, bytes sent to cloud, photos uploaded (expected 0) |
| W7 | Tune routing | Panel shows current Remote Config values and a "Refresh config" button; README explains changing values in the console; a local "demo override" slider is available for the video and clearly labelled |

## 6. Features
**MVP (must ship):** A1-A9, W1-W7, App Check, Auth, rules, seed data, routing log.

**Differentiators:** model lifecycle screen; on-device vs cloud diff on second opinion; routing ledger; seeded synthetic label set with known defects; published accuracy table.

**Stretch (only when MVP is green):** cloud digest with Google Search grounding for labelling rules, with citations; iOS viewer; generated visual SOP card.

## 7. Defect taxonomy v1
`SEAL_LEAK`, `LABEL_MISPRINT`, `EXPIRY_MISSING`, `UNDERFILL`, `FOREIGN_MATTER`, `PACK_DAMAGE`, `OTHER`

## 8. Severity rules
- **CRITICAL:** seal DAMAGED; expiry missing or already past; FSSAI licence missing; `FOREIGN_MATTER`; `SEAL_LEAK`.
- **MAJOR:** remaining shelf life below SKU minimum; batch code missing; net quantity mismatch; MRP missing; veg mark ABSENT.
- **MINOR:** legibility POOR with all fields read.
- Verdict: any CRITICAL or MAJOR failure -> FAIL. Any required field null with legibility POOR or seal UNCLEAR or veg mark UNCLEAR -> NEEDS REVIEW. Otherwise PASS.

## 9. Non-functional requirements
- On-device verdict under 3 s after capture on a supported phone; UI never blocks.
- No pack photo leaves the device by default. Second opinion sends the photo only when `second_opinion_send_image` is true, and the card says so.
- Works with no on-device model: same flows, chip reads "Cloud (no local model)".
- English UI with Hindi secondary labels on verdicts and primary buttons.
- Accessible: 48 dp targets, verdict shown by colour, icon and text.

## 10. Success measures for the demo
- 30 seed labels: field-level extraction accuracy and verdict accuracy per path in `docs/RESULTS.md`.
- 10 inspections offline then reconnect: zero lost, CAPA generated, visible on web within seconds.

## 11. Roadmap slide
Same engine for goods-receipt checks (invoice vs PO), kitchen hygiene self-audits, and an iOS auditor app.
