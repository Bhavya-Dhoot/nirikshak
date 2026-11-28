# Firebase AI Logic hybrid inference — Android SDK surface (primary sources)

Researched 2026-11-28. Every claim carries a quoted snippet plus a source URL or inspected file. "NOT FOUND" means I looked and did not find it. Labels: **[doc]** = quoted from a docs page, **[jar]** = read from `javap` on the downloaded AAR, **[inference]** = my reading, confirm before relying on it.

Scratch artifacts (AARs, unzipped jars, saved doc text) are in `C:/Users/DELL/AppData/Local/Temp/claude/ada9750f6166c5a5/bf3473bb-c0cc-42ae-9f46-05c3f859f7d1/scratchpad/research-android/`.

Docs base: `https://firebase.google.com/docs/ai-logic/hybrid/android/get-started` (GS), `.../configuration-options` (CFG), `.../generate-structured-output` (SO). ML Kit: `https://developers.google.com/ml-kit/genai` (MLK), `.../prompt/android/get-started` (MLG).

---

## Recommended pins

```kotlin
// build.gradle.kts (app)
plugins {
    id("com.google.gms.google-services")                     // 4.6.0 (root: version "4.6.0" apply false)
    id("com.google.devtools.ksp") version "2.3.14"           // required for @Generable (hybrid structured output); >= 2.3.6 (see Q1)
    id("org.jetbrains.kotlin.plugin.serialization") version "<match your Kotlin>"
}
dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-ai")                       // BoM -> 18.2.0
    implementation("com.google.firebase:firebase-ai-ondevice:16.0.0-beta08") // NOT in BoM, version required
    ksp("com.google.firebase:firebase-ai-ksp-processor:17.0.0")             // BoM lists it, but `ksp()` configs need explicit pin to be safe
    implementation("com.google.firebase:firebase-firestore")                // BoM -> 27.2.0
    implementation("com.google.firebase:firebase-auth")                     // BoM -> 25.0.0
    implementation("com.google.firebase:firebase-config")                   // BoM -> 24.0.1
    implementation("com.google.firebase:firebase-appcheck-playintegrity")   // BoM -> 20.1.0 (release)
    debugImplementation("com.google.firebase:firebase-appcheck-debug")      // BoM -> 20.1.0 (debug only)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:<latest>")
}
// minSdk >= 26 (firebase-ai-ondevice). compileSdk: no hard floor in AAR metadata (minCompileSdk=1); docs say 28+ (Q1).
```

Maven latest as of 2026-11-28 (read from `dl.google.com/android/maven2/.../maven-metadata.xml`): firebase-bom 35.2.0, firebase-ai 18.2.0, firebase-ai-ondevice 16.0.0-beta08, firebase-firestore 27.2.0, firebase-auth 25.0.0, firebase-config 24.0.1, firebase-appcheck-playintegrity 20.1.0, firebase-appcheck-debug 20.1.0, firebase-ai-ksp-processor 17.0.0, google-services 4.6.0, KSP gradle plugin 2.3.14 (repo1.maven.org).

Cloud model ids (Q9): `gemini-3.8-flash`, `gemini-3.5-flash-lite` both exist and are Stable. Never use any `gemini-2.5-*`.

### Where the assumed shape is wrong or incomplete (details in the numbered sections)

1. `FirebaseAIOnDevice` exposes only `checkStatus()` and `download()`. **`warmUp()` and the base model name are NOT on it** — they live on `model.onDeviceExtension` (`warmUp()`, `getModelName()`), and `onDeviceExtension` also has its own `checkStatus()`/`download()`.
2. There are **two parallel sets of same-named types**: `OnDeviceModelStatus` and `DownloadStatus` in both `com.google.firebase.ai.ondevice` (firebase-ai-ondevice) and `com.google.firebase.ai` (firebase-ai). The official sample uses the `com.google.firebase.ai` ones via `model.onDeviceExtension?.checkStatus()`. Mixing imports will not compile.
3. Hybrid structured output does **not** use `generationConfig.responseSchema`. It uses `model.generateObject(schema, content...)` with a `@Generable` + `@Serializable` Kotlin data class and the KSP processor. Manual `JsonSchema` works only in `ONLY_IN_CLOUD`.
4. `InferenceMode`, `InferenceSource`, `OnDeviceModelOption`, `OnDeviceModelStatus` are **plain final classes with companion constants, not Kotlin enums** (javap) — `when` over them as an expression needs an `else`.
5. BUSY / quota / background are ML Kit **int error codes** on a `GenAiException` buried in the cause chain, not exception classes (Q6).
6. Opt-in is `@OptIn(PublicPreviewAPI::class)` with `RequiresOptIn.Level.ERROR` — it is a compile error without it (Q2).
7. On-device is image+text, **one Bitmap, text mandatory**; ML Kit's own page says up to 10 images but the Firebase SDK doc limits to one (Q5).
8. App Check is auto-enforced for AI Logic since 2026-11-02 — a cloud call (including PREFER_ON_DEVICE falling back) fails without a provider/debug token (Q10).

---

## 1. Gradle coordinates and constraints

### Versions

Evidence (Maven metadata, fetched 2026-11-28, `https://dl.google.com/android/maven2/com/google/firebase/<artifact>/maven-metadata.xml`):
- `firebase-ai-ondevice`: `<release>16.0.0-beta08</release>` `<lastUpdated>20261111145151`. Versions list: 16.0.0-beta01 … 16.0.0-beta08.
- `firebase-ai`: `<release>18.2.0</release>` (prior: 18.1.0, 18.0.0, 17.17.0).
- `firebase-bom`: `<release>35.2.0</release>`.
- `firebase-firestore` 27.2.0, `firebase-auth` 25.0.0, `firebase-config` 24.0.1, `firebase-appcheck-playintegrity` 20.1.0, `firebase-appcheck-debug` 20.1.0.
- `com.google.gms:google-services` `<release>4.6.0</release>` (`https://dl.google.com/android/maven2/com/google/gms/google-services/maven-metadata.xml`).

