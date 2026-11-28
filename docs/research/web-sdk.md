# Firebase AI Logic hybrid inference (Web) and Firebase CLI: research notes

Researched 2026-11-28. Primary sources: installed `.d.ts` / JS in `node_modules` (scratchpad `research-web/`), `firebase-tools@15.37.0` source and `--help`. Docs are secondary.

Evidence tags: `[d.ts]` = `node_modules/@firebase/ai/dist/ai-public.d.ts`; `[src]` = `node_modules/@firebase/ai/dist/esm/index.esm.js` (the SDK runtime); `[cli]` = `firebase-tools` lib/help; `[doc URL]` = fetched page (the fetch tool paraphrases long blocks; short quotes below are as returned).

Scratch root: `C:/Users/DELL/AppData/Local/Temp/claude/ada9750f6166c5a5/bf3473bb-c0cc-42ae-9f46-05c3f859f7d1/scratchpad/research-web/`. `[d.ts]` path = `<root>/node_modules/@firebase/ai/dist/ai-public.d.ts`.

---

## 0. Ready-to-paste TypeScript: hybrid structured output, PREFER_ON_DEVICE

Types and names verified against `@firebase/ai@3.1.0` (shipped in `firebase@13.4.0`). Not executed in a browser.

```ts
import { initializeApp } from "firebase/app";
import {
  getAI,
  getGenerativeModel,
  GoogleAIBackend,
  InferenceMode,
  InferenceSource,
} from "firebase/ai";

const app = initializeApp(firebaseConfig);
const ai = getAI(app, { backend: new GoogleAIBackend() });

// ONE plain JSON Schema object. On-device it is Chrome's `responseConstraint`;
// in the cloud it goes to `responseJsonSchema` (JSON Schema) -- see note below.
const jsonSchema = {
  type: "object",
  properties: {
    label: { type: "string", enum: ["ok", "defect"] },
    reason: { type: "string" },
  },
  required: ["label", "reason"],
  additionalProperties: false,
};

const model = getGenerativeModel(ai, {
  mode: InferenceMode.PREFER_ON_DEVICE,
  onDeviceParams: {
    createOptions: {
      expectedInputs: [{ type: "text", languages: ["en"] }, { type: "image" }],
      expectedOutputs: [{ type: "text", languages: ["en"] }],
      // on-device systemInstruction equivalent (SDK adapter drops systemInstruction):
      initialPrompts: [
        { role: "system", content: [{ type: "text", value: "You are a strict inspector. Reply only with JSON." }] },
      ],
    },
    promptOptions: { responseConstraint: jsonSchema },
  },
  inCloudParams: {
    model: "gemini-3.5-flash-lite",
    systemInstruction: "You are a strict inspector. Reply only with JSON.",
    generationConfig: {
      responseMimeType: "application/json",
      responseJsonSchema: jsonSchema, // OR responseSchema: Schema.object({...}) -- not both
    },
  },
});

// Call from a click handler (user activation) BEFORE first prompt; optional but recommended.
export async function warmUp(onProgress: (p: number) => void) {
  await model.initializeDeviceModel(onProgress); // p in 0..1
}

export async function inspect(imageBase64: string, mimeType: "image/jpeg" | "image/png") {
  const result = await model.generateContent([
    "Classify this photo. Return JSON.",
    { inlineData: { data: imageBase64, mimeType } },
  ]);
  const source = result.response.inferenceSource; // "on_device" | "in_cloud" | undefined
  const data = JSON.parse(result.response.text());
  return { data, ranOnDevice: source === InferenceSource.ON_DEVICE, source };
}
```

Notes on the snippet:
- `responseSchema` vs `responseJsonSchema`: both exist in `GenerationConfig` `[d.ts:1033,1041]`. The hybrid doc uses `responseSchema: jsonSchema` with a plain JSON object `[doc: generate-structured-output]`; `responseSchema` is typed `TypedSchema | SchemaRequest` (OpenAPI-style subset), so a full JSON Schema (e.g. `additionalProperties`) is only type-safe in `responseJsonSchema`. Verify at runtime which your backend accepts; not executed here.
- Do not put `generationConfig` at the top level; hybrid mode ignores it (see Q2).

---

## 1. `firebase` npm version and imports

