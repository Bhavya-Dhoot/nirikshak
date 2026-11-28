# Nirikshak

**The QC inspector that keeps working in a dead zone.** Built for #BuildHybridAI 2026 with Firebase AI Logic hybrid inference.

[Video](<url>) | [Web console](<url>) | [Android APK](<url>)

## What it does
<3 sentences from the PRD summary>

## Why hybrid
<table from PRD section 3>

## How Firebase AI Logic is used
| Task | Mode | Where in code |
|---|---|---|
| Label extraction | PREFER_ON_DEVICE, structured output | `android/.../ai/HybridRouter.kt` |
| ... | ... | ... |

Also: App Check, Remote Config routing policy, Firestore offline sync, anonymous Auth, Hosting.

## Architecture
<diagram>

## Judging criteria map
- **Technological Implementation:** ...
- **Design:** ...
- **Potential Impact:** ...
- **Quality of the Idea:** ...

## Try it
### Web (2 minutes)
1. Open <url> in desktop Chrome. 2. Join as supervisor. 3. Open a seeded batch, generate a CAPA, view the ledger.
On-device on web needs Chrome 139+, about 22 GB free disk, and a GPU with more than 4 GB VRAM or 16 GB RAM. Without it the console uses cloud and says so.
### Android
Install the APK on a phone with on-device Gemini Nano (see Model screen). Join demo plant. Scan the labels in `seed/labels/`.

## Run locally
<firebase project setup, env files, commands>

## Results
<table from docs/RESULTS.md>

## Data and privacy
Synthetic data only. Pack photos stay on the device by default.

## Sources
<statistics with links>

## Licence
Apache-2.0
