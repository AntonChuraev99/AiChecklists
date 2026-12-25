interface ImportMetaEnv {
  /** `kotlin` (default) | `mock` — which GistiStore implementation the app boots with. */
  readonly VITE_DATA_SOURCE?: string;
  /** Mock store scenario (see MOCK_SCENARIOS); `?mock=` on the URL wins. */
  readonly VITE_MOCK_SCENARIO?: string;
  /** Artificial latency of mock commands in ms, to see spinners. */
  readonly VITE_MOCK_LATENCY_MS?: string;
  // Firebase web app config + Amplitude ingestion key. Never in a tracked file: locally
  // `npm run env:local` writes web/.env.local (gitignored) from local.properties; CI passes env.
  readonly VITE_FIREBASE_API_KEY?: string;
  readonly VITE_FIREBASE_APP_ID?: string;
  readonly VITE_FIREBASE_MEASUREMENT_ID?: string;
  /** Overrides the per-hostname auth domain (firebaseApp.ts resolveAuthDomain). */
  readonly VITE_FIREBASE_AUTH_DOMAIN?: string;
  readonly VITE_AMPLITUDE_KEY?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