- Latest installed by `npm i firebase@latest` on 2026-11-28: `firebase@13.4.0`, containing `@firebase/ai@3.1.0`. Evidence: `npm ls firebase @firebase/ai` printed `firebase@13.4.0` / `@firebase/ai@3.1.0`; `node_modules/@firebase/ai/package.json` `"version": "3.1.0"`.
- Doc says hybrid web requires "Firebase AI Logic SDK v12.5.0 or later" `[https://firebase.google.com/docs/ai-logic/hybrid/web/get-started]`.
- Exports confirmed in `[d.ts]`: `getAI` (line 1172), `getGenerativeModel` (1180), `GoogleAIBackend` (1215), `AgentPlatformBackend` (21; there is no `VertexAIBackend` in this version, grep returned nothing), `InferenceMode` (1649), `InferenceSource` (1668), `Schema` (abstract class, 2574; statics `Schema.object/array/string/enumString/integer/number/boolean`), `HybridParams`, `OnDeviceParams`, `LanguageModelCreateOptions`, `LanguageModelPromptOptions`, `AIOptions`.
- Import line (matches doc): `import { getAI, getGenerativeModel, GoogleAIBackend } from "firebase/ai";` `[https://firebase.google.com/docs/ai-logic/get-started]`.
- Signature: `export declare function getAI(app?: FirebaseApp, options?: AIOptions): AI;` `[d.ts:1172]`.

## 2. `getGenerativeModel(ai, {...})` hybrid options

```ts
export declare function getGenerativeModel(ai: AI, modelParams: ModelParams | HybridParams, requestOptions?: RequestOptions): GenerativeModel;   // [d.ts:1180]

export declare interface HybridParams {
    mode: InferenceMode;
    onDeviceParams?: OnDeviceParams;
    inCloudParams?: ModelParams;
}   // [d.ts:1554-1567]

export declare interface OnDeviceParams {
    createOptions?: LanguageModelCreateOptions;
    promptOptions?: LanguageModelPromptOptions;
}   // [d.ts:2349-2352]

export declare interface LanguageModelPromptOptions {
    responseConstraint?: object;
}   // [d.ts:1815-1817]

export declare interface ModelParams extends BaseParams {
    model: string; tools?: Tool[]; toolConfig?: ToolConfig; systemInstruction?: string | Part | Content;
}   // [d.ts:2275-2280]
```

- `InferenceMode` values `[d.ts:1649-1654]`:
  `PREFER_ON_DEVICE: "prefer_on_device"`, `ONLY_ON_DEVICE: "only_on_device"`, `ONLY_IN_CLOUD: "only_in_cloud"`, `PREFER_IN_CLOUD: "prefer_in_cloud"`.
- `LanguageModelCreateOptions` `[d.ts:1723-1752]`: `expectedInputs?`, `expectedOutputs?`, `monitor?: (monitor) => void`, `signal?: AbortSignal`, `initialPrompts?: LanguageModelMessage[]`. Message content types: `'text' | 'image' | 'audio'`; roles `'system' | 'user' | 'assistant'`.
- `LanguageModelPromptOptions` has ONLY `responseConstraint` in the SDK type. Chrome's `omitResponseConstraintInput` (mentioned on https://developer.chrome.com/docs/ai/prompt-api) is not in the SDK type; passing it needs a cast.
- Cloud structured output: `GenerationConfig` has `responseMimeType?: string` (`application/json`, `text/x.enum`), `responseSchema?: TypedSchema | SchemaRequest`, `responseJsonSchema?: {[key:string]:unknown}` ("If set, `responseSchema` must be omitted, but `responseMimeType` is required and must be set to `application/json`") `[d.ts:1024-1043]`.
- On-device structured output = `onDeviceParams.promptOptions.responseConstraint` (a JSON Schema object). Doc: "Specify the `responseConstraint` in `onDeviceParams`" and cloud: "Specify the `responseMimeType` ... and the `responseSchema` in `inCloudParams`" `[https://firebase.google.com/docs/ai-logic/hybrid/web/generate-structured-output]`.
- SDK runtime passes it straight through: `session.prompt(contents, this.onDeviceParams.promptOptions)` `[src:1022]`.
- Top-level config is dropped in hybrid mode `[src:4862-4876]`: "When a hybrid inference mode is specified ... "${param}" cannot be configured at the top level. ... Configuration values set outside of inCloudParams and onDeviceParams will be ignored."
- Default cloud model when `inCloudParams` omitted: `const DEFAULT_HYBRID_IN_CLOUD_MODEL = 'gemini-3.5-flash-lite';` `[src:36]`; doc: "The default cloud-hosted model is `gemini-3.5-flash-lite`" (since JS SDK v13.0.0) `[https://firebase.google.com/docs/ai-logic/hybrid/web/configuration-options]`.
- ADAPTER CAVEATS (read from `[src:924-1100]`, `ChromeAdapterImpl`):
  - On-device only receives `request.contents`. `systemInstruction` and `generationConfig` from `inCloudParams` are NOT sent on-device. Use `createOptions.initialPrompts` with role `system` for the system prompt, and `promptOptions.responseConstraint` for schema.
  - `createOptions` default when not given: `expectedInputs: [{type:'text',languages:['en']},{type:'image'}]`, `expectedOutputs: [{type:'text',languages:['en']}]` `[src:908-917, 935-955]`. If you provide `createOptions` without `expectedInputs`, the defaults are filled in.
  - A new Chrome session is created per call and the old one destroyed (`createSession`, `[src:1163-1181]`).
  - Whole `onDeviceParams` object is stored by reference and mutated (defaults filled in).

