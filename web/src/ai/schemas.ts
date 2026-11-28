import schemas from "../../../shared/schemas.json";

export type JsonObject = Record<string, unknown>;
export type SchemaTask = "T1" | "T2" | "T3" | "T4";
const TABLE = schemas as unknown as Record<string, JsonObject>;

/** OpenAPI-subset schema exactly as shared/schemas.json (Gemini `responseSchema`). */
export function cloudSchema(task: SchemaTask): JsonObject {
  const s = TABLE[task];
  if (!s) throw new Error(`No schema for ${task}`);
  return s;
}

function convert(node: unknown): unknown {
  if (Array.isArray(node)) return node.map(convert);
  if (node === null || typeof node !== "object") return node;
  const o = node as JsonObject;
  const out: JsonObject = {};
  for (const [k, v] of Object.entries(o)) {
    if (k === "nullable") continue;
    out[k] = convert(v);
  }
  if (o.nullable === true && typeof o.type === "string") out.type = [o.type, "null"];
  return out;
}

/** Plain JSON Schema for Chrome's `responseConstraint`: `nullable: true` becomes `type: [t, "null"]`. */
export function onDeviceSchema(task: SchemaTask): JsonObject {
  return convert(cloudSchema(task)) as JsonObject;
}
