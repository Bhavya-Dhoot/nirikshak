# Cross-platform contract

Android writes what the web reads, and both run the same rules. This file fixes every field name, enum and
algorithm that both platforms touch. If code and this file disagree, fix the code. Test vectors that pin the
behaviour live in `shared/test_vectors.json`; both platforms' unit tests load that file directly.

Shared assets (single source of truth, loaded at runtime or build time by both platforms):
- `shared/prompts.json` - prompt templates per task and version.
- `shared/schemas.json` - response schemas (OpenAPI subset, as Gemini uses) for T1-T4.
- `shared/test_vectors.json` - validator, router, parser, token-estimator, CAPA-trigger vectors.

## Enums (exact strings)
| Name | Values |
|---|---|
| Verdict | `PASS`, `FAIL`, `NEEDS_REVIEW` |
| Severity (inspection) | `CRITICAL`, `MAJOR`, `MINOR`, `NONE` |
| CheckSeverity (on a failed check) | `CRITICAL`, `MAJOR`, `MINOR`, `REVIEW` (null when the check passed) |
| InferenceSource | `ON_DEVICE`, `IN_CLOUD`, `NONE` (did not run: queued or failed) |
| Task | `T1` extract, `T2` classify note, `T3` second opinion, `T4` CAPA, `T5` digest, `T6` Hindi explainer, `NET` connectivity record (not an AI call) |
| Mode | `PREFER_ON_DEVICE`, `ONLY_IN_CLOUD`, `QUEUE` (router output: do not call, write a cloud job) |
| Reason | `CAPABILITY`, `SIZE`, `POLICY`, `DEFAULT_LOCAL`, `OFFLINE_QUEUED`, `FORCED_CLOUD`, `SCHEMA_RETRY`, `SCHEMA_ESCALATE`, `LOW_CONFIDENCE`, `CRITICAL`, `NO_LOCAL_MODEL`, `BUSY_FALLBACK`, `QUOTA_FALLBACK`, `OFFLINE_PERIOD` |
| VegMark | `PRESENT`, `ABSENT`, `UNCLEAR` |
| Seal | `INTACT`, `DAMAGED`, `UNCLEAR` |
| Legibility | `GOOD`, `POOR` |
| DefectClass | `SEAL_LEAK`, `LABEL_MISPRINT`, `EXPIRY_MISSING`, `UNDERFILL`, `FOREIGN_MATTER`, `PACK_DAMAGE`, `OTHER` |
| JobType | `secondOpinion`, `capa`, `digest` |
| JobStatus | `queued`, `running`, `done`, `error` |
| BatchStatus | `open`, `hold`, `released` |
| CapaStatus | `draft`, `approved` |
| Recommendation (T3) | `HOLD_PACK`, `REINSPECT`, `ACCEPT` |
| Likelihood (T4) | `HIGH`, `MEDIUM`, `LOW` |
| Platform | `android`, `web` |

## Extracted (T1 output, after parsing)
```
batchCode, mfgDate, expDate, mrp, fssaiLicence, netQty : string | null
vegMark: VegMark   seal: Seal   legibility: Legibility   confidence: number in [0,1]
```

### Parser (raw model text -> Extracted)
1. Strip code fences (```` ```json ... ``` ````). If text is not a JSON object, take the substring from the first `{` to the last `}`.
2. Invalid JSON -> error. `confidence` missing or not a number -> error. Clamp confidence to [0,1].
3. String fields: missing, `""`, `"null"`, `"N/A"`, `"NA"`, `"-"` (case-insensitive, trimmed) -> null. Numbers -> their string form (`45` -> `"45"`). Trim all strings.
4. Enum fields: case-insensitive match. Missing or unknown -> the conservative value: vegMark `UNCLEAR`, seal `UNCLEAR`, legibility `POOR`.
5. An error triggers the schema-failure path in the router.

T2 output parser: strip quotes, fences and whitespace, uppercase; if it equals a DefectClass use it, else if the text contains exactly one DefectClass name use that, else `OTHER`.

## Validator (deterministic; the model never decides)
Signature: `validate(extracted, sku, today: LocalDate) -> {checks, verdict, severity}`. `today` is always a parameter.