## 3. Where it ran: `inferenceSource`

```ts
// EnhancedGenerateContentResponse  [d.ts:608-614]
/** Indicates whether inference happened on-device or in-cloud. */
inferenceSource?: InferenceSource;

export declare const InferenceSource: {
    readonly ON_DEVICE: "on_device";
    readonly IN_CLOUD: "in_cloud";
};   // [d.ts:1668-1671]
```

- Read as `result.response.inferenceSource` (non-streaming `GenerateContentResult.response`; stream responses also set it, `[src:2329-2396]`). Set in `createEnhancedContentResponse(response, inferenceSource = InferenceSource.IN_CLOUD)` `[src:1724,1745]`; the `callCloudOrDevice` switch assigns ON_DEVICE/IN_CLOUD `[src:2561-2612]`.
- Doc: "This information is provided by the `inferenceSource` property of each response" (available since JS SDK v12.5.0) `[configuration-options]`.
- It is typed optional (`undefined` possible in type); at runtime the code always sets it.

## 4. Model download and availability on web

- There IS an SDK method: `GenerativeModel.initializeDeviceModel(onDownloadProgress?: (progressValue: number) => void): Promise<void>` `[d.ts:1095-1125]`. Quoted doc comment:
  - "This may trigger a download on first use. Wait for this promise to complete before calling inference methods if you want to ensure the device models are ready before any calls. Calling inference methods before the device is ready will result in a cloud fallback if `inferenceMode` is set to `PREFER_ON_DEVICE`, and an error if set to `ONLY_ON_DEVICE`."
  - "IMPORTANT: This call must be made on or after a user has interacted with the page (for example, through a button click or key press). If it is called without a user interaction, and it requires a download, this will cause an error."
  - `onDownloadProgress` gives "`progressValue` between 0 and 1"; "ignored if `monitor` was populated in `LanguageModelCreateOptions`".
- Implementation `[src:3313-3331]`: returns immediately if no adapter or mode is `ONLY_IN_CLOUD`; calls `chromeAdapter.downloadIfAvailable(cb)`; if availability is `unavailable`, throws `AIError(API_NOT_ENABLED, 'Local LanguageModel API not available in this environment.')` only for `ONLY_ON_DEVICE` (debug-logs otherwise); then `await downloadPromise`.
- `downloadIfAvailable` calls `LanguageModel.availability(createOptions)` and, if `downloadable` or `downloading`, calls `LanguageModel.create({...createOptions, monitor})` where the monitor forwards `downloadprogress` `e.loaded` `[src:1072-1120]`. You do NOT need to call `LanguageModel.create({monitor})` yourself; optional escape hatch is `createOptions.monitor`.
- Availability enum used by SDK `[src:880-889]`: `unavailable | downloadable | downloading | available`.
- You do not get an "availability" API from the SDK. To observe state without triggering download, call Chrome's global `LanguageModel.availability(opts)` yourself (doc: "Check availability with `LanguageModel.availability()`. Expected results are `available`, `downloading`, or `downloadable`" `[get-started]`).
- PREFER_ON_DEVICE, model not downloaded `[src:2603-2611, 959-1000]`: `isAvailable()` returns false when `availability !== 'available'` ("On-device inference unavailable because availability is ..."), so the request goes to the cloud with `inferenceSource: IN_CLOUD`. `isAvailable()` itself does not start a download. Doc agrees: "the request will not wait for the download to complete and will automatically fall back" for PREFER_ON_DEVICE/PREFER_IN_CLOUD; `ONLY_ON_DEVICE` waits `[https://firebase.google.com/docs/ai-logic/hybrid-on-device-inference]`.
- Caveat (source comment `[src:1166-1170]`): `create()` "will trigger a download as a side effect if a model is not downloaded", but the SDK says rely on `initializeDeviceModel()` for the download. (In PREFER_ON_DEVICE, `create()` is only reached once availability is `available`.)
- Doc: "Downloading the on-device model can take several minutes." `[configuration-options]`.

