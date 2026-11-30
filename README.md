# Nirikshak

**The QC inspector that keeps working in a dead zone.** Built for #BuildHybridAI 2026 with Firebase AI Logic hybrid inference.

[Video](https://youtu.be/TUSz_OVPIIc) | [Web console](https://nirik-fe193.web.app) | [Android APK](https://github.com/Bhavya-Dhoot/nirikshak/releases/download/v1.0.1/nirikshak-v1.0.1.apk) | [Measured results](docs/RESULTS.md)

*Nirikshak* is Hindi for "inspector".

## What it does
Small food factories inspect packs by eye and write results on paper, often at the end of the shift. Label and seal defects are then found days later by a distributor or retailer, and the factory floor is a tin-roofed dead zone where cloud-only tools stall.

An inspector photographs a pack with the Android app. On-device Gemini Nano extracts the printed label fields and the seal state into JSON, and deterministic rules decide PASS, FAIL or NEEDS REVIEW in about a second with no network. The model extracts; plain code decides. Critical or low-confidence results are queued for a cloud second opinion. When failures cluster on a batch, cloud Gemini writes a root-cause and corrective-action (CAPA) report that a supervisor reviews and approves in a Chrome console. Every result carries a chip showing where it ran (on-device or cloud), and a routing ledger totals the split.

## Why hybrid
| Need | Only on-device can | Only cloud can |
|---|---|---|
| Inspect in a dead zone | Run with no network | - |
| 200+ packs per shift | Zero marginal cost, about 1 s latency | - |
| Label photos are trade-sensitive | Keep photos on the phone | - |
| Recall-level decisions | - | Stronger model for a second opinion |
| Batch root cause over many inspections | - | Long context and reasoning |
| Hindi SOP explanation, regulation lookup | - | Multilingual quality, grounding |

## How Firebase AI Logic is used
Every model call goes through Firebase AI Logic, through one `HybridRouter` per platform. UI code never calls the SDK directly.

| Task | What it does | Platform | Mode | Where in code |
|---|---|---|---|---|
| T1 | Label and seal extraction: one image + SKU spec to JSON | Android | `PREFER_ON_DEVICE`, structured output | `android/app/src/main/java/app/nirikshak/ai/HybridRouter.kt` |
| T2 | Defect note to defect class | Android, Web | `PREFER_ON_DEVICE` | `android/app/src/main/java/app/nirikshak/ai/HybridRouter.kt`, `web/src/ai/hybridRouter.ts` |
| T3 | Second opinion on CRITICAL or low-confidence results | Android | `ONLY_IN_CLOUD`, queued in Firestore when offline | `android/app/src/main/java/app/nirikshak/ai/HybridRouter.kt` |
| T4 | Batch CAPA report | Web (and Android when online) | `ONLY_IN_CLOUD` | `web/src/ai/hybridRouter.ts` |
| T5 | Shift digest | Web | `PREFER_ON_DEVICE` when the estimated tokens fit the budget, else `ONLY_IN_CLOUD` | `web/src/ai/hybridRouter.ts` |
| T6 | Hindi SOP explainer | Both | `ONLY_IN_CLOUD` | `android/app/src/main/java/app/nirikshak/ai/HybridRouter.kt`, `web/src/ai/hybridRouter.ts` |

The routing policy is in [`docs/ROUTING.md`](docs/ROUTING.md); the exact rules both platforms share are in [`docs/CONTRACT.md`](docs/CONTRACT.md) and pinned by `shared/test_vectors.json`.

Also used:
- **`inferenceSource`** on every response drives the on-screen chip and the routing ledger. The chip is computed, never hard-coded.
- **Remote Config** holds the cloud model ids, confidence threshold, token budgets and CAPA trigger, so routing changes without a release.
- **App Check** on AI Logic and Firestore (auto-enforced for AI Logic since 2026-11-02, so the cloud fallback needs a token too).
- **Anonymous Auth** with invite-code join, **Firestore** with offline persistence on both platforms and per-org rules, **Firebase Hosting** for the console.
- Android model lifecycle (status, download, warm-up, base model name) is its own screen.

## Architecture
```
 Android app (Kotlin / Compose)               Web console (React / Vite, Chrome)
 CameraX -> HybridRouter -> Validator         Feed / Batch / CAPA / Digest / Ledger -> hybridRouter
        |            |                                  |            |
   on-device      Firebase AI Logic  <--- App Check --->  Firebase AI Logic   on-device
   Gemini Nano    (cloud Gemini)                         (cloud Gemini)       Gemini Nano (Chrome)
        \____________ Firestore (offline cache on both sides) ____________/
              Auth (anonymous)    Remote Config (routing policy)    Hosting (web)
```
No custom backend: Firebase client SDKs only, plus one optional seeding script. Details: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). Where the live SDK docs differed from that file, the choices and evidence are in [`docs/DECISIONS.md`](docs/DECISIONS.md).