BoM contents (read `https://dl.google.com/android/maven2/com/google/firebase/firebase-bom/35.2.0/firebase-bom-35.2.0.pom`): lists `firebase-ai` 18.2.0, `firebase-ai-ksp-processor` 17.0.0, `firebase-appcheck-debug` 20.1.0, `firebase-appcheck-playintegrity` 20.1.0, `firebase-auth` 25.0.0, `firebase-config` 24.0.1, `firebase-firestore` 27.2.0, `firebase-analytics` 24.0.0. A grep for `firebase-ai-ondevice` in the BoM pom returned 0 matches.

**Is on-device in the BoM? No.** [doc] GS code comment: `// Note that the on-device SDK is not yet included in the Firebase Android BoM` followed by `implementation("com.google.firebase:firebase-ai-ondevice:16.0.0-beta08")`. [jar] BoM pom confirms absence.

Doc pins (GS, Step 2): `implementation("com.google.firebase:firebase-ai:18.2.0")`, `implementation("com.google.firebase:firebase-ai-ondevice:16.0.0-beta08")`, `implementation("com.google.firebase:firebase-appcheck-debug:20.1.0")`. SO: `ksp("com.google.firebase:firebase-ai-ksp-processor:17.0.0")`, plugins `id("com.google.devtools.ksp") version "LATEST_VERSION"` and `id("org.jetbrains.kotlin.plugin.serialization") version "LATEST_VERSION"` (the docs give no concrete versions).

google-services: [doc] `https://firebase.google.com/docs/android/setup`: `id("com.google.gms.google-services") version "4.6.0" apply false` (root) and `id("com.google.gms.google-services")` (module).