## 5. Image part and structured output on-device

- Image + text: YES. `toLanguageModelMessageContent` converts a `{inlineData:{mimeType,data}}` part to `{type:'image', value: ImageBitmap}` via `fetch(data:URI) -> blob -> createImageBitmap` `[src:1226-1243]`. Gate: `SUPPORTED_MIME_TYPES = ['image/jpeg','image/png']` `[src:1218 area; "ChromeAdapterImpl.SUPPORTED_MIME_TYPES = ['image/jpeg', 'image/png']"]`; other mime types make `isOnDeviceRequest` false, so PREFER_ON_DEVICE falls back to cloud.
- Only `text` and `inlineData` parts are convertible; other part types throw `REQUEST_ERROR` "Processing of this Part type is not currently supported." Requests with `functionResponse` parts are rejected for on-device. Empty prompts rejected.
- Doc: "On-device inference only supports single-turn text generation (not chat)"; "Text from text-and-image input, limited to 'input image types of JPEG and PNG'"; "structured output, including JSON and enums"; "You must provide files as inline data to on-device models"; "the maximum token limit is 9216 tokens"; unsupported: multi-turn chat, other image types, audio, video, PDFs, tools; count tokens not supported `[hybrid-on-device-inference]`, `[get-started]`. SDK: `countTokens` on device throws "Count Tokens is not yet available for on-device model." `[src:~1050]`.
- Structured output on-device: YES via `promptOptions.responseConstraint` (Chrome Prompt API: "Add the `responseConstraint` field to `prompt()` or `promptStreaming()` method to pass a JSON Schema" `[https://developer.chrome.com/docs/ai/prompt-api]`).
- Localhost flag for image input (doc): enable `chrome://flags` `prompt-api-for-gemini-nano-multimodal-input`, restart `[get-started]`.
- Image sent on-device requires `expectedInputs` to include `{type:'image'}` (SDK default includes it).

## 6. Chrome requirements

- Firebase docs: "running Chrome on Desktop (version 139 or higher)"; SDK v12.5.0+; "requires sufficient storage space on the user's device for the initial model download" `[https://firebase.google.com/docs/ai-logic/hybrid-on-device-inference]`. The Firebase hybrid pages give no hardware/OS requirements.
- Chrome Prompt API page (as returned by the fetch tool) `[https://developer.chrome.com/docs/ai/prompt-api]`:
  - OS: "Windows 10 or 11; macOS 13+ (Ventura and onwards); Linux" (ChromeOS listed with conditions)
  - Storage: "At least 22 GB of free space on the volume that contains your Chrome profile."
  - GPU: "Strictly more than 4 GB of VRAM."
  - "16 GB of RAM or more and 4 CPU cores or more."
  - Network: "Unlimited data or an unmetered connection."
  - Audio input needs a GPU.
  - Version column: Prompt API Chrome 148 for the web (138 for extensions).
- CONFLICT to flag: Firebase says Chrome 139+; Chrome's own page lists 148 for web. Treat 139 as the Firebase floor; gate features on `LanguageModel.availability()` rather than a version check. Not reconciled further (Chrome page fetched via summarizer, no full table obtained).
- Download triggers need user activation: "To trigger the download and instantiate the language model, check for user activation." `[Chrome prompt-api]`.

## 7. Cloud model ids (Gemini Developer API backend)

