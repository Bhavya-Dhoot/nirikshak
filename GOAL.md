# GOAL

## The one sentence
Ship **Nirikshak**: a native Android app plus a Chrome web console, where every AI call goes through **Firebase AI Logic hybrid inference**, so that line inspectors in small food factories complete pack inspections **fully offline on on-device Gemini Nano**, while cloud Gemini turns critical or uncertain findings into batch-level root-cause / CAPA reports that sync to supervisors, and **every result shows where it ran**.

## Hackathon
- #BuildHybridAI 2026 (Google / Firebase, on Devpost)
- Hard deadline: **Nov 30, 2026, 2:00 PM PT = Dec 1, 2026, 3:30 AM IST**. Commits after this are not evaluated.
- Category to select: **Android** (also Web if the form allows more than one).
- Judging: four equally weighted criteria, each 1-5: Technological Implementation, Design, Potential Impact, Quality of the Idea. Tie-break in that order.

## Definition of done (all must be true)
1. Android app: pick line + SKU, photograph a pack, get PASS / FAIL / NEEDS REVIEW with an inference-source chip, with the phone in airplane mode.
2. Inspections and queued cloud jobs persist offline and drain on reconnect.
3. Cloud second opinion runs for CRITICAL or low-confidence results; a CAPA report is generated when failures cluster on a batch.
4. Web console (hosted on Firebase Hosting) shows the live feed, batch view, CAPA approve flow, shift digest, and the routing ledger.
5. Routing thresholds come from Remote Config and change behaviour without a redeploy.
6. App Check is on for AI Logic on both platforms; anonymous Auth; Firestore rules scoped per org.
7. Firebase AI Logic is imported and called at runtime in `android/` and `web/` (one obvious `HybridRouter` in each).
8. Public repo, Apache-2.0 licence visible in About, no secrets, seeded demo org so judges can test without a factory.
9. Demo video of 3 minutes or less, public on YouTube, English, showing Android and Web.
10. `docs/RESULTS.md` holds measured accuracy and latency per inference path on the seed set.

## Non-goals
- iOS (roadmap only, unless everything else is green and an Apple Intelligence device is on hand).
- A custom backend. Firebase client SDKs only; one optional seeding script.
- Voice input, multi-image prompts, on-device chat (not supported on-device).
- Any code, data or branding from an employer. New repo, synthetic data.

## Read order for the coding agent
`CLAUDE.md` -> `docs/PRD.md` -> `docs/ARCHITECTURE.md` -> `docs/ROUTING.md` -> `docs/PROMPTS.md` -> `docs/BUILD_PLAN.md` -> `docs/TESTING.md`
