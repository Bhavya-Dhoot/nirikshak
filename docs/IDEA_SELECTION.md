# Idea selection

## What judges score
Four equal criteria, 1-5: Technological Implementation, Design, Potential Impact, Quality of the Idea. Multi-platform gets strong consideration for the Grand Prize. One entry can win a grand-tier prize plus one platform prize.

## What is already crowded (public #BuildHybridAI repos seen during research; a sample, not a census)
| Category | Verdict |
|---|---|
| Notes summarisers | Saturated; it is the organisers' own example |
| "Redact PII on-device, then send to cloud" | Crowded; use as a feature, not a product |
| Generic copilots, writing helpers | Low impact |
| Offline frontline operations such as factory QC | None found |
Almost all visible entries are web apps. Native Android hybrid with real offline sync is rare.

## What won comparable Google hackathons
Chrome Built-in AI Challenge 2025 winners had a specific user with a painful problem, offline or privacy as the reason for the product, a demo that makes routing visible, and a finished product. The hybrid category asked for a clear reason the entry benefits from hybrid AI.

## Shortlist scores (out of 40: four criteria plus uniqueness, demo, feasibility, story fit)
| Idea | Total | Note |
|---|---|---|
| **Nirikshak - offline factory QC inspector (Android + Web)** | **39** | Winner |
| Shramik Shield - Gulf migrant-worker contract and wage-message guard | 34 | Runner-up |
| Warehouse goods-receipt checker | 32 | Folded into roadmap |
| Restaurant hygiene self-audit | 32 | Folded into roadmap |
| Retail-investor forensic reader (extension) | 30 | Rejected: documents exceed on-device limits, hybrid would be decorative |
| Field-service fault diagnosis | 30 | |
| Disaster shelter intake triage | 30 | Weak story fit |
| Cancer-care record continuity | 29 | Overlaps redaction crowd |
| MSME ledger from bill photos | 29 | |

## Adversarial review of the winner
| Reviewer | Objection | Answer built into the product |
|---|---|---|
| Firebase DevRel | "Is this just PREFER_ON_DEVICE everywhere?" | Six tasks across three modes, size-based and confidence-based routing, Remote Config policy, routing log and ledger |
| Android engineer | "Nano reading labels will be flaky" | Model only extracts; rules decide; low confidence escalates; accuracy is published |
| Chrome engineer | "Judges' laptops may have no local model" | Full cloud fallback with an honest chip; README lists requirements |
| Product judge | "Who pays?" | Compliance and chargeback cost; near-zero cost per inspection on-device |
| Privacy expert | "Label photos are sensitive" | Photos stay on device by default; ledger shows bytes and photos sent |
| End user | "English only?" | Hindi labels on key UI; Hindi SOP explanations from cloud |
| Competitor | "Others are multi-platform too" | Native Android with offline queue, not a web wrapper |

**Residual risk:** needs a phone with on-device Gemini Nano. See `RISKS.md`.

## Runner-up
Shramik Shield, if no supported Android phone can be found and the entry must be web-first. Weaknesses: overlaps the scam/guardrail crowd, needs voice for low-literacy users, legal-advice liability.
