# CLAUDE.md - instructions for the coding agent

You are building **Nirikshak** end to end from this pack. `GOAL.md` is the contract; `docs/` is the spec. Build in the order in `docs/BUILD_PLAN.md`. Do not ask for scope decisions that the docs already answer.

## Before writing code
1. Install Firebase Agent Skills: `claude plugin marketplace add firebase/agent-skills` then `claude plugin install firebase@firebase` (or `npx skills add firebase/agent-skills`). Connect the Firebase MCP server if available.
2. Open the live docs and **pin the versions shown there today**. Hybrid inference is Experimental and versions in this pack may be stale:
   - https://firebase.google.com/docs/ai-logic/hybrid-on-device-inference
   - https://firebase.google.com/docs/ai-logic/hybrid/android/get-started
   - https://firebase.google.com/docs/ai-logic/hybrid/android/configuration-options
   - https://firebase.google.com/docs/ai-logic/hybrid/web/get-started
   - https://firebase.google.com/docs/ai-logic/hybrid/web/generate-structured-output
   - Samples: `android/ai-samples` (gemini-hybrid), `android/snippets` HybridInferenceSnippets.kt
3. If an API name in `docs/ARCHITECTURE.md` differs from the live docs, **the live docs win**. Note the difference in `docs/DECISIONS.md`.

## Hard rules
- Every AI call goes through Firebase AI Logic. No direct Gemini REST, no other model SDK, no ML Kit OCR as a substitute for the model call.
- All model calls go through one module per platform: `android/.../ai/HybridRouter.kt` and `web/src/ai/hybridRouter.ts`. UI code never calls the SDK directly.
- Every model response records `inferenceSource` and the UI shows it as a chip. Never hard-code the chip.
- The model **extracts**; deterministic code **decides** pass/fail (`Validator`). Never ask the model for the verdict.
- Model names, thresholds and token budgets come from Remote Config with in-app defaults (`firebase/remoteconfig.template.json`). Do not use any Gemini 2.5 model name.
- On-device prompts: English, single-turn, at most one image, short output. Android request budget 3,000 estimated tokens; Web 6,000.
- Tools, grounding, chat, long context: `ONLY_IN_CLOUD`. These do not fall back by themselves.
- Android on-device inference is foreground only. Drain the cloud queue from a foreground ViewModel, not WorkManager.
- Secrets: no service-account keys, no App Check debug tokens, no `google-services.json` with restricted keys beyond the normal client config. Add a `.gitignore` first.
- Licence: Apache-2.0 `LICENSE` at repo root in the first commit.
- Synthetic data only. No real company names, labels or people.

## Repo layout to create
```
/android        Kotlin, Jetpack Compose, CameraX, minSdk 26
/web            React + Vite + TypeScript, Firebase Hosting
/firebase       firestore.rules, firestore.indexes.json, remoteconfig.template.json, firebase.json
/seed           skus.json, batches.json, label_manifest.json, generate_labels.py, seed_firestore.mjs
/docs           this pack, plus DECISIONS.md and RESULTS.md that you write
CLAUDE.md  GOAL.md  README.md  LICENSE  .gitignore
```

## Quality bar
- It is a product, not a proof of concept: empty, loading, error and offline states on every screen.
- Table-driven unit tests for the router and validator on both platforms.
- `README.md` must let a judge run the web console in under five minutes and must map features to the four judging criteria.
- Commit small and often with clear messages; the repo history is evidence the project was built in the submission window.

## When blocked
- No Nano-capable Android device or emulator: keep building; the router must work with cloud fallback and show "Cloud (no local model)". Leave device verification steps in `docs/TESTING.md` for the human.
- SDK call fails or is renamed: check the live docs and samples, fix, record in `docs/DECISIONS.md`.
