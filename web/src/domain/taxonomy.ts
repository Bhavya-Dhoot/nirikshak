import type { DefectClass } from "./models";
import { DEFECT_CLASSES } from "./models";

export const TAXONOMY: readonly DefectClass[] = DEFECT_CLASSES;

export const DEFECT_LABELS: Record<DefectClass, string> = {
  SEAL_LEAK: "Seal leak",
  LABEL_MISPRINT: "Label misprint",
  EXPIRY_MISSING: "Expiry missing",
  UNDERFILL: "Underfill",
  FOREIGN_MATTER: "Foreign matter",
  PACK_DAMAGE: "Pack damage",
  OTHER: "Other",
};
