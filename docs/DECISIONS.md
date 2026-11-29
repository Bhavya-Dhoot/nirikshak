# Decisions

Dated log of choices, and of places where the live docs differ from `docs/ARCHITECTURE.md` (the live docs win, per `CLAUDE.md`). Evidence paths are relative to the repo root. Anything not backed by a file or URL here is marked **unverified**.

Research notes referenced below: `docs/research/android-sdk.md` (Android, 2026-11-28) and `docs/research/web-sdk.md` (Web + CLI, 2026-11-28). Their own tags apply: `[doc]` quoted from a docs page, `[jar]` / `[d.ts]` / `[src]` read from the shipped artifacts, `[inference]` not compiled or run.

---

## 2026-11-28 - SDK pins

### Web: firebase JS 13.4.0 with @firebase/ai 3.1.0
- **Decision:** `firebase` is pinned to exactly `13.4.0`.
- **Why:** `npm i firebase@latest` on 2026-11-28 resolved to `firebase@13.4.0`, which bundles `@firebase/ai@3.1.0`. The hybrid docs only require v12.5.0 or later, so this is comfortably above the floor. The pack's "v12.5.0 or newer" in ARCHITECTURE.md is therefore stale as a pin.
- **Evidence:** `web/package.json` (`"firebase": "13.4.0"`); `docs/research/web-sdk.md` section 1 (`npm ls` output, `node_modules/@firebase/ai/package.json`).

### Android: firebase-bom 35.2.0, firebase-ai-ondevice 16.0.0-beta08 outside the BoM
- **Decision:** BoM `35.2.0` (firebase-ai 18.2.0, firestore 27.2.0, auth 25.0.0, config 24.0.1, appcheck 20.1.0). `com.google.firebase:firebase-ai-ondevice:16.0.0-beta08` is declared separately with an explicit version.
- **Why:** The BoM pom does not list `firebase-ai-ondevice` (grep returned 0 matches) and the docs say so in a code comment: "Note that the on-device SDK is not yet included in the Firebase Android BoM". The `android/ai-samples` catalog is stale (BoM 34.14.0, ondevice beta02) and was deliberately not copied.
- **Evidence:** `docs/research/android-sdk.md` section "Recommended pins" and section 1 (Maven metadata read 2026-11-28, BoM pom). Note: at the time of writing `android/gradle/libs.versions.toml` does not yet declare the Firebase artifacts, so the app-level pin is **not yet verified in the Android build files**; check `android/app/build.gradle.kts` once the AI and data layers land.

### Android toolchain: AGP 9.1.1 on Gradle 9.3.1, Kotlin 2.4.20, compileSdk 37, minSdk 26
- **Decision:** AGP `9.1.1` with Gradle wrapper `9.3.1`; Kotlin `2.4.20`; `compileSdk = 37`; `minSdk = 26`; `targetSdk = 36`; Java 17.
- **Why:**
  - AGP 9.3.1 needs Gradle 9.5, so the pair AGP 9.1.1 + Gradle 9.3.1 was chosen to stay on the installed wrapper. (Source: orchestrator build notes for this session; **not independently verified here** against AGP release notes.)
  - `compileSdk 37` is required by androidx.core 1.19, per the same notes (**unverified here**). The research doc found no hard compileSdk floor in the Firebase AARs (`minCompileSdk=1`) and a docs floor of 28, so 37 is driven by AndroidX, not Firebase.
  - `minSdk 26` is a hard floor from `firebase-ai-ondevice` (its manifest declares `minSdkVersion="26"`; the docs say the same).
  - Kotlin >= 2.3 avoids a metadata-version risk: the transitive ML Kit `genai-prompt` classes carry Kotlin metadata 2.4.0 while the Firebase artifacts are built against 2.1. Marked `[inference]` in the research, not verified by a compile.