## Judging criteria map
- **Technological Implementation:** One router per platform wraps Firebase AI Logic hybrid inference and uses all three behaviours: prefer on-device with structured output, cloud-only for heavy tasks, and size-based routing for the digest. Offline work is queued in Firestore with deterministic job ids and transactional claiming, then drained on reconnect. Rules, thresholds and model ids come from Remote Config. App Check covers AI calls. Both platforms run the same contract and the same shared test vectors. The SDKs are experimental, and every place the live docs differed from our plan is written down in `docs/DECISIONS.md`.
- **Design:** One-hand inspector flow for gloves and bad signal: pick line and SKU, photograph, read the verdict. Verdicts use colour, icon and text with Hindi secondary labels. Offline, loading, empty and error states are designed on every screen, and honesty is a design rule: each result states where it ran, and when no local model exists the chip says "Cloud (no local model)".
- **Potential Impact:** Small plants lack affordable QC tooling that works without signal. Zero marginal cost per on-device inspection fits an MSME budget, photos stay on the phone by default, and the audit trail plus batch CAPA targets the expensive failure: a defect found by a retailer days later. See the estimates under Sources.
- **Quality of the Idea:** The split follows the job, not the hype. A tiny model reads the label where there is no network, cheap deterministic code makes the decision, and a large cloud model reasons across a whole batch, which on-device cannot do. The same engine extends to goods-receipt checks, kitchen hygiene audits and an iOS auditor app.

## Try it
### Web (under 5 minutes, no install)
1. Open the web console at https://nirik-fe193.web.app in desktop Chrome.
2. Choose **Join as supervisor** and enter `DEMO-SUPERVISOR`.
3. The **Feed** shows every inspection live, with where it ran. Batch `B-OC-2611A` already has failures and an approved CAPA from our end-to-end test; open it to see the report, the evidence links and the HOLD.
4. Open another batch and click **Generate CAPA**, or open **Digest** for a shift summary routed by size.
5. Open the **Ledger** to see where every call ran and why, latency per path, offline minutes and bytes and photos sent to cloud.
6. In desktop Chrome, click **Download model** in the header to fetch Chrome's built-in Gemini Nano, then run **Eval > Run on-device preferred** to read the 30 seed labels on your own machine.

If the console shows no data, the demo org has not been seeded; see "Run locally".