Date parsing. Accepted: `YYYY-MM-DD`, `YYYY-MM`, `DD/MM/YYYY`, `DD-MM-YYYY`, `MM/YYYY`. Month-only dates: for `mfgDate`
use day 1; for `expDate` use the last day of that month. Anything else does not parse.

Net quantity normalisation: lowercase, remove all whitespace, then replace a trailing `grams|gram|gms|gm` with `g`,
`kgs` with `kg`, `mls` with `ml`. Compare strings. No unit conversion.

FSSAI: remove spaces, then must match `^\d{14}$`.

Checks, in this order. Each check is `{id, pass, evidence, severity}`; severity is null when pass is true.
| id | Pass when | Severity on fail |
|---|---|---|
| `batch_present` | batchCode not null | MAJOR |
| `mfg_present` | mfgDate parses | MAJOR |
| `exp_present` | expDate parses | CRITICAL |
| `exp_after_mfg` | exp > mfg. **Omitted** unless both parse | CRITICAL |
| `not_expired` | exp >= today. **Omitted** unless exp parses | CRITICAL |
| `shelf_life` | days(today -> exp) >= sku.minShelfLifeDays. **Omitted** unless exp parses | MAJOR |
| `fssai_format` | normalised value matches 14 digits | CRITICAL when null, MAJOR when malformed |
| `mrp_present` | mrp not null | MAJOR |
| `net_qty_match` | normalised netQty == normalised sku.netQty | MAJOR (also when null) |
| `veg_mark` | PRESENT | MAJOR when ABSENT, REVIEW when UNCLEAR |
| `seal_intact` | INTACT | CRITICAL when DAMAGED, REVIEW when UNCLEAR |
| `legible` | GOOD | MINOR |

Poor-legibility rule: when `legibility == POOR`, any check that failed **because its field is null**
(`batch_present`, `mfg_present`, `exp_present`, `fssai_format`, `mrp_present`, `net_qty_match`) gets severity `REVIEW`
instead of MAJOR/CRITICAL. (A null may mean "could not read", not "not printed".)

Verdict: any failed check with severity CRITICAL or MAJOR -> `FAIL`; else any with REVIEW -> `NEEDS_REVIEW`; else `PASS`.
Inspection severity: highest of CRITICAL > MAJOR > MINOR among failed checks; `NONE` if none (REVIEW does not count).

Evidence strings are short and human-readable, e.g. `"EXP 2026-11-27 is before today 2026-11-28"`, `"read: 1819482199351 (13 digits)"`.

## Router (pure decision functions)
Token estimate: `ceil(chars / 4) + 300 * imageCount`.

`decide({task, platform, online, tokensEst, needsCapability, forceCloud}, cfg) -> {mode, reason}`, rules in order:
1. `forceCloud` -> `ONLY_IN_CLOUD` / `FORCED_CLOUD` (debug and eval toggle).
2. `needsCapability` (tools, grounding, chat, >1 image, audio, PDF) -> `ONLY_IN_CLOUD` / `CAPABILITY`.
3. `tokensEst > budget` (`max_ondevice_tokens_android` or `max_ondevice_tokens_web`) -> `ONLY_IN_CLOUD` / `SIZE`. Equal is allowed on-device.
4. task in {T3, T4, T6} -> `ONLY_IN_CLOUD` / `POLICY`.
5. else `PREFER_ON_DEVICE` / `DEFAULT_LOCAL`.
6. Finally, if mode is `ONLY_IN_CLOUD` and `!online` -> `QUEUE` / `OFFLINE_QUEUED`.

`afterT1({inferenceSource, confidence, severity}, cfg) -> {secondOpinion: bool, reason}`:
- source is not `ON_DEVICE` -> false, null.
- `confidence < ondevice_conf_threshold` (strict) -> true, `LOW_CONFIDENCE`.
- severity `CRITICAL` and `critical_always_cloud` -> true, `CRITICAL`.
- else false, null.

`onSchemaFailure({attempt, online, alreadyCloud}) -> {action, reason}`:
- attempt 1 -> `RETRY_SHORT` / `SCHEMA_RETRY` (same mode, short prompt variant).
- attempt 2, alreadyCloud -> `NEEDS_REVIEW` / `SCHEMA_ESCALATE` (no job).
- attempt 2, online -> `CLOUD` / `SCHEMA_ESCALATE` (re-run with ONLY_IN_CLOUD).
- attempt 2, offline -> `NEEDS_REVIEW_QUEUE` / `SCHEMA_ESCALATE` (verdict NEEDS_REVIEW, inferenceSource NONE, queue T3).

