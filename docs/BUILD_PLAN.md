# Build plan

Ordered phases. Each ends with a commit and a check. **[HUMAN]** marks steps the agent cannot do.

## Phase 0 - Setup
- **[HUMAN]** Create Firebase project. Enable: AI Logic (Gemini Developer API), App Check, Anonymous Auth, Firestore, Remote Config, Hosting. Register an Android app (`app.nirikshak`) and a Web app. Provide `google-services.json` and the web config.
- **[HUMAN]** Confirm the Android test phone reports an on-device model (Phase 2 Model screen will show it).
- Agent: repo, `.gitignore`, Apache-2.0 `LICENSE`, README from `README_TEMPLATE.md`, install Firebase Agent Skills, copy `firebase/` files, deploy rules, indexes and Remote Config template.
- Agent: run `seed/generate_labels.py`, then `seed/seed_firestore.mjs`.
- Check: seeded org visible in the console.

## Phase 1 - Shared logic
- Validator, severity, taxonomy, schemas, token estimator, router decision function as pure code on both platforms, with table-driven tests from `TESTING.md`.
- Check: all unit tests pass.

## Phase 2 - Android core
- Firebase init, App Check, anonymous auth, join flow, Remote Config repo.
- Model lifecycle screen.
- HybridRouter with T1; camera capture; Result screen with source chip.
- Check: scan a seed label on a real phone; on-device chip appears; airplane mode still works.

## Phase 3 - Android offline and escalation
- Firestore writes with counters; history; offline banner.
- CloudJobQueue; T3 second opinion with diff; T2 note classification; T6 Hindi explainer.
- routingEvents logging.
- Check: 10 offline inspections, reconnect, jobs drain, nothing lost.

## Phase 4 - Web console
- Auth and join as supervisor; Feed; Batch; CAPA generation (T4) and approval; Digest (T5) with size routing; Ledger; Routing page.
- Deploy to Hosting with App Check.
- Check: a failure on the phone appears on the web within seconds; CAPA generated at the third failure.

## Phase 5 - Polish and proof
- All empty/loading/error/offline states; Hindi labels; dark theme; accessibility pass.
- Run the 30-label evaluation on device and cloud; write `docs/RESULTS.md`.
- README: architecture diagram, judging-criteria map, run instructions, requirements, sources for statistics.
- Release APK and link.

## Phase 6 - Submission
- **[HUMAN]** Record video per `DEMO_SCRIPT.md`, upload public to YouTube.
- **[HUMAN]** Paste `DEVPOST_SUBMISSION.md` into Devpost, attach links, walk `SUBMISSION_CHECKLIST.md`, submit before Nov 30, 2:00 PM PT (Dec 1, 3:30 AM IST).

## If time runs short, cut in this order
Stretch items -> T6 Hindi explainer -> Digest page -> dark theme. Never cut: T1 offline flow, source chip, queue drain, CAPA on web, ledger, App Check.
