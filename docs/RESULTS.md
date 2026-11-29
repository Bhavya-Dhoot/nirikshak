# Results

Measured numbers only. A blank cell means the path has not been measured yet, and the reason is given below the table.

## T1 label extraction on the 30 seed labels

| Path | Model | Labels | Field accuracy | Verdict accuracy | Median latency | P90 latency |
|---|---|---|---|---|---|---|
| Cloud (forced) | `gemini-3.5-flash-lite` via Firebase AI Logic (Gemini Developer API) | 30 | 240 / 240 (100%) | 30 / 30 (100%) | 1.4 s | 1.5 s |
| On-device, Chrome (Gemini Nano, Chrome built-in) | Chrome 158 built-in model via Firebase AI Logic hybrid | 30 | 238 / 240 (99.2%) | 28 / 30 (93.3%) | 24.5 s | 30.4 s |
| On-device, Android (Gemini Nano) | | | | | | |

### Cloud run (measured 2026-11-29)
- Where: the console's Eval page (`web/src/data/evalRunner.ts`), "Run forced cloud", against project `nirik-fe193` with App Check enforced.
- What is compared: 8 fields per label (batch code, MFG, EXP, MRP, FSSAI licence, net quantity, veg mark, seal) against `seed/label_manifest.json`, then the deterministic Validator verdict against `expectedVerdict`. Net quantity and FSSAI are normalised as in `docs/CONTRACT.md`.
- Every FAIL label failed the expected check: `exp_present` (labels 23, 24), `not_expired` (25, plus `shelf_life` as the contract requires), `shelf_life` (26), `fssai_format` (27), `net_qty_match` (28), `seal_intact` (29), `veg_mark` (30). No PASS label produced a failed check.
- Latency is wall-clock from request to parsed response in the browser (Windows 11 laptop, ordinary broadband; network not characterised). Calls were spaced 4.5 s apart to stay under the free-tier limit of 15 requests per minute for `gemini-3.5-flash-lite`; the spacing is not included in the latency.
- An earlier unpaced run hit HTTP 429 (free-tier quota) on 11 of 30 labels. Those were quota refusals, not misreads; the 19 that ran were all correct. The eval now paces itself and retries once after Google's `retryDelay`.

### Chrome on-device run (measured 2026-11-29)
- Where: the hosted console (https://nirik-fe193.web.app) in Google Chrome 158 on the same Windows 11 laptop (16 cores, 32 GB RAM, RTX A2000 Laptop 4 GB). The model was downloaded through the console's own "Download model" button (about 8 minutes).
- All 30 calls ran on the device (`inferenceSource = ON_DEVICE`, chip "On-device · Chrome built-in"); none fell back to the cloud.
- Misses: label 29 (torn seal read as intact, so PASS instead of FAIL) and label 30 (veg mark read as present, so PASS instead of FAIL). Both are the subtle visual defects; every printed text field except those two was read correctly.
- Latency is slow on this machine (median 24.5 s): the GPU has 4096 MiB, at or below Chrome's stated "more than 4 GB" requirement, so Chrome appears to run the model on the CPU path. Not verified which backend Chrome chose.
- Prompt version: T1 `v1` (the run started before Remote Config switched to `v2`).

### Android (Redmi Note 10, no on-device model), measured 2026-11-29
Not a 30-label run; single scans during the end-to-end test, all `Cloud (no local model)`:
- `label_03` with prompt `v1`: every printed field correct, seal read `UNCLEAR`, so REVIEW. After switching Remote Config to prompt `v2` (explicit seal definition), the same label read seal `INTACT` and PASS, 2.9 s. No app release was needed.
- Online FAIL labels 24, 27 and 30: FAIL in 3.7 s, 2.9 s and 2.3 s, each failing the expected check.
- Offline (airplane mode, Wi-Fi off): labels 24 and 27 saved as REVIEW with a queued cloud read; the queue survived a force-stop; on reconnect both drained in about 20 s and the cloud reads found `exp_present` and `fssai_format` failures. A `NET` event recorded the 23.9 s offline period.
- CAPA: the third FAIL on batch `B-OC-2611A` queued `capa_B-OC-2611A`; the phone ran T4 on `gemini-3.8-flash` (159 s) and wrote a draft report recommending HOLD with three cited root causes. Approving it with Hold in the Chrome console put the phone's batch banner on HOLD.
- Second run, recorded for the demo video (batch `B-MB-2611A`): two packs scanned offline were saved as REVIEW; after reconnect their cloud reads returned FAIL (`not_expired` and `shelf_life` on a bar that expired 2026-11-23; `net_qty_match` on the other). The next online scan failed `net_qty_match`, making the third FAIL; the CAPA was approved in the console and the phone showed HOLD. Batch counters ended at 3 PASS, 3 FAIL, 0 REVIEW. This run exposed a display bug (the offline packs still showed REVIEW), fixed in v1.0.1.

### Caveats
- The seed labels are clean synthetic renders with large type (`seed/generate_labels.py`). Real pack photos (glare, curvature, small print) will score lower. These numbers show the pipeline works end to end, not field accuracy on real packs.
- Label dates are relative to the day they were generated (2026-11-28); run on 2026-11-29. Regenerate the labels before re-running on a later date, because the short-shelf-life bread label becomes expired after a few days.

### Not yet measured
- **Android on-device:** the only test phone (Redmi Note 10, custom Android 15 ROM) has no AICore, so Gemini Nano cannot run on it. On that phone the app uses the cloud path and shows "Cloud (no local model)". To measure: install the APK on a supported phone, download the model on the Model screen, then Eval > "Run".

## Unit tests
- Web: `cd web && npm test` (vitest, includes every case in `shared/test_vectors.json`).
- Android: `cd android && ./gradlew test` (JUnit, same vectors).
