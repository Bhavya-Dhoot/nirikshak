# Nirikshak build pack

One-shot pack for the #BuildHybridAI 2026 entry. Hand this folder to a coding agent and say:

> Read GOAL.md and CLAUDE.md, then build the whole project as specified in docs/. Follow docs/BUILD_PLAN.md in order and stop only at the human steps listed there.

**Nirikshak** (Hindi: inspector) is an offline-first quality-control inspector for small food factories. On-device Gemini Nano checks every pack on a floor with no signal; cloud Gemini writes batch-level root-cause and corrective-action reports when the network returns.

| File | What it is |
|---|---|
| `GOAL.md` | The goal, definition of done, non-goals |
| `CLAUDE.md` | Rules for the coding agent |
| `docs/PRD.md` | Product requirements |
| `docs/IDEA_SELECTION.md` | Why this idea: scoring and adversarial review |
| `docs/ARCHITECTURE.md` | Stack, modules, data model, security |
| `docs/ROUTING.md` | The hybrid routing policy |
| `docs/PROMPTS.md` | Prompts and JSON schemas |
| `docs/DESIGN.md` | Screens, states, visual language |
| `docs/BUILD_PLAN.md` | Ordered build phases and human steps |
| `docs/TESTING.md` | Test plan and results template |
| `docs/DEMO_SCRIPT.md` | 3-minute video script |
| `docs/DEVPOST_SUBMISSION.md` | Draft Devpost text |
| `docs/SUBMISSION_CHECKLIST.md` | Rule-by-rule checklist |
| `docs/RISKS.md` | Risks and things to verify |
| `docs/README_TEMPLATE.md` | README for the product repo |
| `firebase/` | Firestore rules, indexes, Remote Config template, firebase.json |
| `seed/` | Synthetic SKUs, batches, label manifest, label generator |

## Three things only the human can do
1. Confirm a phone with on-device Gemini Nano is available (see `docs/RISKS.md`). Without one, make Web the hero platform.
2. Create the Firebase project, enable AI Logic (Gemini Developer API), App Check, Anonymous Auth, Firestore, Remote Config, Hosting.
3. Record and upload the video, and submit on Devpost.