- **Evidence:** `android/gradle/libs.versions.toml` (`agp = "9.1.1"`, `kotlin = "2.4.20"`); `android/gradle/wrapper/gradle-wrapper.properties` (`gradle-9.3.1-bin.zip`); `android/app/build.gradle.kts` (`compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`); `docs/research/android-sdk.md` section 1 "minSdk / compileSdk / Kotlin".

---

## 2026-11-28 - Differences from ARCHITECTURE.md found in the live docs and SDK artifacts

### Android

**Model lifecycle lives on `model.onDeviceExtension`**
- **Decision:** Use `model.onDeviceExtension` for `checkStatus()`, `download()`, `warmUp()` and `getModelName()`. Do not rely on `FirebaseAIOnDevice` for warm-up or the base model name.
- **Why:** `FirebaseAIOnDevice` only exposes `checkStatus()` and `download()`. `warmUp()` and the base model name are on `OnDeviceExtension`, which is per model and so respects the configured category (`PREVIEW`). ARCHITECTURE.md said `FirebaseAIOnDevice.checkStatus() -> download() -> warmUp()`. There are two same-named sets of `OnDeviceModelStatus` / `DownloadStatus` types (`com.google.firebase.ai.ondevice` and `com.google.firebase.ai`); mixing imports does not compile. The return format of `getModelName()` is not documented (**unverified**; needs a device).
- **Evidence:** `docs/research/android-sdk.md` section 4 and "Where the assumed shape is wrong" items 1-2.

