// The one Firebase app of the React web app (npm `firebase`, modular API) — the TypeScript twin of
// the former Compose/wasm web app's `init.js` header. Keys come from Vite env (`web/.env.local`, written from
// local.properties by `scripts/write-env-local.mjs`; CI passes them as env), never from a tracked file.
import { initializeApp, type FirebaseApp, type FirebaseOptions } from 'firebase/app';

// Public project constants, the same values `.cloudflare/build.sh` hardcodes (visible in every
// Firebase URL and APK): not secrets.
const PROJECT_ID = 'aichecklists-40230';
const STORAGE_BUCKET = 'aichecklists-40230.firebasestorage.app';
const MESSAGING_SENDER_ID = '27698629989';
const FIREBASE_AUTH_DOMAIN = 'aichecklists-40230.firebaseapp.com';

/**
 * Auth domain for the current origin. Production serves the app on `*.gisti-ai.com`, whose worker
 * reverse-proxies `/__/auth/*` to Firebase, so the sign-in handler is same-origin (no third-party
 * storage, Safari ITP-safe). Any other origin (localhost, a preview URL) uses the Firebase domain.
 * `VITE_FIREBASE_AUTH_DOMAIN` overrides both.
 */
export function resolveAuthDomain(hostname: string, override: string | undefined): string {
  if (override) return override;
  return hostname === 'gisti-ai.com' || hostname.endsWith('.gisti-ai.com') ? hostname : FIREBASE_AUTH_DOMAIN;
}

/** Null when the build has no Firebase web key — the caller reports it instead of starting half-configured. */
export function firebaseOptionsFromEnv(env: ImportMetaEnv, hostname: string): FirebaseOptions | null {
  const apiKey = env.VITE_FIREBASE_API_KEY;
  const appId = env.VITE_FIREBASE_APP_ID;
  if (!apiKey || !appId) return null;
  return {
    apiKey,
    appId,
    authDomain: resolveAuthDomain(hostname, env.VITE_FIREBASE_AUTH_DOMAIN),
    projectId: PROJECT_ID,
    storageBucket: STORAGE_BUCKET,
    messagingSenderId: MESSAGING_SENDER_ID,
    ...(env.VITE_FIREBASE_MEASUREMENT_ID ? { measurementId: env.VITE_FIREBASE_MEASUREMENT_ID } : {}),
  };
}

export function createFirebaseApp(): FirebaseApp {
  const options = firebaseOptionsFromEnv(import.meta.env, location.hostname);
  if (!options) {
    throw new Error(
      'Firebase web config is missing: set VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID ' +
        '(locally: `npm run env:local` writes web/.env.local from local.properties).',
    );
  }
  return initializeApp(options);
}
