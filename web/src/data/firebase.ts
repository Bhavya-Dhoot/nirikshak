import { initializeApp, type FirebaseApp } from "firebase/app";
import { initializeAppCheck, ReCaptchaEnterpriseProvider } from "firebase/app-check";
import { getAuth, type Auth } from "firebase/auth";
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager, type Firestore } from "firebase/firestore";
import { getRemoteConfig, type RemoteConfig } from "firebase/remote-config";

declare global {
  // eslint-disable-next-line no-var
  var FIREBASE_APPCHECK_DEBUG_TOKEN: boolean | string | undefined;
}

// Read each variable by its full name: aliasing import.meta.env makes Vite inline every VITE_* value
// (including the dev-only App Check debug token) into the production bundle.
const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY as string | undefined,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID as string | undefined,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET as string | undefined,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID as string | undefined,
  appId: import.meta.env.VITE_FIREBASE_APP_ID as string | undefined,
};

export const isFirebaseConfigured = Boolean(firebaseConfig.apiKey);
export const CONFIG_MISSING_MESSAGE =
  "Firebase config missing: set the VITE_FIREBASE_* values in web/.env.local (see web/.env.example), or run with VITE_USE_MOCK=1.";

export interface Services { app: FirebaseApp; auth: Auth; db: Firestore; rc: RemoteConfig; }
let services: Services | null = null;

/** Initialises Firebase once. App Check is set up first so no other service sends an unattested request. */
export function getServices(): Services {
  if (!isFirebaseConfigured) throw new Error(CONFIG_MISSING_MESSAGE);
  if (services) return services;

  const app = initializeApp(firebaseConfig);

  const siteKey = import.meta.env.VITE_RECAPTCHA_SITE_KEY as string | undefined;
  if (import.meta.env.DEV) globalThis.FIREBASE_APPCHECK_DEBUG_TOKEN = (import.meta.env.VITE_APPCHECK_DEBUG_TOKEN as string | undefined) || true;
  if (siteKey || import.meta.env.DEV) {
    initializeAppCheck(app, {
      // The debug provider ignores the key in dev, so a placeholder is fine there.
      provider: new ReCaptchaEnterpriseProvider(siteKey || "dev-debug-no-site-key"),
      isTokenAutoRefreshEnabled: true,
    });
  } else {
    console.warn("App Check not initialised: VITE_RECAPTCHA_SITE_KEY is empty. Enforced backends will reject requests.");
  }

  const db = initializeFirestore(app, {
    localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }),
  });
  services = { app, auth: getAuth(app), db, rc: getRemoteConfig(app) };
  return services;
}
