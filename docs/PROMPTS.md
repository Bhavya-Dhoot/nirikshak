# Prompts and schemas

Store prompts as versioned constants (`prompt_t1_version` etc. in Remote Config selects the version). On-device prompts are English, single-turn, short.

## T1 - label and seal extraction (on-device preferred)
**Prompt (v1)**
```
You are a packaging QC extractor. Read only what is printed on the pack in the photo.
Return JSON matching the schema. If a field is not visible, use null. Do not guess.
SKU: {sku_name}. Expected net quantity: {net_qty}.
Fields: batch code, manufacturing date, expiry or best-before date, MRP, FSSAI licence number (14 digits), net quantity, veg mark.
Seal: INTACT, DAMAGED or UNCLEAR.
Dates as YYYY-MM-DD when the day is printed, else YYYY-MM.
confidence: 0 to 1, how sure you are of the whole reading.
```
**Short variant (retry)**
```
Read the pack label. Return JSON only. Use null for anything not visible. SKU: {sku_name}.
```
**Schema** (use the same shape for cloud `responseSchema` and web on-device `responseConstraint`)
```json
{
  "type": "object",
  "properties": {
    "batchCode":    {"type": "string", "nullable": true},
    "mfgDate":      {"type": "string", "nullable": true},
    "expDate":      {"type": "string", "nullable": true},
    "mrp":          {"type": "string", "nullable": true},
    "fssaiLicence": {"type": "string", "nullable": true},
    "netQty":       {"type": "string", "nullable": true},
    "vegMark":      {"type": "string", "enum": ["PRESENT", "ABSENT", "UNCLEAR"]},
    "seal":         {"type": "string", "enum": ["INTACT", "DAMAGED", "UNCLEAR"]},
    "legibility":   {"type": "string", "enum": ["GOOD", "POOR"]},
    "confidence":   {"type": "number"}
  },
  "required": ["vegMark", "seal", "legibility", "confidence"]
}
```
Keep the expected output well under 256 tokens.

## Validator (deterministic, not a prompt)
| Check id | Rule | Severity on fail |
|---|---|---|
| `batch_present` | batchCode not null | MAJOR |
| `mfg_present` | mfgDate parses | MAJOR |
| `exp_present` | expDate parses | CRITICAL |
| `exp_after_mfg` | expDate > mfgDate | CRITICAL |
| `not_expired` | expDate >= today | CRITICAL |
| `shelf_life` | expDate - today >= sku.minShelfLifeDays | MAJOR |
| `fssai_format` | matches `^\d{14}$` | CRITICAL when null, MAJOR when malformed |
| `mrp_present` | mrp not null | MAJOR |
| `net_qty_match` | normalised netQty equals sku.netQty | MAJOR |
| `veg_mark` | PRESENT | MAJOR when ABSENT; review when UNCLEAR |
| `seal_intact` | INTACT | CRITICAL when DAMAGED; review when UNCLEAR |
| `legible` | GOOD | MINOR |
Each check outputs `{id, pass, evidence, severity}`. Verdict rules are in the PRD, section 8.

## T2 - defect note classification (on-device preferred)
```
Classify this factory defect note into exactly one class.
Note: "{note}"
```
Schema: `{"type":"string","enum":["SEAL_LEAK","LABEL_MISPRINT","EXPIRY_MISSING","UNDERFILL","FOREIGN_MATTER","PACK_DAMAGE","OTHER"]}`

## T3 - cloud second opinion
Input: SKU spec, the on-device JSON, the failed checks, and the photo only if `second_opinion_send_image` is true.
```
You are a senior food-packaging QC reviewer. An on-device model read this pack and rules flagged it.
SKU spec: {sku_json}
On-device reading: {extracted_json}
Rule results: {checks_json}
Re-read the pack if an image is attached. Return the same extraction schema, plus:
agreesWithDevice (boolean), disagreements (list of {field, deviceValue, yourValue}), recommendation (HOLD_PACK, REINSPECT, ACCEPT), reason (max 40 words).
```

## T4 - batch CAPA (cloud, thinking on)
Input: batch metadata and up to 200 inspection summaries (id, time, verdict, failed check ids, defect class, note).
```
You are a QA lead writing an 8D-lite report for a food packaging batch.
Use only the evidence given. Cite inspection ids for every cause. Be specific and practical for a small plant.
Batch: {batch_json}
Inspections: {inspections_json}
```
Schema
```json
{"problemStatement":"string",
 "suspectedRootCauses":[{"cause":"string","evidenceInspectionIds":["string"],"likelihood":"HIGH|MEDIUM|LOW"}],
 "containment":["string"],
 "correctiveActions":[{"action":"string","owner":"string","dueInDays":0}],
 "preventiveActions":["string"],
 "holdBatch":true,
 "rationale":"string"}
```

## T5 - shift digest (routed by size)
```
Summarise this shift's QC results for a supervisor in at most 120 words:
totals, top defect classes, lines needing attention, one recommended action.
Data: {shift_stats_json}
```
Plain text output. Send aggregated stats, not raw inspections, so most shifts fit on-device.

## T6 - Hindi SOP explainer (cloud)
```
Explain to a line inspector, in simple Hindi (Devanagari), why this pack failed and what to do next.
Max 60 words, 3 numbered steps. Failed checks: {failed_checks_json}. SKU: {sku_name}.
```
