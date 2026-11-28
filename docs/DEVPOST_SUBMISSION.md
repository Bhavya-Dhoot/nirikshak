# Devpost submission draft

**Project name:** Nirikshak

**Tagline:** The QC inspector that keeps working in a dead zone.

**Platform:** Android (also Web/Chrome)

## Inspiration
I build quality-control software for food factories. On the floor the connection drops, inspectors fall back to paper, and a label or seal defect is found days later by a retailer. Cloud-only AI does not survive a tin roof. Hybrid inference does.

## What it does
An inspector photographs a pack. On-device Gemini Nano extracts the printed fields and seal state as JSON, and deterministic rules give PASS, FAIL or NEEDS REVIEW in about a second, with no network. Critical or low-confidence results are queued for a cloud second opinion. When failures cluster on a batch, cloud Gemini writes a root-cause and corrective-action report that a supervisor approves in a Chrome console. Every result shows where it ran, and a ledger totals on-device share, latency, offline minutes and data sent to cloud.

## How we used Firebase AI Logic
- One `HybridRouter` per platform wraps the hybrid SDK. Six AI tasks use three inference modes.
- `PREFER_ON_DEVICE` with structured output for label extraction (image + text) and defect classification.
- `ONLY_IN_CLOUD` for second opinions, CAPA reports and Hindi SOP explanations, queued in Firestore when offline.
- Size-based routing for the shift digest on web: on-device under the token budget, cloud above it.
- `inferenceSource` from every response drives the on-screen chip and the routing ledger.
- Android model lifecycle (status, download, warm-up) is a first-class screen.
- Remote Config holds model names, thresholds and token budgets, so routing changes without a release.
- App Check protects AI Logic and Firestore; anonymous Auth and org-scoped rules; Firestore offline persistence on both platforms; Firebase Hosting for the console.

## How we built it
Native Android in Kotlin and Compose with CameraX; React, Vite and TypeScript on the web; no custom backend. Built with Claude Code and Firebase Agent Skills. All data is synthetic.

## Challenges
<fill after build: on-device limits, schema failures and retry, foreground-only inference, queue claiming>

## Accomplishments
<fill with numbers from RESULTS.md: accuracy per path, median latency, offline test>

## What we learned
<fill>

## What's next
Goods-receipt checks, kitchen hygiene audits, iOS auditor app with Apple Foundation Models, pilot in a plant.

## Built with
firebase-ai-logic, gemini-nano, gemini, android, kotlin, jetpack-compose, react, typescript, firestore, firebase-app-check, firebase-remote-config, firebase-auth, firebase-hosting

## Links
- Repo: <url>
- Web console: <hosting url>
- Android APK: <release url>
- Video: <youtube url>

## Disclosure
New project built during the submission period. Open-source libraries only. No employer code or data.