Source: `https://firebase.google.com/docs/ai-logic/models` (summarized by fetch tool, 2026-11-28):
- `gemini-3.8-flash`: exists, "Release date: September 2, 2026 Release stage: Stable".
- `gemini-3.5-flash-lite`: exists, "Release date: July 21, 2026 Release stage: Stable". Also the SDK's own default `[src:36]`.
- Also listed: `gemini-4-hydrogen`, `gemini-4-neon`, `gemini-4-carbon`, `gemini-4-argon` (Stable), `gemini-3.7-flash`/`gemini-3.6-flash`/`gemini-3.5-flash` (routed or replaced by `gemini-3.8-flash`), `gemini-3.1-flash-lite` (replacement `gemini-3.5-flash-lite`), `gemini-3.1-pro-preview` (Preview).
- `gemini-2.5-*` and `gemini-2.0-*` also appear on the page (2.5 routed to 3.8/3.5-lite from 2026-12-01; 2.0 shut down 2026-06-01). Not used here.
- Answer: both ids you assumed exist. flash = `gemini-3.8-flash`, flash-lite = `gemini-3.5-flash-lite`.
- The Firebase get-started page's own sample uses `getGenerativeModel(ai, { model: "gemini-4-hydrogen" })` `[https://firebase.google.com/docs/ai-logic/get-started]`.

## 8. App Check for web with AI Logic

- `AIOptions` `[d.ts:158-170]`: `backend?: Backend; useLimitedUseAppCheckTokens?: boolean;` ("Defaults to false. ... applied when the AI instance for the given app and backend is first created by getAI(), and cannot be changed by later getAI() calls"). `getAI` throws on conflict with an existing instance.
  ```ts
  const ai = getAI(firebaseApp, { backend: new GoogleAIBackend(), useLimitedUseAppCheckTokens: true });  // [https://firebase.google.com/docs/ai-logic/app-check]
  ```
  Doc: "Limited-use tokens have a TTL of only 5 minutes, and the TTL isn't adjustable"; replay protection setting should stay Disabled until limited-use tokens are enabled in the app.
- Enforcement: console Security > App Check > APIs > Firebase AI Logic row > Set up; the get-started workflow "automatically enforces Firebase App Check for AI Logic" `[app-check; get-started]`.
- reCAPTCHA Enterprise (preferred) `[https://firebase.google.com/docs/app-check/web/recaptcha-enterprise-provider; types: app-check-public.d.ts ReCaptchaEnterpriseProvider]`:
  ```ts
  import { initializeAppCheck, ReCaptchaEnterpriseProvider } from "firebase/app-check";
  const appCheck = initializeAppCheck(app, {
    provider: new ReCaptchaEnterpriseProvider(RECAPTCHA_KEY),
    isTokenAutoRefreshEnabled: true,
  });
  ```
  Setup: enable "reCAPTCHA Enterprise API"; create a score-based Web key listing domains, "Leave the 'Use checkbox challenge' option unselected. Never add localhost to a key deployed to production."; register the app in console with that key; token TTL default 1 hour (30 min to 7 days).
- reCAPTCHA v3 `[https://firebase.google.com/docs/app-check/web/recaptcha-provider]`:
  ```ts
  import { initializeAppCheck, ReCaptchaV3Provider } from "firebase/app-check";
  initializeAppCheck(app, { provider: new ReCaptchaV3Provider("SITE_KEY"), isTokenAutoRefreshEnabled: true });
  ```
  Page: "You should use reCAPTCHA Enterprise for new integrations"; v3 not marked deprecated. Both classes exist in `firebase/app-check` (verified by `node -e require`: `ReCaptchaEnterpriseProvider`, `ReCaptchaV3Provider`, `CustomProvider`, `initializeAppCheck`).
- Debug on localhost `[https://firebase.google.com/docs/app-check/web/debug-provider]`:
  ```ts
  self.FIREBASE_APPCHECK_DEBUG_TOKEN = true;   // must be set BEFORE initializeAppCheck
  initializeAppCheck(app, { provider: new ReCaptchaEnterpriseProvider(RECAPTCHA_KEY), isTokenAutoRefreshEnabled: true });
  ```
  Then register the logged token: console > Security > App Check > Apps > overflow menu > "Manage debug tokens". Runtime check `[node_modules/@firebase/app-check/dist/esm/index.esm.js:660-668]`: `FIREBASE_APPCHECK_DEBUG_TOKEN` may be `true` (token generated and printed) or a string (used as the token). CLI can also register one: `firebase appcheck:debugtokens:create [debugToken] --app <appId> --display-name <name>` (`--help` output, [cli]).
