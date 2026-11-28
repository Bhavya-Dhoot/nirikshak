// Seeds the demo org. Usage: GOOGLE_CLOUD_PROJECT=<id> node seed/seed_firestore.mjs
// Auth: Application Default Credentials (gcloud auth application-default login). Never commit a key file.
import { readFileSync } from "node:fs";
import { initializeApp, applicationDefault } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

const here = new URL(".", import.meta.url);
const skus = JSON.parse(readFileSync(new URL("skus.json", here)));
const { org, invites, batches } = JSON.parse(readFileSync(new URL("batches.json", here)));

initializeApp({ credential: applicationDefault() });
const db = getFirestore();
const w = db.batch();
const orgRef = db.doc(`orgs/${org.id}`);
w.set(orgRef, { name: org.name, plant: org.plant, createdAt: FieldValue.serverTimestamp() });
for (const i of invites) w.set(db.doc(`invites/${i.code}`), { orgId: i.orgId, role: i.role });
for (const { id, ...s } of skus) w.set(orgRef.collection("skus").doc(id), s);
for (const { id, ...b } of batches)
  w.set(orgRef.collection("batches").doc(id), { ...b, passCount: 0, failCount: 0, reviewCount: 0, createdAt: FieldValue.serverTimestamp() });
await w.commit();
console.log(`Seeded ${org.id}: ${skus.length} SKUs, ${batches.length} batches, ${invites.length} invites`);
