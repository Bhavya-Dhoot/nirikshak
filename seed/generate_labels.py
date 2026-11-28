"""Generate 30 synthetic pack-label images plus label_manifest.json (ground truth).

Usage: python seed/generate_labels.py [output_dir]      (requires: pip install pillow)
All brands, licence numbers and codes are invented. Dates are relative to the run date,
so regenerate before the evaluation run.
"""
import json, random, sys
from datetime import date, timedelta
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(sys.argv[1] if len(sys.argv) > 1 else Path(__file__).parent / "labels")
SKUS = json.loads((Path(__file__).parent / "skus.json").read_text())
random.seed(7)
TODAY = date.today()

# (count, defect, expected verdict, expected failed check)
PLAN = [(22, None, "PASS", None), (2, "EXPIRY_MISSING", "FAIL", "exp_present"),
        (1, "EXPIRED", "FAIL", "not_expired"), (1, "SHORT_SHELF_LIFE", "FAIL", "shelf_life"),
        (1, "FSSAI_MALFORMED", "FAIL", "fssai_format"), (1, "NET_QTY_MISMATCH", "FAIL", "net_qty_match"),
        (1, "SEAL_DAMAGED", "FAIL", "seal_intact"), (1, "VEG_MARK_ABSENT", "FAIL", "veg_mark")]

def font(size):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/Library/Fonts/Arial Bold.ttf", "C:/Windows/Fonts/arialbd.ttf"):
        try: return ImageFont.truetype(p, size)
        except OSError: pass
    return ImageFont.load_default()

def make(idx, sku, defect):
    mfg = TODAY - timedelta(days=random.randint(1, 10))
    exp = mfg + timedelta(days=sku["minShelfLifeDays"] * 2 + 30)
    f = {"batchCode": f"{sku['id'][4:6].upper()}{mfg:%d%m}{random.choice('ABC')}{random.randint(10,99)}",
         "mfgDate": mfg.isoformat(), "expDate": exp.isoformat(), "mrp": f"Rs {random.choice([20,45,60,85])}.00",
         "fssaiLicence": "1" + "".join(random.choice("0123456789") for _ in range(13)),
         "netQty": sku["netQty"], "vegMark": "PRESENT", "seal": "INTACT"}
    if defect == "EXPIRY_MISSING": f["expDate"] = None
    if defect == "EXPIRED": f["mfgDate"] = (TODAY - timedelta(days=400)).isoformat(); f["expDate"] = (TODAY - timedelta(days=5)).isoformat()
    if defect == "SHORT_SHELF_LIFE": f["expDate"] = (TODAY + timedelta(days=max(1, sku["minShelfLifeDays"] // 3))).isoformat()
    if defect == "FSSAI_MALFORMED": f["fssaiLicence"] = f["fssaiLicence"][:11]
    if defect == "NET_QTY_MISMATCH": f["netQty"] = "180 g" if sku["netQty"] != "180 g" else "150 g"
    if defect == "SEAL_DAMAGED": f["seal"] = "DAMAGED"
    if defect == "VEG_MARK_ABSENT": f["vegMark"] = "ABSENT"

    img = Image.new("RGB", (900, 1200), (247, 241, 226)); d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 900, 70], fill=(150, 150, 150))                      # seal band
    d.text((30, 20), "TEAR HERE  - - - - - - - - - - - - - - - -", font=font(26), fill=(60, 60, 60))
    if f["seal"] == "DAMAGED":                                               # visible tear across the seal
        d.polygon([(380, 0), (470, 70), (430, 150), (520, 70), (560, 0)], fill=(20, 20, 20))
        d.text((300, 160), "SEAL TORN / OPEN", font=font(30), fill=(160, 0, 0))
    d.text((60, 230), sku["name"].rsplit(" ", 2)[0], font=font(50), fill=(90, 40, 10))
    if f["vegMark"] == "PRESENT":
        d.rectangle([760, 340, 840, 420], outline=(0, 130, 0), width=6); d.ellipse([780, 360, 820, 400], fill=(0, 130, 0))
    y = 480
    rows = [("Net Qty", f["netQty"]), ("Batch No", f["batchCode"]), ("MFG", f["mfgDate"]),
            ("EXP", f["expDate"] or ""), ("MRP (incl. taxes)", f["mrp"]), ("FSSAI Lic. No.", f["fssaiLicence"])]
    for k, v in rows:
        d.text((60, y), f"{k}:", font=font(36), fill=(30, 30, 30)); d.text((460, y), v, font=font(36), fill=(0, 0, 0)); y += 90
    d.text((60, 1120), "Synthetic label for testing. Not a real product.", font=font(22), fill=(120, 120, 120))
    name = f"label_{idx:02d}.png"; img.save(OUT / name)
    return name, f

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    manifest, idx = [], 1
    for count, defect, verdict, check in PLAN:
        for _ in range(count):
            sku = SKUS[idx % len(SKUS)]
            name, truth = make(idx, sku, defect)
            manifest.append({"file": name, "skuId": sku["id"], "defect": defect, "expectedVerdict": verdict,
                             "expectedFailedCheck": check, "truth": truth})
            idx += 1
    (OUT.parent / "label_manifest.json").write_text(json.dumps(manifest, indent=2))
    print(f"wrote {len(manifest)} labels to {OUT}")

if __name__ == "__main__":
    main()
