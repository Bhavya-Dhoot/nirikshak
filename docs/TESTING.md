# Testing

## How to run
Both platforms load the same vectors from `shared/test_vectors.json`.

| Platform | Command | Notes |
|---|---|---|
| Web | `cd web && npm install && npm test` | vitest; `npm run typecheck` for types |
| Android | `cd android && ./gradlew test` | JUnit; the vectors path is passed as the `nirikshak.vectors` system property by `android/app/build.gradle.kts`. On Windows use `gradlew.bat test` |

Unit tests need no Firebase project, device or network. The device tests below do.

## Unit tests (both platforms, table-driven)
**Validator**
| Case | Input | Expected |
|---|---|---|
| Clean pack | all fields valid, seal INTACT, shelf life ok | PASS |
| Missing expiry | expDate null | FAIL, CRITICAL, `exp_present` |
| Expired | expDate yesterday | FAIL, CRITICAL, `not_expired` |
| Exp before mfg | exp < mfg | FAIL, CRITICAL |
| Short shelf life | exp - today < minShelfLifeDays | FAIL, MAJOR |
| FSSAI 13 digits | malformed | FAIL, MAJOR |
| FSSAI null | missing | FAIL, CRITICAL |
| Net qty "200 g" vs "200g" | normalised equal | pass on `net_qty_match` |
| Net qty mismatch | 180g vs 200g | FAIL, MAJOR |
| Seal damaged | DAMAGED | FAIL, CRITICAL |
| Seal unclear | UNCLEAR, rest fine | NEEDS REVIEW |
| Poor legibility, all read | POOR | PASS with MINOR note |
| Month-only dates | "2026-11", "2027-05" | parsed, end-of-month logic for expiry |

**Router decision**
| Case | Expected mode / reason |
|---|---|
| T1, online, 600 tokens | PREFER_ON_DEVICE / DEFAULT_LOCAL |
| T1, 3,500 tokens (Android) | ONLY_IN_CLOUD / SIZE |
| T4 online | ONLY_IN_CLOUD / POLICY |
| T4 offline | queued / OFFLINE_QUEUED |
| T5 web 5,000 tokens | PREFER_ON_DEVICE |
| T5 web 7,000 tokens | ONLY_IN_CLOUD / SIZE |
| Task flagged needsTools | ONLY_IN_CLOUD / CAPABILITY |
| Post: confidence 0.6, threshold 0.75, on-device | queue T3 / LOW_CONFIDENCE |
| Post: CRITICAL, critical_always_cloud true | queue T3 / CRITICAL |
| Post: result already from cloud | no T3 |
| Schema parse fails twice, offline | NEEDS REVIEW + queue |

**Schema parsing:** valid JSON, JSON wrapped in code fences, missing optional fields, unknown enum value.

## Device tests [HUMAN]
Preconditions: the Firebase project is deployed and seeded (README "Run locally"), the debug build has its App Check debug token registered, and the 30 images in `seed/labels/` are open on a second screen (ground truth in `seed/label_manifest.json`). The Eval screen in the app and the Eval page in the web console produce the numbers for `docs/RESULTS.md`; copy them, do not retype from memory.

1. **Model screen.** Open the Model screen. Record the status, the base model name it reports, device model and OS version in `RESULTS.md`. On a phone without AICore (for example the Redmi Note 10 on a custom Android 15 ROM) expect `unavailable` and the chip "Cloud (no local model)"; on-device cannot be verified there, so do not report an on-device row from it.
2. **Evaluation (Android).** Join with `DEMO-PLANT`, open the Eval screen, and run all 30 labels with the default routing (on-device where available). Then run the same 30 with the "force cloud" toggle on. Copy field accuracy, verdict accuracy and median / P90 latency per path into the table below and `RESULTS.md`.
3. **Evaluation (web).** Join with `DEMO-SUPERVISOR`, open the console's Eval page, and run the 30 labels on Chrome with the local model downloaded (use the model button, which needs a click), then with it unavailable or forced to cloud. Record which chip each run showed.
4. **Airplane mode.** Turn on airplane mode and do 10 inspections, including 3 failures on one batch. Reconnect. Expect: all 10 in Firestore, second opinions returned, one CAPA created, visible on web within seconds.
5. **Queue survives a restart.** Kill and reopen the app while offline with jobs queued; the queue is intact. With no local model and offline, the inspection is saved as NEEDS REVIEW and a deferred cloud read is queued.
6. **Remote Config.** Change `ondevice_conf_threshold` in Remote Config to 0.95, publish, then refresh in the app. Borderline scans now queue second opinions.
7. **Web on-device.** On a machine with Chrome's local model, the shift digest shows On-device. On a machine without, it shows Cloud (no local model).
8. **App Check.** A request from an unregistered build, or with no token, is rejected.

## RESULTS.md template
| Path | Model | Labels | Field accuracy | Verdict accuracy | Median latency | P90 latency |
|---|---|---|---|---|---|---|
| On-device | | 30 | | | | |
| Cloud | | 30 | | | | |

Also record: device model, OS version, base model name, date, and known failure patterns. Publish honest numbers.
