# Hybrid routing policy

All model calls go through `HybridRouter`. It picks an inference mode, runs the call, validates the output, decides on escalation, and logs the decision.

## Tasks
| ID | Task | Platform | Mode | Reason |
|---|---|---|---|---|
| T1 | Label and seal extraction: one image + SKU spec -> JSON | Android | `PREFER_ON_DEVICE`, on-device model category from `ondevice_model_category` (default `PREVIEW`) | Offline, instant, free; one image is the on-device limit |
| T2 | Defect note -> taxonomy enum | Android, Web | `PREFER_ON_DEVICE` | Tiny input; enum output works on-device |
| T3 | Second opinion on CRITICAL or low confidence | Android | `ONLY_IN_CLOUD`; queued when offline | Accuracy where an error means a recall |
| T4 | Batch CAPA report | Web (Android when online) | `ONLY_IN_CLOUD` | Long context and reasoning |
| T5 | Shift digest | Web | `PREFER_ON_DEVICE` if estimated tokens <= `max_ondevice_tokens_web`, else `ONLY_IN_CLOUD` | Shows size-based routing |
| T6 | Hindi SOP explainer; optional grounding | Both | `ONLY_IN_CLOUD` | Multilingual quality; tools do not fall back on-device |

## Pre-call rules, in order
1. Task needs tools, grounding, chat, more than one image, audio or PDF -> `ONLY_IN_CLOUD`. Reason `CAPABILITY`.
2. Estimated input tokens over the platform budget (`max_ondevice_tokens_android` 3000, `max_ondevice_tokens_web` 6000) -> `ONLY_IN_CLOUD`. Reason `SIZE`.
3. Task is in the cloud-only list (T3, T4, T6) -> `ONLY_IN_CLOUD`. Reason `POLICY`.
4. Otherwise `PREFER_ON_DEVICE`. Reason `DEFAULT_LOCAL`.
5. Mode is `ONLY_IN_CLOUD` and the device is offline -> do not call; write a `cloudJobs` doc with `status: queued`. Reason `OFFLINE_QUEUED`.

Token estimate: `ceil(chars / 4)` for text plus 300 per image.

## Post-call rules
1. Parse against the schema. On failure, retry once with the short prompt variant in the same mode. On second failure, if online call `ONLY_IN_CLOUD`; if offline mark the inspection NEEDS REVIEW and queue T3. Reason `SCHEMA_RETRY` / `SCHEMA_ESCALATE`.
2. Run the deterministic `Validator` (T1 only).
3. Queue T3 when `confidence < ondevice_conf_threshold`, or severity is CRITICAL and `critical_always_cloud` is true, and the result came from on-device. Reason `LOW_CONFIDENCE` / `CRITICAL`.
4. After a batch failure, if `failCount >= capa_trigger_fail_count` and no open CAPA job exists for the batch, queue T4.

## On-device error handling (Android)
| Condition | Action |
|---|---|
| Model UNAVAILABLE | Cloud for everything; chip "Cloud (no local model)" |
| DOWNLOADABLE / DOWNLOADING | Prompt download on the Model screen; cloud meanwhile |
| `BUSY` | Backoff 250 ms, 500 ms, 1 s; then cloud if online |
| `PER_APP_BATTERY_USE_QUOTA_EXCEEDED` | Cloud if online, else NEEDS REVIEW + queue |
| `BACKGROUND_USE_BLOCKED` | Never call from background; the queue drains in the foreground |

## Queue drain
- Trigger: connectivity regained, app foregrounded, or manual "Sync now".
- Order: `secondOpinion`, then `capa`, then `digest`; oldest first; one at a time on Android.
- A job moves `queued -> running -> done | error`; claim with a Firestore transaction so phone and web do not both run it. `error` retries up to 3 times.
- CAPA jobs may be picked up by the web console when a supervisor is online; whichever client claims first runs it.

## Routing event (written for every decision)
```json
{"task":"T1","modeRequested":"PREFER_ON_DEVICE","inferenceSource":"ON_DEVICE","reason":"DEFAULT_LOCAL",
 "latencyMs":1180,"tokensEst":640,"model":"nano-v4-full","online":false,"platform":"android",
 "bytesToCloud":0,"imageSentToCloud":false,"createdAt":"<serverTimestamp>"}
```
The ledger on the web console is an aggregation of these documents.

## Remote Config keys
See `firebase/remoteconfig.template.json`. Fetch on start and on "Refresh config"; minimum fetch interval 0 in debug, 5 minutes in release; apply with real-time updates where the SDK supports them.

## UI contract
| `inferenceSource` | Chip | Colour |
|---|---|---|
| ON_DEVICE | "On-device - <base model>" | Green |
| IN_CLOUD, local model present | "Cloud - <model>" | Blue |
| IN_CLOUD, no local model | "Cloud (no local model)" | Grey-blue |
| not run yet | "Queued for cloud" | Amber |
