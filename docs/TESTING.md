# Testing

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
1. Model screen shows status and base model name. Record it in `RESULTS.md`.
2. Evaluation: scan all 30 seed labels (printed or on a second screen). Then run the same set forced to cloud (debug toggle). Fill the table below.
3. Airplane mode: 10 inspections, including 3 failures on one batch. Reconnect. Expect: all 10 in Firestore, second opinions returned, one CAPA created, visible on web.
4. Kill and reopen the app while offline with jobs queued: queue survives.
5. Change `ondevice_conf_threshold` in Remote Config to 0.95, refresh: borderline scans now queue second opinions.
6. Web on a machine with Chrome's local model: digest shows On-device. On a machine without: Cloud (no local model).
7. App Check: a request from an unregistered build is rejected.

## RESULTS.md template
| Path | Model | Labels | Field accuracy | Verdict accuracy | Median latency | P90 latency |
|---|---|---|---|---|---|---|
| On-device | | 30 | | | | |
| Cloud | | 30 | | | | |

Also record: device model, OS version, base model name, date, and known failure patterns. Publish honest numbers.