- Order: `initializeAppCheck` must run before the first model call (it should be before `getAI`/requests so the token provider is found; `AIService` reads `app-check-internal` provider at construction `[src:~1280]`). Initialize App Check right after `initializeApp`.

## 9. Remote Config (web)

All verified in `node_modules/@firebase/remote-config/dist/remote-config-public.d.ts` and `require('firebase/remote-config')` exports `getRemoteConfig, fetchAndActivate, onConfigUpdate`:
- `export declare function getRemoteConfig(app?: FirebaseApp, options?: RemoteConfigOptions): RemoteConfig;`
- `export declare function fetchAndActivate(remoteConfig: RemoteConfig): Promise<boolean>;`
- `remoteConfig.settings.minimumFetchIntervalMillis` ("Defaults to 43200000 (Twelve hours)"), `fetchTimeoutMillis` ("Defaults to 60000").
- `remoteConfig.defaultConfig: { [key: string]: string | number | boolean }`.
- Real-time updates DO exist on web: `export declare function onConfigUpdate(remoteConfig: RemoteConfig, observer: ConfigUpdateObserver): Unsubscribe;` ("Starts listening for real-time config updates ... automatically fetches updates ... when they are available"). Observer is `ConfigUpdateObserver`; after an update callback you still call `activate(remoteConfig)` to apply.
- Dev tip: set `remoteConfig.settings.minimumFetchIntervalMillis = 0` (or small) in dev; default is 12h.

## 10. Firestore web offline

Verified `firebase/firestore` exports: `initializeFirestore`, `persistentLocalCache`, `persistentMultipleTabManager`. d.ts: `persistentLocalCache(settings?: PersistentCacheSettings): PersistentLocalCache` ("Persistent cache cannot be used in a Node.js environment."), `persistentMultipleTabManager(): PersistentMultipleTabManager`, and `FirestoreSettings.localCache` ("turn on IndexedDb cache").
```ts
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager } from "firebase/firestore";
const db = initializeFirestore(app, {
  localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }),
});
```
(`tabManager` key on `PersistentCacheSettings` assumed from the doc shape you gave; the d.ts line for that interface was not printed here. NOT separately verified.) `initializeFirestore` must run before any `getFirestore(app)` for that app.

## 11. Firebase CLI (`firebase-tools@15.37.0`, `npx firebase-tools@latest --version` printed `15.37.0`)

Help text below is from `npx firebase-tools@latest <cmd> --help`.

(a) Create project:
`firebase projects:create [projectId] -n "<display name>" [-o <orgId>] [-f <folderId>]` ("creates a new Google Cloud Platform project, then adds Firebase resources to the project").

(b) Create apps:
`firebase apps:create ANDROID "Nirikshak Android" -a app.nirikshak --project <projectId>`
`firebase apps:create WEB "Nirikshak Web" --project <projectId>`
Help: "create a new Firebase app. [platform] can be IOS, ANDROID or WEB (case insensitive)"; `-a, --package-name <packageName>  required package name for the Android app`.
List: `firebase apps:list [platform]`.

(c) SDK configs:
`firebase apps:sdkconfig ANDROID <appId> -o google-services.json` and `firebase apps:sdkconfig WEB <appId> -o firebase-config.json` ("print the Google Services config of a Firebase app ... `-o, --out [file]`"). Get `<appId>` from `apps:create` output or `apps:list`.

(d) Default Firestore database:
`firebase firestore:databases:create "(default)" --location <locationId> [--edition standard|enterprise] [--delete-protection ENABLED|DISABLED] [--point-in-time-recovery ENABLED|DISABLED]`. `<database>` positional is required; `--location` required; list locations with `firebase firestore:locations`. "If not provided, 'standard' is used as a default" for `--edition`. Whether the literal `(default)` id is accepted was NOT executed (no project available); the `<database>` argument is the id.