**Model category is `OnDeviceConfig(modelOption = OnDeviceModelOption.*)`**
- **Decision:** Map Remote Config `ondevice_model_category` (`STABLE`, `PREVIEW`, `PREVIEW_FAST`) to `OnDeviceConfig(mode = ..., modelOption = OnDeviceModelOption.<X>)`.
- **Why:** That is the real parameter name (confirmed from the AAR's Kotlin metadata). `PREVIEW` is documented as "Gemini Nano 4 Full [Preview] (nano-v4-full, which is based on Gemma 4 E4B)", and needs enrolment in the AICore Developer Preview. The README and UI show only the base model name the device reports, not a claimed version.
- **Evidence:** `docs/research/android-sdk.md` section 2 "Model category selection"; `firebase/remoteconfig.template.json` (`ondevice_model_category`).

**Hybrid structured output is `generateObject` + `@Generable` (KSP), not `responseSchema`**
- **Decision:** Android T1/T2 use `model.generateObject(schema, content...)` with `@Generable` + `@Serializable` data classes and `firebase-ai-ksp-processor:17.0.0` (KSP >= 2.3.6). Hand-written `JsonSchema` is used only in `ONLY_IN_CLOUD` calls.
- **Why:** The docs state that for hybrid modes "manual schemas and direct enum class annotations are not supported" and that root-level enums need a wrapper data class. `generationConfig.responseSchema` is a cloud-model knob only. Image + text through `generateObject` is not shown in the docs, so it is `[inference]` from the jar signature and needs a Nano device to confirm.
- **Evidence:** `docs/research/android-sdk.md` section 5 (structured output) and the ready-to-paste snippet notes.

**On-device error codes are inside `GenAiException`; needs `genai-common`**
- **Decision:** Walk the `cause` chain of the thrown `FirebaseAIException` to a `GenAiException` and read `errorCode`: BUSY = 9, PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27, BACKGROUND_USE_BLOCKED = 30. Add `com.google.mlkit:genai-common:1.0.0-beta5` as a direct dependency.
- **Why:** BUSY, quota and background are not exception classes; the SDK maps them to `FirebaseAIOnDeviceUnknownException`. `genai-common` is `runtime` scope in the ondevice POM, so the type is not on the compile classpath unless added. Not verified on a device.
- **Evidence:** `docs/research/android-sdk.md` section 6.

**`InferenceMode`, `InferenceSource`, `OnDeviceModelOption`, `OnDeviceModelStatus` are classes, not enums**
- **Decision:** Compare with `==` against the companion constants; any `when` used as an expression needs an `else`.
- **Evidence:** `docs/research/android-sdk.md`, "Where the assumed shape is wrong" item 4 (javap).

**Opt-in is a compile error**
- `@OptIn(PublicPreviewAPI::class)` is `RequiresOptIn(level = ERROR)`; see research item 6.

### Web

**`initializeDeviceModel(progress)` needs a user gesture**
- **Decision:** The Model status control calls `model.initializeDeviceModel(onProgress)` from a button click, never on page load.
- **Why:** The SDK comment says the call "must be made on or after a user has interacted with the page ... If it is called without a user interaction, and it requires a download, this will cause an error." Progress is 0..1. ARCHITECTURE.md marked the exact name as "verify"; it is verified in the `.d.ts`.
- **Evidence:** `docs/research/web-sdk.md` section 4 (`[d.ts:1095-1125]`, `[src:3313-3331]`).

**`PREFER_ON_DEVICE` silently uses cloud when the Chrome model is not downloaded**
- **Decision:** Never infer "on-device" from the mode. The chip is computed from `response.inferenceSource`, and the console shows "Cloud (no local model)" when the local model is absent.
- **Why:** `isAvailable()` returns false unless availability is `available`, so the request goes to the cloud with `inferenceSource: in_cloud`, and does not start a download.
- **Evidence:** `docs/research/web-sdk.md` section 4 (`[src:2603-2611, 959-1000]`).

**Cloud `systemInstruction` / `generationConfig` are not applied on-device**
- **Decision:** For the on-device path pass the system prompt as `onDeviceParams.createOptions.initialPrompts` (role `system`) and the schema as `onDeviceParams.promptOptions.responseConstraint`. Put cloud-side settings only in `inCloudParams`. Top-level config is ignored in hybrid mode.
- **Evidence:** `docs/research/web-sdk.md` section 2 (`[src:924-1100]`, `[src:4862-4876]`).

**`responseJsonSchema` vs `responseSchema`**
- **Decision:** Use one plain JSON Schema object for both paths: `responseConstraint` on-device and `generationConfig.responseJsonSchema` (with `responseMimeType: application/json`) in the cloud. Never set both `responseSchema` and `responseJsonSchema`.
- **Why:** `responseSchema` is typed as an OpenAPI-style subset; a full JSON Schema is only type-safe in `responseJsonSchema`. Which one the backend accepts at runtime was **not executed** in the research and must be confirmed by the first live cloud call.
- **Evidence:** `docs/research/web-sdk.md` section 0 and section 2 (`[d.ts:1024-1043]`).

**On-device images are PNG or JPEG only**
- **Decision:** Downscale and re-encode captures to JPEG/PNG before the model call; any other MIME type makes the request cloud-bound.
- **Evidence:** `docs/research/web-sdk.md` section 5 (`SUPPORTED_MIME_TYPES = ['image/jpeg','image/png']`).

**Chrome version requirement is unreconciled**
- **Decision:** The app does not check a Chrome version. It gates on `LanguageModel.availability()` and falls back to cloud with an honest chip.
- **Why:** Firebase docs say "Chrome on Desktop (version 139 or higher)"; the Chrome Prompt API page (as fetched through a summariser) lists Chrome 148 for the web. Hardware requirements (22 GB free, more than 4 GB VRAM, or 16 GB RAM with 4+ cores) come from the Chrome page only. Not reconciled further.
- **Evidence:** `docs/research/web-sdk.md` section 6.

### Both platforms

**App Check is auto-enforced for AI Logic since 2026-11-02**
- **Decision:** Treat App Check as mandatory everywhere, including the cloud fallback of `PREFER_ON_DEVICE`.
- **Why:** The docs say "On November 2, 2026, Firebase automatically enforced App Check for Firebase AI Logic in all projects." The hybrid fallback goes through the same gateway, so a cloud fallback without a token fails. This changes the pack's assumption that App Check is an optional hardening step.
- **Evidence:** `docs/research/android-sdk.md` section 10; `docs/research/web-sdk.md` section 8.

**Cloud model ids: `gemini-3.8-flash` and `gemini-3.5-flash-lite`**
- **Decision:** Remote Config defaults `cloud_model_name = gemini-3.8-flash` (T3, T4, T6) and `cloud_lite_model_name = gemini-3.5-flash-lite` (cloud side of T1, T2, T5). No `gemini-2.5-*` anywhere.
- **Why:** Both are confirmed on the Firebase models page, quoted in the research: `gemini-3.8-flash` "Release date: September 2, 2026 / Release stage: Stable / Shutdown date: ---" and `gemini-3.5-flash-lite` "Release date: July 21, 2026 / Release stage: Stable / Shutdown date: ---". There is no `gemini-3.8-flash-lite` text model. `gemini-3.5-flash-lite` is also the web SDK's own hybrid default (`DEFAULT_HYBRID_IN_CLOUD_MODEL`). The `android/snippets` sample uses `gemini-3.5-flash`, which the table routes to `gemini-3.6-flash`; not copied. Ids live in Remote Config because they change often.
- **Evidence:** https://firebase.google.com/docs/ai-logic/models (fetched 2026-11-28); `docs/research/android-sdk.md` section 9; `docs/research/web-sdk.md` section 7; `firebase/remoteconfig.template.json`.

---

## 2026-11-28 - App Check strategy

### Judge APK uses the debug App Check provider; the token is supplied via `local.properties`
- **Decision:** The APK built for judges installs `DebugAppCheckProviderFactory` and reads its debug token from `android/local.properties` at build time. The token is never committed (`local.properties` is not tracked). A release build for a Play-distributed app would use Play Integrity.
- **Why:** The docs state Play Integrity by default requires the `PLAY_RECOGNIZED` label, which "Apps not published on Google Play are not eligible to receive" and `LICENSED` only for Play installs. The documented relaxation for non-Play distribution (not requiring those labels, requiring device integrity) is untested on a real sideloaded install, and Play Integrity has a 10,000 calls/day Standard quota. With App Check auto-enforced, a failed attestation would make every AI call fail for judges, so the debug provider is the lower-risk choice for the demo.
- **Trade-off, stated plainly:** anyone who extracts the token from the APK can mint App Check tokens for this project until it is revoked. Mitigation: the project is a demo with synthetic data and a capped Gemini Developer API quota; the token is registered under "Manage debug tokens" and can be deleted after judging. The docs warn "do not ship your debug token or debug build in production builds"; this build is explicitly not production.
- **Evidence:** `plans/2026-11-28-nirikshak.md` (failure modes); `docs/research/android-sdk.md` section 10; `.gitignore` (per-developer config excluded). Whether the token hand-off is wired in `android/` at this moment is **unverified**.

### Web: reCAPTCHA v3 provider on Hosting
- **Decision:** `ReCaptchaV3Provider` with `VITE_RECAPTCHA_SITE_KEY`, `isTokenAutoRefreshEnabled: true`, initialised before the first AI call. Localhost uses `self.FIREBASE_APPCHECK_DEBUG_TOKEN`.
- **Why:** The docs prefer reCAPTCHA Enterprise for new integrations but v3 "is not marked deprecated" and both providers exist in `firebase/app-check`. v3 needs only a site key and no extra Cloud API enablement, which is faster inside the submission window. (The reason for choosing v3 over Enterprise is a schedule judgment, not a documented requirement.) Note ARCHITECTURE.md said reCAPTCHA Enterprise.
- **Evidence:** `docs/research/web-sdk.md` section 8; `web/.env.example` (`VITE_RECAPTCHA_SITE_KEY`).

---

## 2026-11-28 - Repo and data decisions

### `firebase.json` is at the repo root
- **Decision:** `firebase.json` moved from `firebase/` to the repo root; it points to `firebase/firestore.rules`, `firebase/firestore.indexes.json`, `firebase/remoteconfig.template.json` and `web/dist`.
- **Why:** The CLI resolves Firestore paths relative to the directory containing `firebase.json`, and Remote Config's template path is resolved against the current directory, so deploys must run from the directory holding `firebase.json`. Hosting needs to reach `web/dist` without `../`; paths outside the project directory throw.
- **Evidence:** `firebase.json`; `docs/research/web-sdk.md` section 11 (path resolution, read from `firebase-tools@15.37.0` source; not run against a real project).

### Deterministic cloud job ids
- **Decision:** `so_{inspectionId}`, `capa_{batchId}`, `digest_{yyyymmdd}_{shift}`.
- **Why:** An offline client can create the same job twice (retry, reinstall of the queue). A deterministic id makes `set` idempotent, so there is one job per inspection or batch, and the CAPA trigger needs only a single read of `capa_{batchId}`. Claims are transactional (`queued -> running`), so phone and web do not both run a job.
- **Evidence:** `docs/CONTRACT.md` ("cloudJobs" section).

### Contract file and shared test vectors are the cross-platform guarantee
- **Decision:** `docs/CONTRACT.md` fixes enums, the parser, the Validator and the router decision functions. `shared/prompts.json`, `shared/schemas.json` and `shared/test_vectors.json` are single sources; both platforms' unit tests load the same vectors (Android via the `nirikshak.vectors` system property, web via vitest).
- **Why:** Two agents built the two platforms in parallel; without one contract their Firestore shapes and rules would diverge. "If code and this file disagree, fix the code."
- **Evidence:** `docs/CONTRACT.md` header; `android/app/build.gradle.kts` (`nirikshak.vectors` -> `shared/test_vectors.json`); `plans/2026-11-28-nirikshak.md`.

### NO_LOCAL_MODEL: a deferred cloud read
- **Decision:** With no local model and no network, T1 cannot run. The inspection is saved as `NEEDS_REVIEW`, `inferenceSource: NONE`, `routingReason: NO_LOCAL_MODEL`, and job `so_{id}` is queued. At drain time the job re-runs T1 `ONLY_IN_CLOUD` with the stored photo, runs the Validator, and stores the outcome inside `secondOpinion`. The device's original verdict is never overwritten.
- **Why / privacy cost:** This is the only case where a photo goes to the cloud by default-off policy being overridden, because there is no other way to read the pack. It is recorded as `imageSent: true`, and the routing event counts the image, so the ledger's "photos uploaded" stays honest.
- **Evidence:** `docs/CONTRACT.md` ("No local model and offline"), `docs/PRD.md` section 9.

---

## 2026-11-29 - Device availability

### The available Android test phone cannot exercise the on-device path
- **Decision:** The Android on-device path is not claimed as verified. The local-inference demo is carried by Chrome on-device on a capable desktop, unless a Gemini Nano phone is borrowed before recording.
- **Why:** The phone on hand is a Redmi Note 10 on a custom Android 15 ROM, with no AICore (reported by the orchestrator; **not checked from a repo file**). It is not in the supported device lists in the research, and ML Kit's API is not supported on unlocked bootloaders. On this phone the app is expected to run T1 through cloud and show "Cloud (no local model)", which is the documented fallback.
- **Consequence:** `docs/RESULTS.md` will have a cloud row measured on that phone and an on-device row only if a Nano device or Chrome measurement exists. No on-device number is to be invented; the README says so.
- **Evidence:** `docs/RISKS.md` ("No supported phone" mitigation); `docs/research/android-sdk.md` section 8 (device lists, caveats); `CLAUDE.md` ("When blocked").

---

## 2026-11-28 - Project

### Firebase project `nirik-fe193`
- **Decision:** All deploys, App Check registration and seeding target the Firebase project `nirik-fe193`.
- **Evidence:** `.firebaserc`.

## 2026-11-29 — found during the live end-to-end test

**T1 prompt v2 (seal definition), switched by Remote Config.**
Why: on the phone, prompt v1 read a clean label's seal as `UNCLEAR` (so REVIEW) while every printed field was right; the seal instruction was too vague. v2 says what INTACT / DAMAGED / UNCLEAR mean. Both platforms already pick the T1 prompt by `prompt_t1_version`, so the switch was a Remote Config publish, no app release.
Evidence: `shared/prompts.json` (T1.v2), `docs/RESULTS.md` (Android section: same label PASS after the switch).

**SMS regions limited to India.**
Why: Firebase Auth refused even the configured test numbers with error 17006 until an SMS region policy existed. `allowlistOnly: ["IN"]` keeps SMS abuse exposure minimal; test numbers send no SMS.
Evidence: Identity Toolkit admin config `smsRegionConfig`.

**Offline means "no validated non-VPN network".**
Why: the test phone runs Tailscale. With Wi-Fi and mobile data off, the VPN stayed the app's validated default network, so the app never went offline. `Connectivity.kt` now requires a validated network that is not a VPN.
Evidence: `android/app/src/main/java/app/nirikshak/data/Connectivity.kt`.

**A deferred cloud read moves the batch counter.**
Why: on a phone without an on-device model, offline scans are counted as REVIEW and read later in the cloud. If those reads found failures, the batch fail count never rose, so a cluster of offline failures could not trigger a CAPA. The drain now moves one count from review to the cloud verdict and runs the CAPA trigger; the inspection's own verdict is still never overwritten.
Evidence: `CloudJobQueue.kt` (`runSecondOpinion`), `FirestoreRepo.kt` (`moveBatchCount`).

**HTML is served `no-cache`; hashed assets are immutable.**
Why: Firebase Hosting's default caching served a stale pre-rebrand `index.html` after a deploy.
Evidence: `firebase.json` headers.

**Free-tier rate limits are handled, not surfaced.**
Why: `gemini-3.5-flash-lite` allows 15 requests per minute on the free tier; an unpaced 30-label eval hit 429 on 11 labels. Eval runs are paced (4.5 s) and retry once after Google's `retryDelay`; on Android a 429 during inspection defers the read like the no-local-model path, and queued jobs are released without spending an attempt.
Evidence: `web/src/ai/quota.ts`, `android/.../ai/Quota.kt`, `docs/RESULTS.md`.

**Billing stays disabled.**
Why: the founder asked for minimal cost. The project is on Spark with billing disabled, so no call can be charged; quota limits fail closed instead. AI monitoring was left off in the AI Logic setup.

**T6 (Hindi explainer) uses the fast cloud model.**
Why: measured on the same prompt, `gemini-3.8-flash` took 87 s (default thinking) and 56.8 s (thinking LOW; MINIMAL is rejected with 400), while `gemini-3.5-flash-lite` answered in 1.1 s with usable Hindi. The inspector waits for T6, so it now uses `cloud_lite_model_name`. T3 and T4 run in the background queue and keep the stronger `cloud_model_name`.
Evidence: live timings from the console on 2026-11-29; `web/src/ai/tasks.ts`, `android/.../ai/HybridRouter.kt`.

**A deferred cloud read's verdict is shown and used, without overwriting the stored verdict.**
Why: during the recorded end-to-end run (batch `B-MB-2611A`), two packs scanned offline were stored as REVIEW; on reconnect their cloud reads returned FAIL (`not_expired` + `shelf_life`, and `net_qty_match`) and the batch counters moved, but History, the console Feed and the CAPA (T4) input still showed REVIEW, so the CAPA called them "unresolved review flags". Both platforms now compute `resolvedVerdict` (CONTRACT "Resolved verdict", shared vectors `resolvedVerdict`) and use it for display, Feed counts and the T4 input. The device's stored verdict stays unchanged, as the contract requires.
Evidence: Firestore inspections for `B-MB-2611A` on 2026-11-29; `web/src/domain/resolved.ts`, `android/.../data/Contracts.kt`.

**The "Saved offline" note shows only for packs created offline.**
Why: an online scan is `synced == false` for about half a second until Firestore acknowledges the write, so the note flashed "Saved offline. Will sync when the network is back." under an Online header.
