# Risks and things to verify

## Verify first
| Item | Why | How |
|---|---|---|
| A phone with on-device Gemini Nano | Hero flow depends on it | Model screen / `checkStatus()` and base model name. Research listed Pixel 10 and 11 series, Galaxy S25 and S26 series, recent Fold/Flip, OnePlus 13/15, vivo X200/X300, and others; lists conflicted for Pixel 9 |
| SDK versions and API names | Experimental; sources disagreed | Live Firebase get-started pages |
| Which on-device model `PREVIEW` selects | Hackathon says "Gemini Nano 4" | Show the reported base model name; do not claim more |
| On-device output ceiling | Docs conflict (256 vs 4K tokens) | Keep outputs short |
| Cloud model names | Change often | Keep in Remote Config |

## Risks
| Risk | Mitigation |
|---|---|
| No supported phone | Borrow one; otherwise make Web the hero, select Web/Chrome, and keep Android as cloud-fallback |
| Model download takes minutes | Download before recording; progress UI |
| Extraction errors | Rules decide; low confidence escalates; publish accuracy |
| Judges cannot run on-device | Cloud fallback everywhere; video proves the local path; requirements in README |
| "Nano 4 on Chrome" not documented | Do not name a Chrome model version |
| Per-app on-device quota or BUSY | Backoff, then cloud |
| Public demo invite codes | Stated trade-off; App Check on; demo org only |
| Employer IP | New repo, synthetic data, no branding; tell the employer if entering has any link to work |
| Possible automated judging | README mirrors the four criteria in plain words |
| Statistics challenged | Cite sources; call them estimates |

## Not verified in research
Devpost Updates, FAQ, Discussions, Discord and the project gallery could not be read. Check them for rule clarifications before submitting. The crowded-category view came from public GitHub repos only.