`shouldQueueCapa({failCount, threshold, capaJobExists})` -> `failCount >= threshold && !capaJobExists`.

## Firestore (all under `orgs/{orgId}`; demo org id `demo-plant`)
Timestamps: `createdAt`/`updatedAt` are `serverTimestamp()`; every client-written doc also carries `clientCreatedAt` (epoch ms) so offline writes sort correctly before the server stamps them. UIs sort by `clientCreatedAt`.

`invites/{code}` (top level) `{orgId, role}`. Codes: `DEMO-PLANT` -> inspector, `DEMO-SUPERVISOR` -> supervisor.

`members/{uid}` `{role, inviteCode, joinedAt}`. Join = anonymous sign-in, `get invites/{code}`, create own member doc. Client stores `orgId` and `role` locally.

`skus/{skuId}` `{name, netQty, minShelfLifeDays, requiredFields[]}`.

`batches/{batchId}` `{skuId, line, shift, status, passCount, failCount, reviewCount, createdAt, updatedAt, statusChangedBy?, statusChangedAt?}`.
Inspectors may only change `passCount|failCount|reviewCount|updatedAt` (rules enforce this).

`inspections/{autoId}` (id from `collection.doc()`, works offline):
```
batchId, skuId, line, shift, platform, inspectorUid,
extracted: Extracted | null, checks: Check[], verdict, severity, confidence: number | null,
inferenceSource, model, latencyMs, tokensEst, promptVersion, routingReason,
createdOffline: bool, defectClass: DefectClass | null, note: string | null,
secondOpinion: SecondOpinion | null,
createdAt, clientCreatedAt
```
Written in ONE batched write with the batch counter `FieldValue.increment(1)` (`passCount` / `failCount` / `reviewCount`) and, when needed, the `secondOpinion` cloud job. After creation an inspector may change only `secondOpinion`, `defectClass`, `note`, `updatedAt`. The device's verdict is never overwritten; the cloud result lives inside `secondOpinion`.

**Resolved verdict.** `resolvedVerdict(inspection)` is `secondOpinion.verdict` when ALL hold: `extracted == null` (deferred read), stored `verdict == NEEDS_REVIEW`, `secondOpinion.status == "done"`, and `secondOpinion.verdict` is `PASS` or `FAIL`; otherwise the stored `verdict`. `resolvedFailedChecks` is the failed check ids of `secondOpinion.checks` when resolved, else of `checks`. This is the same condition that moves the batch counter from review to the cloud verdict (`CloudJobQueue.runSecondOpinion`). It is a display/input rule only (stored `verdict` is untouched), used by the Android History badge and result stamp, the T4 CAPA input on both platforms, and the web feed, batch page and inspection table. Vectors: `resolvedVerdict` in `shared/test_vectors.json`.

No local model and offline (Android), or the cloud call hit the Gemini free-tier quota (HTTP 429, routing event reason `QUOTA_FALLBACK`): T1 cannot run. Save the inspection as `NEEDS_REVIEW`, `inferenceSource: NONE`,
`routingReason: NO_LOCAL_MODEL`, empty `checks`, and queue `so_{id}` with reason `NO_LOCAL_MODEL`. At drain time that job
re-runs T1 `ONLY_IN_CLOUD` with the stored photo (this is a deferred read, so `imageSent: true` and the routing event
counts the image), runs the Validator, and stores the outcome in `secondOpinion` with `agreesWithDevice: false`,
`disagreements: []`, recommendation mapped from the cloud verdict (FAIL -> HOLD_PACK, NEEDS_REVIEW -> REINSPECT,
PASS -> ACCEPT) and reason `"Deferred cloud read: no on-device model was available offline."`.
The `NO_LOCAL_MODEL` second-opinion reason therefore covers three cases: no local model while offline, the local model
busy or over its quota while offline, and the cloud quota being reached (429). If a drained job hits a 429 it is released
back to `queued` WITHOUT counting the attempt, and the drainer pauses for Google's retry delay (default 30 s) before continuing.
T2 and T6 on a 429 surface the short message `Cloud quota reached (free tier). Try again in N s.` instead of the raw error.