### Android
1. Install the [APK from the v1.0.1 release](https://github.com/Bhavya-Dhoot/nirikshak/releases/tag/v1.0.1) (allow installs from unknown sources). This build uses the App Check debug provider so that sideloaded installs can reach the AI backend (see Data and privacy).
2. Sign in with Google, email, phone or **Try the demo (no account)**. For phone, the test number `+91 99999 00001` with code `123456` works without an SMS.
3. **Join demo plant** with `DEMO-PLANT`.
4. Open the Model screen to see whether on-device Gemini Nano is available on your phone.
5. Pick a line and SKU, then scan the labels in `seed/labels/` (open them on a second screen, or copy them to the phone and use **Gallery**). `seed/label_manifest.json` lists the known defect in each of the 30 labels.
6. Turn on airplane mode (and Wi-Fi off) and keep scanning: results are saved and cloud work is queued. Turn the network back on and watch the queue drain.

Without a Nano-capable phone, the app still works: it uses cloud inference and shows "Cloud (no local model)". Offline, it saves the pack as REVIEW and queues a cloud read for when the network returns.

**Honest status.** Our only test phone has no on-device Gemini Nano, so the Android on-device path is built but has not been measured on hardware; on-device reading was measured in Chrome instead (see [Results](docs/RESULTS.md)). Everything else on Android, including offline queueing, sync, CAPA and HOLD, was tested end to end on a real phone.

## On-device requirements
**Android.** A phone with AICore and Gemini Nano support (the Model screen reports `unavailable`, `downloadable`, `downloading` or `available`, plus the base model name). Android 8.0 or later (minSdk 26). The app must be in the foreground for on-device inference. The `PREVIEW` model category needs enrolment in the AICore Developer Preview. Not supported with an unlocked bootloader. The supported device list is at https://developers.google.com/ml-kit/genai.

**Chrome (web console).** Desktop Chrome with the built-in Prompt API. Firebase documents Chrome 139 or later; Chrome's own Prompt API page lists a later version, and we have not reconciled the two, so the console checks `LanguageModel.availability()` instead of a version number. Chrome documents about 22 GB of free disk and either a GPU with more than 4 GB of VRAM or 16 GB of RAM with 4 or more CPU cores. The model download needs a click and can take minutes. Without it the console uses cloud and says "Cloud (no local model)".

## Run locally
Prerequisites: Node.js, JDK 17, Android SDK, Firebase CLI, gcloud.

1. **Firebase project.** Create one and enable Firestore, Authentication (Anonymous, Email/Password, Google, Phone with an SMS region policy), Remote Config, Hosting, App Check, and Firebase AI Logic with the Gemini Developer API. This repo uses the project in `.firebaserc`; use your own with `firebase use <project-id>`.
2. **Web config.** `cp web/.env.example web/.env.local` and fill in the web app's Firebase config values and `VITE_RECAPTCHA_SITE_KEY`. Then:
   ```
   cd web
   npm install
   npm run dev
   ```
3. **Android config.** Download the Android app's `google-services.json` from the Firebase console into `android/app/google-services.json` (git-ignored). For the App Check debug token, add it to `android/local.properties` (git-ignored) and register it under App Check, Manage debug tokens. Then `cd android && ./gradlew assembleDebug`.
4. **Deploy rules, indexes, Remote Config and the web console** from the repo root:
   ```
   cd web && npm run build && cd ..
   firebase deploy --only hosting,firestore:rules,firestore:indexes,remoteconfig
   ```
5. **Seed the demo org** (invites `DEMO-PLANT` and `DEMO-SUPERVISOR`, SKUs, batches):
   ```
   gcloud auth application-default login
   GOOGLE_CLOUD_PROJECT=<id> node seed/seed_firestore.mjs
   ```
   The script uses Application Default Credentials; no key file is needed or committed. It needs `firebase-admin` available to Node.
6. **Tests.** `cd web && npm test` and `cd android && ./gradlew test`. See [`docs/TESTING.md`](docs/TESTING.md).

To change routing without a release, edit the parameters in the Firebase console under Remote Config (for example `ondevice_conf_threshold`) and publish; the apps pick up the change on refresh.

## Results
Measured on the 30 synthetic seed labels (details and caveats in [`docs/RESULTS.md`](docs/RESULTS.md)):

| Path | Fields correct | Verdicts correct | Median latency |
|---|---|---|---|
| Cloud, `gemini-3.5-flash-lite` | 240 / 240 | 30 / 30 | 1.4 s |
| On-device, Chrome built-in Gemini Nano (Chrome 158, laptop CPU path) | 238 / 240 | 28 / 30 | 24.5 s |
| On-device, Android Gemini Nano | not measured (no Nano phone available) | | |

The two on-device misses were a torn seal and a missing veg mark, the subtle visual defects that the cloud second opinion exists for. The seed labels are clean synthetic renders, so real pack photos will score lower. We publish only measured numbers.

## Data and privacy
Synthetic data only: the SKUs, batches and 30 label images are generated by `seed/generate_labels.py`. No real company names, labels or people. Pack photos stay on the device by default; a second opinion sends the photo only when the Remote Config flag `second_opinion_send_image` is true. The one exception is a deferred cloud read when there is no local model and no network. That case is flagged on the card and counted in the ledger's "photos uploaded".

Demo trade-offs, stated plainly: invite codes are public so judges can join without a factory, and the judge APK uses the App Check debug provider because Play Integrity rejects sideloaded installs by default. A real deployment would use real sign-in, per-plant invites and Play Integrity. The Firebase project is a demo project and the debug token can be revoked after judging.

## Sources
The figures below are used as estimates to show scale, not as measurements of our own.
- India's Udyam portal: over 7.83 crore registered enterprises (Feb 2026), reported from the Ministry of MSME in a Lok Sabha reply and ministerial statements; summarised by [IBEF](https://www.ibef.org/news/over-7-83-crore-enterprises-registered-on-udyam-platforms-indicating-strong-msme-formalisation-growth). A PIB press release with this exact number was not confirmed, so check the Ministry of MSME / PIB (pib.gov.in) for the primary source.
- About 1.17 crore manufacturing MSMEs: Ministry of MSME, Annual Report 2024-25 (no link confirmed).
- WHO, 2015: about 600 million people fall ill and 420,000 die each year from unsafe food. [WHO food safety fact sheet](https://www.who.int/news-room/fact-sheets/detail/food-safety); [WHO 2015 estimates release](https://www.who.int/news/item/03-12-2015-who-s-first-ever-global-estimates-of-foodborne-diseases-find-children-under-5-account-for-almost-one-third-of-deaths). These are 2010-based estimates.
- World Bank, [The Safe Food Imperative](https://documents1.worldbank.org/curated/en/484371545400065950/pdf/133154-PUB-PUBLIC-9781464813450.pdf): India's annual cost of unsafe food of about US$15 billion. About 100 million foodborne disease cases a year in India is attributed to Kristkova et al. (2017), [The economics of food safety in India: a rapid assessment](https://edepot.wur.nl/431795); we did not confirm the 100 million figure in that report, so treat it as unverified.
- Cost of poor quality of 15-20% of sales revenue is an ASQ rule of thumb, not a survey result (no link).

## Spec documents
This repo started from a build pack. The documents are kept as the spec.

| File | What it is |
|---|---|
| `GOAL.md` | The goal, definition of done, non-goals |
| `CLAUDE.md` | Rules for the coding agent |
| `docs/PRD.md` | Product requirements |
| `docs/IDEA_SELECTION.md` | Why this idea: scoring and adversarial review |
| `docs/ARCHITECTURE.md` | Stack, modules, data model, security |
| `docs/ROUTING.md` | The hybrid routing policy |
| `docs/CONTRACT.md` | Cross-platform contract: enums, Validator, router, Firestore shapes |
| `docs/PROMPTS.md` | Prompts and JSON schemas |
| `docs/DESIGN.md` | Screens, states, visual language |
| `docs/BUILD_PLAN.md` | Ordered build phases and human steps |
| `docs/TESTING.md` | Test plan, how to run, and results template |
| `docs/DECISIONS.md` | Where the live docs differed from the plan, and why we chose what we did |
| `docs/DEMO_SCRIPT.md` | 3-minute video script |
| `docs/DEVPOST_SUBMISSION.md` | Draft Devpost text |
| `docs/SUBMISSION_CHECKLIST.md` | Rule-by-rule checklist |
| `docs/RISKS.md` | Risks and things to verify |
| `docs/research/` | Primary-source notes on the Android and Web SDKs |
| `firebase/` | Firestore rules, indexes, Remote Config template (`firebase.json` is at the repo root) |
| `seed/` | Synthetic SKUs, batches, label manifest, label generator and labels |
| `shared/` | Prompts, schemas and test vectors used by both platforms |

## Licence
Apache-2.0. See [`LICENSE`](LICENSE).
