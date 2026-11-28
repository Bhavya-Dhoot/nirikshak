# Results

Measured numbers only. A blank cell means the path has not been measured yet, and the reason is given below the table.

## T1 label extraction on the 30 seed labels

| Path | Model | Labels | Field accuracy | Verdict accuracy | Median latency | P90 latency |
|---|---|---|---|---|---|---|
| Cloud (forced) | `gemini-3.5-flash-lite` via Firebase AI Logic (Gemini Developer API) | 30 | 240 / 240 (100%) | 30 / 30 (100%) | 1.4 s | 1.5 s |
| On-device, Chrome (Gemini Nano) | | | | | | |
| On-device, Android (Gemini Nano) | | | | | | |

### Cloud run (measured 2026-11-29)
- Where: the console's Eval page (`web/src/data/evalRunner.ts`), "Run forced cloud", against project `nirik-fe193` with App Check enforced.
- What is compared: 8 fields per label (batch code, MFG, EXP, MRP, FSSAI licence, net quantity, veg mark, seal) against `seed/label_manifest.json`, then the deterministic Validator verdict against `expectedVerdict`. Net quantity and FSSAI are normalised as in `docs/CONTRACT.md`.
- Every FAIL label failed the expected check: `exp_present` (labels 23, 24), `not_expired` (25, plus `shelf_life` as the contract requires), `shelf_life` (26), `fssai_format` (27), `net_qty_match` (28), `seal_intact` (29), `veg_mark` (30). No PASS label produced a failed check.
- Latency is wall-clock from request to parsed response in the browser (Windows 11 laptop, ordinary broadband; network not characterised). Calls were spaced 4.5 s apart to stay under the free-tier limit of 15 requests per minute for `gemini-3.5-flash-lite`; the spacing is not included in the latency.
- An earlier unpaced run hit HTTP 429 (free-tier quota) on 11 of 30 labels. Those were quota refusals, not misreads; the 19 that ran were all correct. The eval now paces itself and retries once after Google's `retryDelay`.

### Caveats
- The seed labels are clean synthetic renders with large type (`seed/generate_labels.py`). Real pack photos (glare, curvature, small print) will score lower. These numbers show the pipeline works end to end, not field accuracy on real packs.
- Label dates are relative to the day they were generated (2026-11-28); run on 2026-11-29. Regenerate the labels before re-running on a later date, because the short-shelf-life bread label becomes expired after a few days.

### Not yet measured
- **Chrome on-device:** the measuring machine's `LanguageModel` model was not downloaded, and the browser used for the run was not Google Chrome. To measure: open the console in desktop Chrome, click "Download model" in the header, wait for "Available", then Eval > "Run on-device preferred".
- **Android on-device:** the only test phone (Redmi Note 10, custom Android 15 ROM) has no AICore, so Gemini Nano cannot run on it. On that phone the app uses the cloud path and shows "Cloud (no local model)". To measure: install the APK on a supported phone, download the model on the Model screen, then Eval > "Run".

## Unit tests
- Web: `cd web && npm test` (vitest, includes every case in `shared/test_vectors.json`).
- Android: `cd android && ./gradlew test` (JUnit, same vectors).