`SecondOpinion`:
```
status: JobStatus, reason: "LOW_CONFIDENCE" | "CRITICAL" | "SCHEMA_ESCALATE" | "NO_LOCAL_MODEL", imageSent: bool, queuedAt: epoch ms,
result?: { extracted: Extracted, agreesWithDevice: bool, disagreements: [{field, deviceValue, yourValue}],
           recommendation: Recommendation, reason: string },
checks?: Check[], verdict?: Verdict, severity?: Severity,   // Validator re-run on the cloud extraction
model?: string, latencyMs?: number, completedAt?: epoch ms, error?: string
```

`cloudJobs/{jobId}` - deterministic ids for offline-safe dedupe: `so_{inspectionId}`, `capa_{batchId}`, `digest_{yyyymmdd}_{shift}`.
```
type, refId, status, attempts, claimedBy: uid | null, createdBy: uid, platform, reason,
resultId: string | null, error: string | null, createdAt, updatedAt, clientCreatedAt
```
`reason`: `secondOpinion` jobs use the SecondOpinion reason (`LOW_CONFIDENCE`, `CRITICAL`, `SCHEMA_ESCALATE`, `NO_LOCAL_MODEL`);
`capa` jobs use `FAIL_THRESHOLD` (auto, after the fail count trips) or `MANUAL` (the button); `digest` jobs use `MANUAL`.
Claim protocol (online only, at drain time): Firestore transaction reads the job; claimable when `status == queued`, or
`status == error && attempts < 3`, or `status == running && updatedAt older than 5 min`. Claim sets
`status: running, claimedBy: uid, attempts: attempts + 1, updatedAt`. Finish sets `done` + `resultId`, or `error` + `error`.
Who drains what: `secondOpinion` only by the device that created it (`createdBy == uid`, it holds the photo);
`capa` by Android or web, whoever claims first; `digest` by web.
CAPA job creation on Android: after a FAIL write, read `capa_{batchId}` (cache is fine); if it does not exist and
`shouldQueueCapa` is true, `set` it as queued.

`capas/{autoId}`:
```
batchId, report: CapaReport, status: CapaStatus, model, inferenceSource: "IN_CLOUD", latencyMs,
inspectionIds: string[], createdBy, approvedBy: uid | null, approvedAt: ts | null, decision: "hold" | "released" | null,
createdAt, clientCreatedAt
```
`CapaReport` = the T4 schema in `shared/schemas.json`. Approve (supervisor only): capa `{status: approved, approvedBy, approvedAt, decision}` and
batch `{status: hold|released, statusChangedBy, statusChangedAt, updatedAt}` in one batched write. Android listens to its batch and shows HOLD.

`routingEvents/{autoId}` - one per routing decision, written fire-and-forget (offline-safe):
```
task, modeRequested: Mode | null, inferenceSource, reason, latencyMs, tokensEst, model, online: bool, platform,
bytesToCloud: number, imageSentToCloud: bool, refId: string | null, uid, createdAt, clientCreatedAt
```
`modeRequested` is `null` for `NET` records (no routing decision was made).
`bytesToCloud` = UTF-8 bytes of the prompt text sent to cloud plus image bytes if sent; 0 for on-device.
Connectivity: when an Android device comes back online it writes `{task: "NET", reason: "OFFLINE_PERIOD", latencyMs: <offline duration ms>, inferenceSource: "NONE", ...}`. The ledger sums these as offline minutes and excludes `NET` from AI counts.

## Remote Config
Keys and defaults: `firebase/remoteconfig.template.json` (in-app defaults must match). Model ids, thresholds and budgets
are never hard-coded outside the defaults map.

## UI contract
| inferenceSource | Chip text | Colour |
|---|---|---|
| ON_DEVICE | `On-device · <base model name>` (web: `On-device · Chrome built-in`) | `#047857` |
| IN_CLOUD, local model present | `Cloud · <model id>` | `#1D4ED8` |
| IN_CLOUD, no local model | `Cloud (no local model)` | grey-blue `#475569` |
| NONE with a queued job | `Queued for cloud` | `#B45309` |
The chip text is always computed from the stored `inferenceSource`, `model` and local-model state. Never hard-coded.
Verdict labels: `PASS / पास`, `FAIL / फेल`, `REVIEW / जाँचें`.
