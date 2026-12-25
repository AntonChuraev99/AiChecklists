import { existsSync } from 'node:fs';
import { defineConfig, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';
import { fileURLToPath } from 'node:url';

// The Kotlin/JS library is consumed straight from the Gradle output
// (`./gradlew :shared:jsBrowserProductionLibraryDistribution`), not installed into node_modules:
// as plain source Vite neither pre-bundles nor caches it, so a library rebuild needs no `--force`.
// The app loads it through src/data/kotlin/KotlinGistiStore.ts (the default data source).
const sharedLibrary = fileURLToPath(
  new URL('../shared/build/dist/js/productionLibrary/gisti-shared.mjs', import.meta.url),
);
const repoRoot = fileURLToPath(new URL('..', import.meta.url));
const wsStub = fileURLToPath(new URL('./src/data/kotlin/wsStub.ts', import.meta.url));

const LIBRARY_HINT =
  'gisti-shared is not built: run `./gradlew :shared:jsBrowserProductionLibraryDistribution` ' +
  `from the repo root (expected ${sharedLibrary}).`;

/** A production build without the Kotlin library fails up front with the command that fixes it. */
function requireSharedLibrary(): Plugin {
  return {
    name: 'gisti-require-shared-library',
    configResolved(config) {
      if (existsSync(sharedLibrary)) return;
      if (config.command === 'build') throw new Error(LIBRARY_HINT);
      // Dev: mock-only work does not need it; the Kotlin chunk fails to load with this hint logged.
      config.logger.warn(`[gisti] ${LIBRARY_HINT}`);
    },
  };
}

// The SQLite worker is `sqlite-wasm-worker/worker.js` at the repo root (inherited from the former
// Compose/wasm web app: same protocol, same opfs-sahpool VFS), served from outside `web/`; its bare `@sqlite.org/sqlite-wasm` import is
// resolved from `web/node_modules` through `dedupe`.
export default defineConfig({
  plugins: [requireSharedLibrary(), react(), tailwindcss()],
  resolve: {
    // `ws`: Ktor's Node-only branch (`import('ws')`), never taken in a browser.
    alias: { 'gisti-shared': sharedLibrary, ws: wsStub },
    // Bare imports of files outside web/ (the worker, the Kotlin library's `@js-joda/core`) resolve
    // from web/node_modules.
    dedupe: ['@sqlite.org/sqlite-wasm', '@js-joda/core'],
  },
  optimizeDeps: {
    exclude: ['@sqlite.org/sqlite-wasm'],
  },
  worker: {
    format: 'es',
  },
  // OPFS is origin-scoped: only the dev origin localhost:9090 (kept from the former Compose/wasm
  // dev server; the sole localhost
  // origin in firebase-functions/cors.py) sees the same database; any other port opens an empty one.
  // Mock-only work may run elsewhere: `npm run dev -- --port 5181`.
  server: {
    port: 9090,
    strictPort: true,
    fs: { allow: [repoRoot] },
  },
  preview: {
    port: 9090,
    strictPort: true,
  },
  build: {
    target: 'es2022',
  },
});
