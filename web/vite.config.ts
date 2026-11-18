import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';
import { fileURLToPath } from 'node:url';

// The Kotlin/JS library is consumed straight from the Gradle output
// (`./gradlew :shared:jsBrowserProductionLibraryDistribution`), not installed into node_modules:
// as plain source Vite neither pre-bundles nor caches it, so a library rebuild needs no `--force`.
// The app does not import it yet (src/data/kotlin/ is wired in step 3.3-K).
const sharedLibrary = fileURLToPath(
  new URL('../shared/build/dist/js/productionLibrary/gisti-shared.mjs', import.meta.url),
);
const repoRoot = fileURLToPath(new URL('..', import.meta.url));

// The SQLite worker is the wasm app's own `sqlite-wasm-worker/worker.js` (same protocol, same
// opfs-sahpool VFS), served from outside `web/`; its bare `@sqlite.org/sqlite-wasm` import is
// resolved from `web/node_modules` through `dedupe`.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { 'gisti-shared': sharedLibrary },
    dedupe: ['@sqlite.org/sqlite-wasm'],
  },
  optimizeDeps: {
    exclude: ['@sqlite.org/sqlite-wasm'],
  },
  worker: {
    format: 'es',
  },
  // OPFS is origin-scoped: only the wasm dev server's origin (localhost:9090, the sole localhost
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
