interface ImportMetaEnv {
  /** `mock` (default) | `kotlin` — which GistiStore implementation the app boots with. */
  readonly VITE_DATA_SOURCE?: string;
  /** Mock store scenario (see MOCK_SCENARIOS); `?mock=` on the URL wins. */
  readonly VITE_MOCK_SCENARIO?: string;
  /** Artificial latency of mock commands in ms, to see spinners. */
  readonly VITE_MOCK_LATENCY_MS?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
