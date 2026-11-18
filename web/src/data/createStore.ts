import type { GistiStore } from './contract';
import { MockGistiStore, isMockScenario, type MockScenario } from './mock/MockGistiStore';

export type DataSource = 'mock' | 'kotlin';

/** `VITE_DATA_SOURCE`: `mock` (default until 3.3-K) or `kotlin` (the shared Kotlin/JS library). */
export function resolveDataSource(raw: string | undefined): DataSource {
  if (raw === undefined || raw === '' || raw === 'mock') return 'mock';
  if (raw === 'kotlin') return 'kotlin';
  throw new Error(`Unknown VITE_DATA_SOURCE "${raw}" — expected "mock" or "kotlin"`);
}

/**
 * Mock scenario for screenshots and manual checks: `?mock=<scenario>` on first load, else
 * `VITE_MOCK_SCENARIO`, else `default`. Read once at boot, before the router owns the URL.
 */
export function resolveMockScenario(search: string, envValue: string | undefined): MockScenario {
  const fromUrl = new URLSearchParams(search).get('mock');
  if (isMockScenario(fromUrl)) return fromUrl;
  if (isMockScenario(envValue)) return envValue;
  return 'default';
}

export function createStore(): GistiStore {
  const source = resolveDataSource(import.meta.env.VITE_DATA_SOURCE);
  if (source === 'kotlin') {
    // Pending 3.3-K: the Kotlin adapter (src/data/kotlin/) over the shared library + TS ports.
    throw new Error('VITE_DATA_SOURCE=kotlin is not wired yet (step 3.3-K)');
  }
  return new MockGistiStore({
    scenario: resolveMockScenario(location.search, import.meta.env.VITE_MOCK_SCENARIO),
    latencyMs: Number(import.meta.env.VITE_MOCK_LATENCY_MS ?? 0) || 0,
  });
}