Do **not** pin from the android/ai-samples catalog: its `libs.versions.toml` has `firebaseAiOndevice = "16.0.0-beta02"`, `firebaseBom = "34.14.0"`, `kotlin = "2.1.0"`, `ksp = "2.1.0-1.0.29"`, `agp = "8.8.2"` — stale relative to Maven (https://raw.githubusercontent.com/android/ai-samples/main/ai-sample-catalog/gradle/libs.versions.toml).

### minSdk / compileSdk / Kotlin

- [doc] GS: "The firebase-ai-ondevice library transitively includes the Prompt API from ML Kit and requires that your Android project target at minimum API level 26 (whereas the firebase-ai library only requires at minimum level 24)."
- [jar] `firebase-ai-ondevice-16.0.0-beta08.aar` `AndroidManifest.xml`: `<uses-sdk android:minSdkVersion="26" />`. `firebase-ai-18.2.0.aar`: `minSdkVersion="24"`. `genai-prompt-1.0.0-beta5.aar`: `minSdkVersion="26" targetSdkVersion="35"`. `firebase-config-24.0.1`: minSdk 24.
- [doc] general Firebase Android setup (`https://firebase.google.com/docs/android/setup`): "Targets API level 24 (Nougat)", "com.android.tools.build:gradle v7.3.0 or later", "compileSdkVersion 28 or later".
- [jar] `aar-metadata.properties` of firebase-ai and firebase-ai-ondevice: `minCompileSdk=1`, `minAndroidGradlePluginVersion=1.0.0` (no AAR-enforced floor).
- Reference sample (https://raw.githubusercontent.com/android/ai-samples/main/ai-sample-catalog/samples/gemini-hybrid/build.gradle.kts): `compileSdk = 36`, `minSdk = 26`, `JavaVersion.VERSION_17`, `jvmTarget = "17"`.
- Kotlin: **no docs statement found** (NOT FOUND). Jar evidence: `firebase-ai` and `firebase-ai-ondevice` POMs depend on `kotlin-stdlib 2.1.21`; `firebase-ai-ondevice` classes have Kotlin metadata `mv=[2,1,0]`. But the transitive runtime dep `com.google.mlkit:genai-prompt:1.0.0-beta5` POM depends on `kotlin-stdlib 2.4.0` and its classes carry metadata `mv=[2,4,0]` (`javap -v` on `com.google.mlkit.genai.prompt.Generation`). **[inference]** a Kotlin Gradle plugin older than ~2.3 may fail reading `genai-prompt` metadata if you reference ML Kit types directly; staying on Kotlin >= 2.3 avoids the risk. Not verified by a compile.
- KSP: [jar] `firebase-ai-ksp-processor-17.0.0.pom` runtime-depends on `symbol-processing-api 2.3.6`; ML Kit doc says "KSP plugin version 2.3.6 or higher". Latest KSP gradle plugin on Maven Central: 2.3.14. **[inference]** use KSP >= 2.3.6 (the new KSP2 versioning is independent of the Kotlin version).
- `genai-prompt`/`genai-common` are `runtime` scope in the `firebase-ai-ondevice` POM, so `com.google.mlkit.genai.common.GenAiException` is **not on your compile classpath** unless you add `implementation("com.google.mlkit:genai-common:1.0.0-beta5")` yourself (Q6). [jar] `firebase-ai-ondevice-16.0.0-beta08.pom`.

---

## 2. Building a hybrid GenerativeModel

### Verified signatures [jar] (`firebase-ai-18.2.0.aar` classes.jar)

```
FirebaseAI.generativeModel(String modelName, GenerationConfig, List<SafetySetting>, List<Tool>, ToolConfig, Content systemInstruction, RequestOptions, OnDeviceConfig)
OnDeviceConfig(InferenceMode mode, Integer maxOutputTokens, Float temperature, Integer topK, Integer seed, int candidateCount, OnDeviceModelOption modelOption, Boolean enableThinking)
InferenceMode        { PREFER_ON_DEVICE, PREFER_IN_CLOUD, ONLY_ON_DEVICE, ONLY_IN_CLOUD }   // class with static fields
OnDeviceModelOption  { STABLE, PREVIEW, PREVIEW_FAST }                                      // class with static fields
com.google.firebase.ai.ai(Firebase, FirebaseApp, GenerativeBackend[, boolean useLimitedUseAppCheckTokens])
GenerativeBackend.googleAI()   GenerativeBackend.agentPlatform([location])
```

Kotlin named parameters confirmed from Kotlin metadata strings: `modelOption`, `maxOutputTokens`, `enableThinking`, `useLimitedUseAppCheckTokens`.

### Doc sample [doc] (GS Step 5)

```kotlin
// Using this SDK to access on-device inference is an Experimental release and requires opt-in
@OptIn(PublicPreviewAPI::class)
val model = Firebase.ai(backend = GenerativeBackend.googleAI())
    .generativeModel(
        modelName = "CLOUD_MODEL_NAME",
        onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)
    )
```
Imports [doc] (SO page): `com.google.firebase.Firebase`, `com.google.firebase.ai.type.GenerativeBackend`, `com.google.firebase.ai.InferenceMode`, `com.google.firebase.ai.OnDeviceConfig`, `com.google.firebase.ai.ai`, plus `com.google.firebase.ai.type.PublicPreviewAPI` (snippets repo `HybridInferenceSnippets.kt`, https://raw.githubusercontent.com/android/snippets/main/ai/src/main/java/com/example/snippets/ai/HybridInferenceSnippets.kt).

So the assumed `Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(modelName=..., onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE), generationConfig=...)` **is correct**.

### Mode semantics [doc] (CFG)
- "PREFER_ON_DEVICE: Attempt to use the on-device model if it's available and supports the type of request. Otherwise, log an error on the device and then automatically fall back to the cloud-hosted model."
- "ONLY_ON_DEVICE: ... Otherwise, throw an exception."
- "PREFER_IN_CLOUD: Attempt to use the cloud-hosted model if the device is online and if the model is available. If the device is offline, fall back to the on-device model. In all other failure cases, throw an exception."
- "ONLY_IN_CLOUD: ... Otherwise, throw an exception."
- [jar, inference from bytecode of `GenerativeModel$Builder.getModelProvider` / `FallbackGenerativeModelProvider`] PREFER_ON_DEVICE builds `Fallback(onDevice -> cloud, shouldFallbackInException=true)`; PREFER_IN_CLOUD builds `Fallback(cloud -> onDevice, precondition = network connectivity check, shouldFallbackInException=false)`. Fallback catches `FirebaseAIException`/`FirebaseAIOnDeviceException` and logs `Log.w`.

### Model category selection [doc] (CFG "Specify a model to use")
"Categories are a combination of release stage and performance characteristics."
- `STABLE`: "The latest stable on-device model. ... Default setting for the on-device model if no OnDeviceModelOption is specified."
- `PREVIEW`: "The latest preview on-device model with full performance capabilities. ... Gemini Nano 4 Full [Preview] (nano-v4-full, which is based on Gemma 4 E4B)."
- `PREVIEW_FAST`: "The latest preview on-device model that's fast. ... Gemini Nano 4 Fast [Preview] (nano-v4-fast, which is based on Gemma 4 E2B)."
- "Important: To use a preview on-device model, review the prerequisites and enrollment instructions for the developer preview in the AICore Developer Preview guide."
- Code: `OnDeviceConfig(mode = ..., modelOption = OnDeviceModelOption.PREVIEW)`. The cloud model name is **required** for PREFER_ON_DEVICE / PREFER_IN_CLOUD / ONLY_IN_CLOUD: "The SDK does not have a default cloud-hosted model."
- On-device config params [doc]: "On-device models: Set the configuration using onDeviceConfig"; cloud: `generationConfig`. "The configuration is maintained for the lifetime of the instance." Example: `OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE, maxOutputTokens = 200)`. `enableThinking` exists in the jar but is not shown in these pages.

### Opt-in annotation
- [doc] `@OptIn(PublicPreviewAPI::class)` (import `com.google.firebase.ai.type.PublicPreviewAPI`).
- [jar] `PublicPreviewAPI` is `@RequiresOptIn(level = ERROR)`; annotated types include `InferenceMode`, `InferenceSource`, `OnDeviceConfig`, `OnDeviceModelOption`, `OnDeviceModelStatus`, `OnDeviceExtension`, `com.google.firebase.ai.DownloadStatus`, and the `GenerativeModel.onDeviceExtension` getter. `com.google.firebase.ai.ondevice.FirebaseAIOnDevice` itself has no `PublicPreviewAPI` annotation (javap -v count 0), but its own status classes do not carry it either — opt-in is required whenever you touch the annotated types.
- Experimental status [doc, GS]: "Using the Firebase AI Logic SDK to build hybrid experiences is an Experimental feature (and the Prompt API from ML Kit is in beta), which means that this feature isn't subject to any SLA or deprecation policy and could change in backwards-incompatible ways."

### [jar] if `firebase-ai-ondevice` is absent
`com.google.firebase.ai.generativemodel.MissingOnDeviceGenerativeModelProvider` exists with message "On-device model is not available" — **[inference]** PREFER_ON_DEVICE then falls back to cloud; ONLY_ON_DEVICE throws.

---

## 3. Reading where a response ran

[doc] CFG: "This information is provided by the inferenceSource property of each response. When you access this property, the returned value will be either ON_DEVICE or IN_CLOUD." Code: `print("You used: ${result.response.inferenceSource}")`.

[jar] `GenerateContentResponse.getInferenceSource(): com.google.firebase.ai.InferenceSource`; `InferenceSource` is a class with static `ON_DEVICE` and `IN_CLOUD` (has `toString/equals/hashCode`; **not a Kotlin enum**). Package `com.google.firebase.ai.InferenceSource`.

[doc sample code] https://raw.githubusercontent.com/android/ai-samples/main/ai-sample-catalog/samples/gemini-hybrid/src/main/java/com/android/ai/samples/geminihybrid/GeminiHybridViewModel.kt: `val isCloud = chunk.inferenceSource == InferenceSource.IN_CLOUD` (per streamed chunk).

For `generateObject`, [jar] `GenerateObjectResponse<T>.getResponse(): GenerateContentResponse` → read `obj.response.inferenceSource`.

---

## 4. Model lifecycle

Two entry points exist, both real [jar].

### A. `FirebaseAIOnDevice` object (docs' choice) — artifact `firebase-ai-ondevice`, package `com.google.firebase.ai.ondevice`
```
object FirebaseAIOnDevice {
  suspend fun checkStatus(): com.google.firebase.ai.ondevice.OnDeviceModelStatus
  fun download(): Flow<com.google.firebase.ai.ondevice.DownloadStatus>
}
OnDeviceModelStatus { UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE }
DownloadStatus (abstract) -> DownloadStarted(bytesToDownload: Long)
                          -> DownloadInProgress(totalBytesDownloaded: Long)
                          -> DownloadCompleted
                          -> DownloadFailed(exception: FirebaseAIOnDeviceException)
```
[doc] GS Step 4 code: `val status = FirebaseAIOnDevice.checkStatus()` / `when (status) { OnDeviceModelStatus.UNAVAILABLE -> ... DOWNLOADABLE -> FirebaseAIOnDevice.download().collect { status -> when (status) { is DownloadStatus.DownloadStarted -> ... status.bytesToDownload; is DownloadStatus.DownloadInProgress -> ... status.totalBytesDownloaded; is DownloadStatus.DownloadCompleted; is DownloadStatus.DownloadFailed } } ... DOWNLOADING ... AVAILABLE }`.
Doc notes: "If the on-device model is not available when an on-device inference request is made, the SDK will not automatically trigger the download of the on-device model." "AICore ... manages for you which model and version is downloaded ... the device will only have one model downloaded, so if another app on the device has previously successfully downloaded the on-device model, then this check will return that the model is available." "Checking for, downloading, and warming up the model is not yet available for Java."

### B. `model.onDeviceExtension` — artifact `firebase-ai`, package `com.google.firebase.ai` (used by the official sample)
```
class OnDeviceExtension {
  suspend fun checkStatus(): com.google.firebase.ai.OnDeviceModelStatus
  fun download(): Flow<com.google.firebase.ai.DownloadStatus>
  suspend fun warmUp()
  suspend fun getModelName(): String          // delegates to ML Kit GenerativeModel.getBaseModelName()
}
GenerativeModel.onDeviceExtension   // @PublicPreviewAPI; sample uses it null-safely: model.onDeviceExtension?.checkStatus()
```
Sample [doc/code] (ai-samples `GeminiHybridViewModel.kt`): `val status = model.onDeviceExtension?.checkStatus()` / `val isAvailable = status == OnDeviceModelStatus.AVAILABLE` with `import com.google.firebase.ai.OnDeviceModelStatus`. This path respects the model category you configured (it is per-model), so use it to check `PREVIEW`/`PREVIEW_FAST` availability. **[inference]** `FirebaseAIOnDevice` is global/default-model, so for non-STABLE options prefer B.

### Warm-up [doc] GS "Latency optimization"
"To optimize for the first inference call, you can have your app call onDeviceExtension?.warmUp() (currently available for Kotlin only). This loads the on-device model into memory and initializes runtime components."

### Base model name/version
- [jar] `OnDeviceExtension.getModelName()` → `getBaseModelName`. Return format NOT FOUND in Firebase docs (not exercised on a device). ML Kit mentions "To check the active model version on a device, see Retrieve Gemini Nano version" (MLK).

### Status semantics [doc] (MLG, ML Kit)
"Gemini Nano not supported on this device or device hasn't fetched the latest configuration to support it" (UNAVAILABLE); "Gemini Nano can be downloaded on this device, but is not currently downloaded" (DOWNLOADABLE). ML Kit `FeatureStatus` ints [jar]: UNAVAILABLE=0, DOWNLOADABLE=1, DOWNLOADING=2, AVAILABLE=3.
Setup race [doc, MLG]: "When a device is just setup (including reset), or the AICore app is just reset ... the AICore app may not have enough time to finish initialization ... Make sure to call checkFeatureStatus() or checkStatus() first before showing any related UI".

---

## 5. On-device capabilities and limits

All [doc] GS "Use cases and supported capabilities" unless noted:
- "On-device inference only supports single-turn text generation (not chat) (with streaming or non-streaming output), specifically ... Generating text from text-only input. Generating text from text-and-image input, specifically a single Bitmap image as input. Generating structured output, including JSON and enums."
- **Image + text together: YES.** Constraints: "up to one image file (Bitmap only)"; "Generating text from image-only file input. For on-device inference, you must provide text as part of the multimodal request." "Generating text from more than one image file input" → falls back to cloud; ONLY_ON_DEVICE throws. Conflict note: ML Kit says "You can bundle up to 10 images in the same request" (MLG), but the Firebase SDK doc restricts to one Bitmap; treat one as the SDK limit.
- Unsupported inputs (fall back / throw in ONLY_ON_DEVICE): non-Bitmap images, audio, video, documents/PDFs, `fileData` URLs.
- **Structured output on-device: YES, but only via the `generateObject` + `@Generable` path.** [doc] SO: "Generating structured output (like JSON and enums) is supported for both on-device and cloud-hosted inference." "For on-device and hybrid inference (ONLY_ON_DEVICE, PREFER_ON_DEVICE, and PREFER_IN_CLOUD): Requires using the @Generable annotation on a Kotlin data class with the KSP processor; manual schemas and direct enum class annotations are not supported." "On-device inference does not support manual schemas or root-level enum schemas, so you must use KSP annotations (@Generable) on a data class that wraps the enum." If a hybrid request falls back to cloud: "the SDK automatically sets the responseMimeType to application/json and passes the schema to the cloud-hosted Gemini model." Kotlin only.
  - `generationConfig`/`responseSchema` is a cloud-model knob ([jar] `GenerationConfig` has `responseSchema`/`responseMimeType`) and is not documented for the on-device path. NOT FOUND for hybrid use; use `generateObject`.
  - ML Kit's own structured-output page is "alpha"; types: String (description, enumValues), Double/Float, Int/Long (min/max), Boolean, `List<T>`, nested `@Generable`. "Circular dependencies between nested @Generable classes" are not supported (MLK structured-output page). ProGuard: "ProGuard might interfere with the parsing of your annotated class. Add your annotated class to your keep rules".
- **Input limit:** "The maximum token limit for the entire on-device inference request is 4000 tokens. If your requests might exceed this limit, then make sure to configure an inference mode that can use a cloud-hosted model." and "Sending requests that exceed 4000 tokens (or approximately 3000 English words): Can fall back to the cloud-hosted model; however, ONLY_ON_DEVICE mode will throw an exception."
- **Output ceiling:** NOT FOUND as a hard number. Firebase: "We recommend avoiding on-device inference use cases that require long output (more than 256 tokens)." ML Kit: "Use cases that require long output (more than 4K tokens) should be avoided." (two different recommendations; neither is an enforced cap). `OnDeviceConfig.maxOutputTokens` is settable.
- **Languages:** "Only English and Korean have been validated for on-device inference."
- Not supported on-device: image generation, multi-turn chat ("on-device inference concatenates the prompt history into a single text prompt ... we recommend using ONLY_IN_CLOUD mode"; no automatic fallback), tools/function calling/code execution/URL context/Grounding ("Does not automatically fall back"). Not supported in hybrid at all: Live API, server prompt templates, count tokens ("Count tokens shouldn't be relied upon").
- Monitoring: "AI monitoring in the Firebase console does not show any data for on-device inference".
- [jar] `OnDeviceGenerativeModelProvider` strings confirm: "Function calling is not available on the on-device model", "Thinking mode is not available on the on-device model", "Tools other than function calling are not supported on the on-device model", "On-device model does not support multiple prompts, concatenating them instead", "Prompt is empty".

---

## 6. On-device errors

Firebase wrapper classes [jar] (package `com.google.firebase.ai.type`, all extend `FirebaseAIException : RuntimeException`):
- `FirebaseAIOnDeviceNotAvailableException`
- `FirebaseAIOnDeviceInvalidRequestException`
- `FirebaseAIOnDeviceUnknownException`
(inner interop types: `com.google.firebase.ai.ondevice.interop.FirebaseAIOnDevice{NotAvailable,InvalidRequest,Unknown}Exception`, base `FirebaseAIOnDeviceException : RuntimeException`.)

**BUSY, quota, background are not classes.** [doc, GS] "AICore ... enforces an inference quota per app. Making too many API requests in a short period will result in an ErrorCode.BUSY response. ... consider using exponential backoff ... ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED can be returned if an app exceeds a long-duration quota (for example, daily quota)." [doc, MLK] "GenAI API inference is permitted only when the app is the top foreground application. Using the API when the app is not in the foreground, including using a foreground service, will result in an ErrorCode.BACKGROUND_USE_BLOCKED response."

`com.google.mlkit.genai.common.GenAiException` (extends `Exception`) with `getErrorCode(): Int`, `ErrorCode` constants [jar `genai-common-1.0.0-beta5`]:
`UNKNOWN=0, REQUEST_PROCESSING_ERROR=4, CANCELLED=7, NOT_AVAILABLE=8, BUSY=9, RESPONSE_PROCESSING_ERROR=11, REQUEST_TOO_LARGE=12, RESPONSE_GENERATION_ERROR=15, NOT_SUPPORTED=16, PER_APP_BATTERY_USE_QUOTA_EXCEEDED=27, BACKGROUND_USE_BLOCKED=30, NOT_ENOUGH_DISK_SPACE=501, NEEDS_SYSTEM_UPDATE=604, REQUEST_TOO_SMALL=-100, AICORE_INCOMPATIBLE=-101, INVALID_INPUT_IMAGE=-102, CACHE_PROCESSING_ERROR=-103, STRUCTURED_OUTPUT_REQUEST_ERROR=-104, STRUCTURED_OUTPUT_RESPONSE_ERROR=-105, STRUCTURED_OUTPUT_MAX_TOKENS_ERROR=-106, AUDIO_BUFFER_OVERFLOW=-107, MAX_TURNS_EXCEEDED=-112`. Also `getRetryDelay(): java.time.Duration`.

Mapping [jar] (`firebase-ai-ondevice` `GenerativeModelImpl.getMappingException`, `lookupswitch`):
- → `InvalidRequest`: -102 INVALID_INPUT_IMAGE, -100 REQUEST_TOO_SMALL, 12 REQUEST_TOO_LARGE
- → `NotAvailable`: -101 AICORE_INCOMPATIBLE, 8 NOT_AVAILABLE, 604 NEEDS_SYSTEM_UPDATE
- → **`Unknown` (everything else, including 9 BUSY, 27 quota, 30 BACKGROUND_USE_BLOCKED, and the -104..-106 structured-output errors)**
- non-GenAiException → `Unknown("Unknown exception")`

Cause chain [jar]: public `FirebaseAIOnDeviceUnknownException(interopException)` calls `FirebaseAIException(message, interopException)`; interop `FirebaseAIOnDeviceUnknownException(message, cause)` is constructed with the `GenAiException` as cause. So walk `generateException.cause` (twice) until `is GenAiException`, then read `.errorCode`. **Add `com.google.mlkit:genai-common` as a direct dependency** to reference that type (runtime-only transitive in the POM). Not verified on a device.

Fallback behaviour [jar-inference]: under PREFER_ON_DEVICE the fallback provider is built with `shouldFallbackInException=true`, so a thrown `FirebaseAIException` (incl. BUSY / BACKGROUND_USE_BLOCKED wrapped as Unknown) triggers cloud fallback. Under ONLY_ON_DEVICE it surfaces to your code. Under PREFER_IN_CLOUD only offline triggers on-device.

Other setup errors [doc, MLG]: "AICore failed with error type 4-CONNECTION_ERROR and error code 601-BINDING_FAILURE", "606-FEATURE_NOT_FOUND ... if the device's bootloader is unlocked, you'll also see this error—this API does not support devices with unlocked bootloaders", "1-DOWNLOAD_ERROR ... Unable to resolve host".

---

## 7. Foreground-only?

**Yes.** [doc, GS] "Your app can only run on-device inference when it's in the foreground." [doc, MLK "Background usage"] "GenAI API inference is permitted only when the app is the top foreground application. Using the API when the app is not in the foreground, including using a foreground service, will result in an ErrorCode.BACKGROUND_USE_BLOCKED response."

From a background service: AICore returns `BACKGROUND_USE_BLOCKED` (code 30), surfaced as `FirebaseAIOnDeviceUnknownException`. With PREFER_ON_DEVICE the [jar] bytecode shows it falls back to cloud (needs network + App Check); with ONLY_ON_DEVICE it throws. A foreground service does not count as foreground. Cloud inference has no foreground restriction (NOT FOUND any such restriction in docs).

---

## 8. Supported devices (as documented)

[doc, GS] "on-device inference via Firebase AI Logic is supported for Android apps using Firebase AI Logic SDK v17.10.0+ (BoM v34.10.0+) and running on specific devices." Device list lives in ML Kit: https://developers.google.com/ml-kit/genai ("Custom generation and agent device support"; fetched 2026-11-28):
- **Gemini Nano 2:** POCO (F7 Ultra, F8 Pro, F8 Ultra, X7 Pro, X8 Pro), realme GT 7, Redmi Turbo 5, vivo (T4 Ultra, X200 FE), Xiaomi (Leitzphone, 15, 15T, 15 Ultra, 17, 17T, 17 Ultra).
- **Gemini Nano 3:** Acer/ASUS/HP/Lenovo/Dell Googlebooks, Google Pixel 9 / 9 Pro / 9 Pro XL / 9 Pro Fold, OPPO Reno 14 Pro 5G, Reno 15 Pro / Pro Mini / Pro Max, Reno 16 Pro 5G, realme GT 7T.
- **Gemini Nano 4:** Google Pixel 10 and Pixel 11 families (incl. Pro / Pro XL / Pro Fold), Samsung Galaxy S25 / S25+ / S25 Edge / S25 Ultra / S26 / S26+ / S26 FE / S26 Ultra, Z Flip7/8, Z Fold7/8, Fold8 Ultra, Z TriFold, Tab S12+/Ultra; Honor, iQOO 13/15, Motorola (Edge 70 Pro/Pro+, Razr 60 Ultra, Razr Ultra 2025, Razr Fold, Signature), OnePlus 13/13s/15/15R/Pad 3, OPPO Find N5/N6/X8/X9/X10 lines, POCO F9 Pro/X8 Pro Max, realme GT 7 Pro/GT 8 Pro, Sharp AQUOS R11, Sony Xperia 1 VIII, many vivo X200/X300/X500/Fold, Xiaomi 15T Pro/17T Pro/Pad Mini, Lenovo tablets. (I summarised; full list is at the URL above.)
- Caveats [doc]: "Model availability and version may vary depending on the device's RAM configuration, OS version, and AICore update status." "This API is not supported on devices with an unlocked bootloader." Preview categories only on devices enrolled per the AICore Developer Preview guide (https://developers.google.com/ml-kit/genai/aicore-dev-preview, not fetched).

---

## 9. Cloud model ids (Gemini Developer API backend)

Source: https://firebase.google.com/docs/ai-logic/models (fetched 2026-11-28) and https://ai.google.dev/gemini-api/docs/models (fetched; 301 followed).

Banner [doc]: "Gemini 2.5 models are deprecated or shut down. ... For the Gemini Developer API, starting December 1, 2026, requests to the general-use Gemini 2.5 Flash and Pro models will be automatically routed to newer models ... To avoid service disruptions, update to a newer model (like gemini-4-hydrogen, gemini-3.8-flash, gemini-3.5-flash-lite, or gemini-nano-banana-2.1)."

**`gemini-3.8-flash` exists** — "Release date: September 2, 2026 / Release stage: Stable / Shutdown date: ---". Card: "Gemini 3.8 Flash — Frontier-class performance model that rivals larger models at a fraction of the cost. (billing not required)".
**`gemini-3.5-flash-lite` exists** — "Release date: July 21, 2026 / Release stage: Stable / Shutdown date: ---". Card: "High-volume, cost-sensitive workhorse model ... (billing not required)". There is **no `gemini-3.8-flash-lite`** for text (only `gemini-3.8-flash-lite-tts`); closest flash-lite is `gemini-3.5-flash-lite`.

Other general-use ids from the Firebase table: `gemini-4-hydrogen` (Stable, 2026-11-12, billing not required), `gemini-4-neon` (billing required), `gemini-4-carbon` (billing required), `gemini-4-argon`; `gemini-3.7-flash` (Gemini Developer API: "Requests routed to gemini-3.8-flash", shutdown 2027-01-28); `gemini-3.6-flash`; `gemini-3.5-flash` (Developer API: "Requests routed to gemini-3.6-flash"); `gemini-3.1-flash-lite`; `gemini-3.1-pro-preview` (Preview, replacement gemini-4-hydrogen). Image: `gemini-nano-banana-2.1`, `gemini-3.1-flash-image`, `gemini-3.1-flash-lite-image`, `gemini-3-pro-image` (billing required). TTS: `gemini-3.8-flash-tts`, `gemini-3.8-flash-lite-tts`.

Avoid (2.5): `gemini-2.5-pro` and `gemini-2.5-flash` ("Requests routed to gemini-3.8-flash / gemini-3.5-flash-lite (starting December 1, 2026)"), `gemini-2.5-flash-lite`.

Caution: the android/snippets sample `HybridInferenceSnippets.kt` (commit 33de3a2, 2026-08-04) uses `gemini-3.5-flash`, which the Firebase table says is routed to `gemini-3.6-flash`; do not copy it. The android/ai-samples hybrid sample uses `gemini-3.5-flash-lite` (commit 52f994e, 2026-09-26).

Suggested picks (**[inference]**): flash = `gemini-3.8-flash`, flash-lite = `gemini-3.5-flash-lite` (both Stable, no billing required on Developer API). Input/output limits for Gemini 3.x Flash/Flash-Lite on this table: input 1,048,576 tokens, output 65,536; 7 MB per base64 image; request total 20 MB ("The total request size limit is 20 MB.").

---

## 10. App Check on Android

### Enforcement status [doc]
"On November 2, 2026, Firebase automatically enforced App Check for Firebase AI Logic in all projects." (https://firebase.google.com/docs/ai-logic/app-check). FAQ: delayed auto-enforcement can be pushed only until Jan 21, 2027; "Temporarily unenforce App Check ... strongly NOT recommended". Hybrid cloud fallback goes through the same gateway, so it needs a token.

### Release — Play Integrity
[doc] https://firebase.google.com/docs/app-check/android/play-integrity-provider
```kotlin
// dependency: implementation("com.google.firebase:firebase-appcheck-playintegrity")  (BoM 35.2.0 -> 20.1.0)
Firebase.initialize(context = this)
Firebase.appCheck.installAppCheckProviderFactory(
    PlayIntegrityAppCheckProviderFactory.getInstance(),
)
```
"Add the following initialization code to your app so that it runs before you use any other Firebase SDKs". Setup: link the Play Console app to the Firebase Cloud project (must be an Owner of the project), then in Firebase console App Check > Apps register the app with "the SHA-256 fingerprint of your app's signing certificate". Token TTL 30 min to 7 days (default 1 hour). "Play Integrity has a daily quota of 10,000 calls for its Standard API usage tier" (https://firebase.google.com/docs/app-check).

### Debug provider
[doc] https://firebase.google.com/docs/app-check/android/debug-provider and GS Step 3
```kotlin
// dependency: debugImplementation("com.google.firebase:firebase-appcheck-debug")
Firebase.initialize(context = this)
Firebase.appCheck.installAppCheckProviderFactory(
    DebugAppCheckProviderFactory.getInstance(),
)
```
Registering: run the debug build; "Look for the App Check debug token in your logs. For example: D DebugAppCheckProvider: Enter this debug secret into the allow list in the Firebase Console for your project: 123a4567-b89c-12d3-e456-789012345678". Then Firebase console > Security > App Check > Apps tab > app overflow menu > **Manage debug tokens** > register it. CI: create a token in the same dialog and expose it as a secret env var (doc example name `APP_CHECK_DEBUG_TOKEN_FROM_CI`). Warning: "Keep your debug token and debug build private. ... do not ship your debug token or debug build in production builds."
Imports (**inferred from package layout**, not shown in the doc): `com.google.firebase.appcheck.appCheck`, `com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory`, `com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory`. Verify against the AARs before use (I did not javap the appcheck AARs).
Pattern: put the install call in a `debug`/`release` source-set split (e.g. `src/debug/.../AppCheckInit.kt` vs `src/release/...`) so the debug factory and dependency never ship in release.

### Limited-use tokens (replay protection)
[doc] AI Logic App Check page: Android requires "Android BoM v34.14.0+ (App Check v19.1.0+)". Code:
```kotlin
val ai = Firebase.ai(
  backend = GenerativeBackend.googleAI(),
  useLimitedUseAppCheckTokens = true
)
```
[jar] confirmed: `FirebaseAIKt.ai(Firebase, FirebaseApp, GenerativeBackend, boolean)` with Kotlin param name `useLimitedUseAppCheckTokens`. Doc caveats: limited-use tokens have "a TTL of only 5 minutes", "the SDK will still generate a new token for each request", not cached, add latency/possible cost; "Enforce replay protection" is a separate console step ("Monitoring only" or "Enforced"); enforcing immediately blocks older app versions.

### Does Play Integrity work for an APK sideloaded from a GitHub release? — **Conditional, not a flat yes/no**
- [doc] "The Play Integrity provider supports Android apps that are published on Google Play, outside Google Play, or both."
- [doc] Defaults break sideloading: "By default, App Check requires the PLAY_RECOGNIZED app recognition label. Apps not published on Google Play are not eligible to receive this label." and "By default, App Check doesn't require the LICENSED app licensing label. Only users who have installed or updated your app directly from Google Play are eligible to receive this label."
- [doc] Documented configuration for non-Play distribution — table in the Play Integrity page, row "Exclusively outside Google Play": PLAY_RECOGNIZED "Not required", LICENSED "Not required", minimum device integrity "Device integrity". Row "On Google Play and outside Google Play": PLAY_RECOGNIZED "Required"?? — as printed: `Required | Not required | Don't explicitly check device integrity level` is the "Exclusively on Google Play"? **Caution: my text extraction flattened the table; re-read the console table in the docs UI before choosing.** The extracted rows read: Exclusively on Google Play: Required / Required / Don't explicitly check; Exclusively outside Google Play: Not required / Not required / Device integrity; On Google Play and outside: Required / Not required / Don't explicitly check. (Column order PLAY_RECOGNIZED, LICENSED, min device integrity. The "Required" in the third row's PLAY_RECOGNIZED cell looks inconsistent with the sentence that non-Play apps cannot be PLAY_RECOGNIZED; treat that cell as unverified.)
- [doc] Setting lives in "App Check > Apps tab" per registered app: relax PLAY_RECOGNIZED and LICENSED, require "Device integrity" (`MEETS_DEVICE_INTEGRITY`: "All apps are automatically eligible to receive this label").
- [doc] Play Integrity verdicts (https://developer.android.com/google/play/integrity/verdicts): `appLicensingVerdict` "UNLICENSED ... when, for example, the user sideloads your app"; `appRecognitionVerdict` `UNRECOGNIZED_VERSION` "The certificate or package name does not match Google Play records."
- Prereqs the doc still lists: linking the Play Console app/Cloud project, and registering the app with the SHA-256 of **the signing certificate of the APK you actually ship** (the GitHub-release signing key; if you also upload to Play with Play App Signing, the two certificates differ — NOT FOUND in the docs how to register two fingerprints for one package; **[inference]** register both if both are used).
- **[inference / not tested]** I could not test a real sideloaded install. The docs describe the setting that is supposed to allow it; confirm with a real device before promising testers it works. Also remember the 10,000 calls/day Standard-tier quota.

### What do the docs recommend for distributing to testers?
**NOT FOUND.** No page I fetched (App Check Play Integrity page, debug page, AI Logic App Check page, AI Logic FAQ, production checklist) recommends a tester-distribution channel (Firebase App Distribution, internal testing, etc.). The only documented tester path is: per-device debug provider token (debug build, registered under Manage debug tokens; keep private; don't ship) or a custom provider ("If your use case requires Play Integrity features not implemented by App Check, or if you want to use App Check with your own custom provider, see Implement a custom App Check provider").
The AI Logic production checklist states: "Android (Play Integrity or reCAPTCHA Enterprise)" as the production attestation options (https://firebase.google.com/docs/ai-logic/production-checklist). reCAPTCHA Enterprise on Android is listed but its Android setup was not fetched (NOT FOUND here).

---

## 11. Remote Config on Android

Source: https://firebase.google.com/docs/remote-config/android/get-started and https://firebase.google.com/docs/remote-config/real-time ; API checked in `firebase-config-24.0.1.aar` [jar].

Dependencies [doc]: `implementation(platform("com.google.firebase:firebase-bom:35.2.0")); implementation("com.google.firebase:firebase-config"); implementation("com.google.firebase:firebase-analytics")`. [doc] "For Remote Config, Google Analytics is required for the conditional targeting of app instances to user properties and audiences." (So Analytics is only needed for conditional targeting; plain parameter fetch does not need it per this sentence — **inference**; not tested.)

Settings [doc]:
```kotlin
val remoteConfig: FirebaseRemoteConfig = Firebase.remoteConfig
val configSettings = remoteConfigSettings {
    minimumFetchIntervalInSeconds = 3600
}
remoteConfig.setConfigSettingsAsync(configSettings)
```
"The default minimum fetch interval for Remote Config is 12 hours". "Keep in mind that this setting should be used for development only, not for an app running in production." Throttle exception: `FirebaseRemoteConfigFetchThrottledException`. Imports [jar]: `com.google.firebase.remoteconfig.remoteConfig` / `remoteConfigSettings` (top-level in `RemoteConfigKt`), `com.google.firebase.remoteconfig.FirebaseRemoteConfig`, `ConfigUpdate`, `ConfigUpdateListener`, `FirebaseRemoteConfigException`.

Defaults [jar]: `setDefaultsAsync(Map<String,Object>)` and `setDefaultsAsync(int xmlRes)`. Fetch+activate [doc]: `remoteConfig.fetchAndActivate().addOnCompleteListener(this) { task -> ... task.result ... }`.

Real-time [doc]:
```kotlin
remoteConfig.addOnConfigUpdateListener(object : ConfigUpdateListener {
    override fun onUpdate(configUpdate : ConfigUpdate) {
        Log.d(TAG, "Updated keys: " + configUpdate.updatedKeys);
        if (configUpdate.updatedKeys.contains("welcome_message")) {
            remoteConfig.activate().addOnCompleteListener { displayWelcomeMessage() }
        }
    }
    override fun onError(error : FirebaseRemoteConfigException) {
        Log.w(TAG, "Config update error with code: " + error.code, error)
    }
})
```
Real-time rules [doc]: "Starting with Android SDK v21.3.0+ (Firebase BoM v31.3.0+), you can use real-time Remote Config ... bypassing any minimum fetch interval setting." Needs "Firebase Remote Config Realtime API" enabled in Google Cloud. "The call returns a 'listener registration,' which has a method called remove." "The client-server connection is maintained while the app is in the foreground." "Real-time Remote Config automatically stops listening for updates when the app enters the background and restarts when the app is foregrounded." Limit: "20 million concurrent open connections" then SDK falls back to standard fetch. [jar] also offers a Kotlin Flow: `FirebaseRemoteConfig.configUpdates` (`RemoteConfigKt.getConfigUpdates`, returns `Flow<ConfigUpdate>`) — not mentioned in the docs I read. [doc] recommendation: call fetch at startup, listen in-session.

---

## Ready-to-paste snippet: hybrid structured output, image + text, read inferenceSource

> Assembled from javap signatures and doc samples (SO + GS pages). **Not compiled.** Needs: plugins `ksp` and `kotlin-serialization`, deps `firebase-ai`, `firebase-ai-ondevice:16.0.0-beta08`, `ksp("com.google.firebase:firebase-ai-ksp-processor:17.0.0")`, `kotlinx-serialization-json`; minSdk 26; App Check provider installed; cloud model `gemini-3.8-flash`.

```kotlin
import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.ai
import com.google.firebase.ai.annotations.Generable
import com.google.firebase.ai.annotations.Guide
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.content
import kotlinx.serialization.Serializable

@Serializable
@Generable(description = "Inspection finding for one photo")
data class Finding(
    @Guide(description = "Short label of what is visible")
    val label: String,
    @Guide(description = "Confidence 0 to 1", minimum = 0.0, maximum = 1.0)
    val confidence: Double,
    @Guide(description = "Optional note")
    val note: String? = null
) {
    companion object   // empty companion required so KSP can generate firebaseAISchema()
}

data class HybridResult(val finding: Finding?, val source: InferenceSource)

@OptIn(PublicPreviewAPI::class)
suspend fun analyse(bitmap: Bitmap, question: String): HybridResult {
    val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel(
            modelName = "gemini-3.8-flash",
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)
        )

    val schema = Finding.firebaseAISchema()
    // On-device needs exactly one Bitmap AND text, and < ~4000 tokens; otherwise it falls back to cloud.
    val prompt = content {
        image(bitmap)
        text(question)
    }

    val response = model.generateObject(schema, prompt)   // generateObject(JsonSchema<T>, Content, vararg Content)
    return HybridResult(
        finding = response.getObject(),                   // getObject(index = 0)
        source = response.response.inferenceSource        // InferenceSource.ON_DEVICE or IN_CLOUD
    )
}
// usage: val r = analyse(bmp, "..."); val ranInCloud = r.source == InferenceSource.IN_CLOUD
```

Notes on the snippet:
- `generateObject(JsonSchema<T>, Content, vararg Content)` and `generateObject(JsonSchema<T>, String)` both exist [jar]. Docs only show the `String` overload on the hybrid page; image+content on-device through `generateObject` is **not shown in docs** (inference from the jar signature and `OnDeviceGenerativeModelProvider$generateObject$2`). Test on a Nano device.
- `content { image(bitmap); text(...) }`: Kotlin names `image`/`text` have JVM names `addImage`/`addText` (Kotlin metadata `d2` of `Content$Builder`); docs sample GS uses this DSL.
- Add a status gate before use: `FirebaseAIOnDevice.checkStatus()` and `download()` (Q4) at app start, and a try/catch that walks `cause` for `GenAiException.errorCode` (Q6).
