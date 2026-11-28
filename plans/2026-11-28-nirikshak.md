# Plan: Nirikshak build (2026-11-28, deadline 2026-12-01 03:30 IST)

Target: code-complete and deployed by 2026-11-30 14:00 IST; the rest is device eval, video and Devpost (human).

Constraint: wall-clock (about 50 h) plus human-gated setup (Firebase project, console enables, a Nano-capable phone).
Parallelism attacks the first; asking the human now attacks the second. Correctness across platforms is held by
`docs/CONTRACT.md` and `shared/test_vectors.json`, which both platforms test against.

Failure modes:
- Agent returns plausible but wrong SDK API -> research must quote primary sources (.d.ts, javap on the AAR); orchestrator compiles and runs tests itself before accepting.
- Agents invent divergent Firestore shapes -> single contract file; both platforms load the same test vectors.
- Two agents run Gradle/npm or git at once -> one owner per platform toolchain per wave; only the orchestrator commits.
- Agent times out mid-task -> work is file-based and owned per directory; re-brief a fresh agent on the same files.
- On-device unverifiable here (no phone; Chrome GPU borderline) -> cloud fallback path and chips; device steps left in TESTING.md; RESULTS.md only measured numbers.
- App Check enforcement locks out judges' sideloaded APK -> judge build uses the debug provider with a token injected from local.properties (never committed), stated in README.

Ledger:
- Research Android SDK -> subagent (Sonnet): web fetch + javap noise, verifiable by compile.
- Research Web SDK + Firebase CLI -> subagent (Sonnet): .d.ts reading, verifiable by tsc.
- Contract, test vectors, prompts, schemas -> orchestrator: cross-platform architecture, must be one mind.
- Android scaffold + pure domain/router + JUnit -> subagent (Sonnet): bounded, verified by `gradlew test`.
- Web scaffold + pure domain/router + vitest -> subagent (Sonnet): bounded, verified by `npm test`.
- Wave 2 (after research): Android ai+data, Android UI, Web ai+data, Web pages, README/docs -> subagents (Sonnet), disjoint file ownership, verified by build + tests + browser check.
- Firebase project creation, deploys, seeding, commits, GitHub publish -> orchestrator with founder approval (outward-facing).

Waves:
1. Research x2, Android domain, Web domain (parallel). Human: Firebase login/project, phone, GitHub approval.
2. Android ai+data, Android UI, Web ai+data, Web UI, docs (parallel, after research lands).
3. Integrate, deploy, seed, eval screens, RESULTS.md, release APK, README final.
