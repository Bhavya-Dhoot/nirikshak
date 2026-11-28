# Architecture

> Hybrid inference is Experimental. API names and versions below were taken from the docs in November 2026 and sources disagreed in places. **Pin whatever the live get-started pages show** and record changes in `DECISIONS.md`.

## Overview
```
 Android app (Kotlin/Compose)                Web console (React/Vite, Chrome)
 CameraX -> HybridRouter -> Validator        Feed / Batch / CAPA / Ledger -> hybridRouter
        |            |                                   |            |
   on-device      Firebase AI Logic  <---- App Check --->  Firebase AI Logic   on-device
   Gemini Nano    (cloud Gemini)                           (cloud Gemini)      Gemini Nano (Chrome)
        \____________ Firestore (offline cache both sides) ____________/
                 Auth (anonymous)   Remote Config (routing policy)   Hosting (web)
```
No custom backend.

## Android
- Kotlin, Jetpack Compose, Material 3, CameraX, Navigation Compose, kotlinx.serialization, coroutines/Flow. minSdk 26.
- Dependencies (check live page for current versions; the on-device artifact is not in the BoM, pin it):
  - `com.google.firebase:firebase-ai` (docs showed 18.2.0)
  - `com.google.firebase:firebase-ai-ondevice` (docs showed 16.0.0-beta08)
  - `firebase-firestore`, `firebase-auth`, `firebase-config`, `firebase-appcheck-playintegrity`, `firebase-appcheck-debug` (debug builds only)
- Hybrid model shape from the docs (verify):
```kotlin
@OptIn(PublicPreviewAPI::class)
val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
    modelName = cfg.cloudModelName,                       // mandatory on Android
    onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE /* + model category PREVIEW */),
    generationConfig = generationConfig { responseMimeType = "application/json"; responseSchema = t1Schema }
)
val response = model.generateContent(content { image(bitmap); text(prompt) })
val source = response.inferenceSource                     // ON_DEVICE or IN_CLOUD
```
- Model lifecycle: `FirebaseAIOnDevice.checkStatus()` -> `download()` (the SDK does not auto-download) -> `warmUp()`. Show the base model name on the Model screen.
- Packages
```
app/src/main/java/app/nirikshak/
  ai/        HybridRouter.kt, Tasks.kt, Prompts.kt, Schemas.kt, ModelLifecycle.kt, TokenEstimator.kt
  domain/    Validator.kt, Severity.kt, Models.kt, DefectTaxonomy.kt
  data/      FirestoreRepo.kt, CloudJobQueue.kt, RemoteConfigRepo.kt, AuthRepo.kt, Connectivity.kt
  ui/        onboarding/, model/, inspect/, result/, history/, components/ (SourceChip, VerdictBadge, OfflineBanner)
  App.kt     Firebase init, App Check provider install
```
- Image handling: downscale capture to max 1024 px on the long edge before the model call; keep the original in app-private storage only.
- Queue drain runs in a foreground-scoped ViewModel observing connectivity.

## Web
- React 18+, Vite, TypeScript, React Router, zod, a small CSS system (no heavy UI kit needed), Recharts for the ledger.
- `firebase` JS SDK v12.5.0 or newer.
```ts
import { getAI, getGenerativeModel, GoogleAIBackend, InferenceMode, Schema } from "firebase/ai";
const ai = getAI(app, { backend: new GoogleAIBackend() });
const model = getGenerativeModel(ai, {
  mode: InferenceMode.PREFER_ON_DEVICE,
  inCloudParams: { model: cfg.cloudLiteModelName, generationConfig: { responseMimeType: "application/json", responseSchema } },
  onDeviceParams: { promptOptions: { responseConstraint: jsonSchema } },
});
// on a user gesture, before first on-device use:
// await model.initializeDeviceModel?.(progress => ...)   // verify exact name in live docs
const result = await model.generateContent(prompt);
const source = result.response.inferenceSource;
```
- Chrome on-device requirements to state in the README: desktop Chrome 139+, about 22 GB free disk, GPU with more than 4 GB VRAM or 16 GB RAM with 4+ cores. Without these the console runs on cloud and says so.
- Firestore: `initializeFirestore(app, { localCache: persistentLocalCache() })`.
- Structure
```
web/src/
  ai/        hybridRouter.ts, tasks.ts, prompts.ts, schemas.ts, tokenEstimator.ts
  data/      firebase.ts, repo.ts, jobs.ts, remoteConfig.ts
  pages/     Join.tsx, Feed.tsx, Batch.tsx, Capa.tsx, Digest.tsx, Ledger.tsx, Routing.tsx
  components/ SourceChip.tsx, VerdictBadge.tsx, OfflineBanner.tsx, ModelStatus.tsx
```

## Cloud models
From Remote Config: `cloud_model_name` (default `gemini-3.8-flash`, used for the background reasoning tasks T3 and T4) and `cloud_lite_model_name` (default `gemini-3.5-flash-lite`, used for the interactive tasks: the cloud side of T1, T2, T5, and T6, which the inspector waits for). See DECISIONS 2026-11-29. Do not use Gemini 2.5 names. Backend: Gemini Developer API.

## Firestore data model
```
invites/{code}                         {orgId, role}                       (seeded: DEMO-PLANT, DEMO-SUPERVISOR)
orgs/{orgId}                           {name, plant, createdAt}
orgs/{orgId}/members/{uid}             {role: "inspector"|"supervisor", inviteCode, joinedAt}
orgs/{orgId}/skus/{skuId}              {name, netQty, minShelfLifeDays, requiredFields[]}
orgs/{orgId}/batches/{batchId}         {skuId, line, shift, status: "open"|"hold"|"released", passCount, failCount, reviewCount, createdAt}
orgs/{orgId}/inspections/{id}          {batchId, skuId, line, extracted{}, checks[], verdict, severity, confidence,
                                        defectClass?, note?, inferenceSource, model, latencyMs, createdOffline,
                                        secondOpinion?{...}, inspectorUid, createdAt}
orgs/{orgId}/cloudJobs/{id}            {type: "secondOpinion"|"capa"|"digest", refId, status, attempts, claimedBy?, createdAt, updatedAt, error?}
orgs/{orgId}/capas/{id}                {batchId, report{}, status: "draft"|"approved", model, approvedBy?, approvedAt?, createdAt}
orgs/{orgId}/routingEvents/{id}        see ROUTING.md
```
Batch counters update in the same batched write as the inspection using `FieldValue.increment`, which works offline.

## Security
- Rules in `firebase/firestore.rules`: members only; join requires a matching invite; inspections immutable except supervisor or second-opinion merge; CAPA approval and batch status by supervisor.
- App Check: Android debug provider in debug, Play Integrity in release; Web debug token locally, reCAPTCHA Enterprise on Hosting. Enforce for AI Logic and Firestore.
- Demo trade-off, stated in the README: invite codes are public so judges can join; a real deployment would use real sign-in and per-plant invites.

## Deployment
- Web: `npm run build` then `firebase deploy --only hosting,firestore:rules,firestore:indexes,remoteconfig`.
- Android: signed release APK attached to a GitHub Release (or Firebase App Distribution); register its SHA-256 for Play Integrity, or ship a debug-token build for judges and say so.
- Seed: `node seed/seed_firestore.mjs` with Application Default Credentials (never commit a key).