(e) Deploys (`firebase deploy --help`): `--only <targets>`; targets include `hosting`, `firestore` ("Deploys security rules and indexes"), `remoteconfig` ("Deploys Remote Config templates defined in your project's firebase.json"), `storage`, `functions`, etc. Sub-targets for Firestore, from source `lib/deploy/firestore/prepare.js:104-112`: `firestore:rules`, `firestore:indexes`.
```
firebase deploy --only firestore:rules,firestore:indexes,remoteconfig,hosting --project <projectId>
```
`firebase.json` keys: `firestore.rules`, `firestore.indexes`, `remoteconfig.template`, `hosting.public`. The public docs page https://firebase.google.com/docs/cli only lists `--only firestore` and `--only hosting`; the colon sub-targets are confirmed in source only.

Path resolution (read from source):
- Firestore rules and indexes: relative to the directory containing `firebase.json`. `Config.path()` joins `projectDir` (`detectProjectRoot`: with `--config PATH` it is `dirname(resolve(cwd, PATH))`; otherwise walks UP from cwd to the first dir containing `firebase.json`) `[firebase-tools/lib/config.js:135-143; detectProjectRoot.js:7-27; deploy/firestore/prepare.js:24; rulesDeploy.js:36]`. Paths that resolve outside the project dir throw "is outside of project directory".
- CAVEAT, Remote Config: `deploy/remoteconfig/prepare.js:12-16` does `loadCJSON(options.config.src.remoteconfig?.template)` with the raw string, not `config.path()`. `cjson.load` is cwd-relative, so a `remoteconfig.template` path is resolved against the CWD, not `firebase.json`. Run `firebase deploy` from the `firebase.json` directory (inference from reading the code; not run).

Enabling AI Logic APIs without the console:
- Service names (doc + CLI source): "Gemini Developer API: `generativelanguage.googleapis.com`; Firebase AI Logic API: `firebasevertexai.googleapis.com`" `[https://firebase.google.com/docs/ai-logic/faq-and-troubleshooting]`; `lib/gcp/ailogic.js:244-248` ensures `firebasevertexai.googleapis.com` and, for `gemini-developer-api`, `generativelanguage.googleapis.com` (Agent Platform path uses `aiplatform.googleapis.com`, requires Blaze).
- FAQ page says "You should enable these two APIs using the Firebase console" and gives no gcloud command. BUT `firebase-tools@15.37.0` ships `ailogic:providers:enable <providerType>` ("enables the Google Cloud APIs that back a Gemini API provider, along with the Firebase AI Logic API"; example `firebase ailogic:providers:enable gemini-developer-api`), requiring permissions `serviceusage.services.enable` and `firebasevertexai.config.update`. It is behind an experiment flag: `lib/commands/index.js:257 if (experiments.isEnabled("ailogic"))`; `experiments.js:121` describes it as in preview. So: `firebase experiments:enable ailogic` first. Running `npx firebase ailogic:providers:enable --help` without the flag printed the top-level help instead (command not registered), consistent with the flag. Not run against a real project.
- Fallback without the CLI feature: `gcloud services enable firebasevertexai.googleapis.com generativelanguage.googleapis.com --project <id>` (standard Service Usage command; gcloud not installed here, not run; not from an AI Logic doc).
- Related commands present in source: `ailogic:providers:list|disable`, `ailogic:config:get|set`, `appcheck:services:get|set|list`, `appcheck:providers:get|set|list`, `appcheck:debugtokens:create|list|delete|prune`. Their `--help` was not obtainable here without flags; names are from `lib/commands/*.js` filenames only.
- Doc note: Firebase AI Logic "no longer uses standard Gemini API keys" (mid-2026); console flow "adds the Firebase AI Logic API to the allowlist for your Firebase API key" `[faq-and-troubleshooting]`. Whether `ailogic:providers:enable` also performs that allowlist step is NOT FOUND (source only enables the two APIs). Check the web API key restrictions after enabling by CLI.

---

## Open items / NOT FOUND
- Chrome Prompt API doc: full `availability()` return-value list not printed on the page as fetched; SDK enum `unavailable|downloadable|downloading|available` is the evidence used.
- `PersistentCacheSettings.tabManager` key not printed (Q10).
- Not executed: any browser call, any `firebase` call against a real project, `firestore:databases:create "(default)"`.
- Chrome minimum version: 139 (Firebase) vs 148 (Chrome docs) unreconciled.
