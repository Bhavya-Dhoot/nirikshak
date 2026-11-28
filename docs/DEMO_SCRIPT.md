# Demo video script (target 2:50, hard limit 3:00)

Format: real phone footage (over-the-shoulder or screen record with a hand shot) plus Chrome screen capture. English voice-over and burned-in captions. Pre-download the on-device model before recording.

| Time | Picture | Voice-over |
|---|---|---|
| 0:00-0:18 | Pack line B-roll or packs on a table; paper checklist; "No signal" icon. Title: Nirikshak | "I build QC software for food factories. On the floor the Wi-Fi dies, inspectors go back to paper, and defects are found days later by the retailer. Nirikshak is a QC inspector that keeps working in a dead zone." |
| 0:18-0:45 | Phone: pick line, SKU, batch. Scan a good pack. Green PASS, chip "On-device", latency | "Point, shoot. Gemini Nano on the phone reads the label into structured JSON through Firebase AI Logic. Plain rules decide pass or fail. About a second, zero cost, and the photo never leaves the phone." |
| 0:45-1:15 | Swipe down, airplane mode ON. Scan pack with missing expiry: FAIL, still "On-device". Queue counter rises | "Now the network is gone. Nothing changes. Same speed, same checks. Results are saved offline." |
| 1:15-1:40 | Scan a pack with a torn seal: CRITICAL, "Cloud second opinion queued". Third failure on the batch | "A damaged seal is critical. The policy says critical results get a cloud second opinion, so the job waits in a queue." |
| 1:40-2:10 | Airplane mode OFF. Queue drains; chips turn "Cloud". Cut to Chrome: feed updates, CAPA report appears, supervisor approves, batch goes to HOLD; phone shows HOLD | "Back online. The queue drains. Cloud Gemini confirms the reading and, because three failures hit one batch, writes a root-cause and corrective-action report. The supervisor approves and the batch is on hold, on every device." |
| 2:10-2:32 | Routing page: change confidence threshold; next borderline scan goes to cloud. Ledger: on-device share, offline minutes, 0 photos uploaded | "Routing is a policy in Remote Config, not hard-coded. Change a threshold and the next scan routes differently. The ledger shows where every call ran." |
| 2:32-2:50 | Architecture slide; roadmap line | "One SDK, on-device first, cloud when it matters, protected by App Check, synced by Firestore. Next: goods receipt and kitchen audits. Nirikshak." |

## Recording checklist
- Phone on Do Not Disturb, brightness up, model warmed up.
- Use the seed labels printed on paper stuck to real packs.
- Show the airplane-mode icon clearly both times.
- Never claim a specific Chrome on-device model version that is not shown on screen.
- Say statistics as estimates.
