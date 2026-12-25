import type { GistiStore } from './contract';
import {
  MOCK_CHAT_FAILURES,
  MOCK_SIGNIN_FAILURES,
  MockGistiStore,
  isMockScenario,
  type MockScenario,
} from './mock/MockGistiStore';
import { MOCK_CHAT_STATES } from './mock/chatSeeds';

export type DataSource = 'mock' | 'kotlin';

/**
 * `VITE_DATA_SOURCE`: `kotlin` (default — the shared Kotlin/JS library over Firebase) or `mock`
 * (Playwright, unit tests). In a dev build `?mock=<scenario>` on the URL also selects the mock, for
 * screenshots and manual checks; a production build ignores it.
 */
export function resolveDataSource(raw: string | undefined, search = '', dev = false): DataSource {
  if (dev && new URLSearchParams(search).has('mock')) return 'mock';
  if (raw === undefined || raw === '' || raw === 'kotlin') return 'kotlin';
  if (raw === 'mock') return 'mock';
  throw new Error(`Unknown VITE_DATA_SOURCE "${raw}" — expected "kotlin" or "mock"`);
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

export async function createStore(): Promise<GistiStore> {
  const source = resolveDataSource(import.meta.env.VITE_DATA_SOURCE, location.search, import.meta.env.DEV);
  if (source === 'kotlin') {
    // A separate chunk: the mock build never loads Firebase or the Kotlin library.
    const { KotlinGistiStore } = await import('./kotlin/KotlinGistiStore');
    const store = new KotlinGistiStore();
    // Dev builds only: live checks drive the real store from the console / Playwright.
    if (import.meta.env.DEV) (window as unknown as { __gistiStore?: GistiStore }).__gistiStore = store;
    return store;
  }
  const params = new URLSearchParams(location.search);
  const store = new MockGistiStore({
    // The UI computes sections and due labels against the browser clock, so the mock seeds its
    // dates from the same clock. Screenshots pin it with Playwright's `page.clock`.
    now: () => Date.now(),
    scenario: resolveMockScenario(location.search, import.meta.env.VITE_MOCK_SCENARIO),
    // `?mock_latency=<ms>` lets a screenshot catch an in-flight state (Create with AI progress).
    latencyMs: Number(params.get('mock_latency') ?? import.meta.env.VITE_MOCK_LATENCY_MS ?? 0) || 0,
    // `?mock_signin=<reason>` / `?mock_chat=<reason>`: failure states for screenshots and e2e.
    signInFailure: pickOne(MOCK_SIGNIN_FAILURES, params.get('mock_signin')),
    // `?mock_redirect=<reason|ok>`: what a redirect sign-in returned with (`takeRedirectSignInResult`).
    redirectSignIn: pickOne([...MOCK_SIGNIN_FAILURES, 'ok'] as const, params.get('mock_redirect')),
    chatFailure: pickOne(MOCK_CHAT_FAILURES, params.get('mock_chat')),
    // `?mock_chat_state=<state>`: a chat session state (batch plan, which-list, edit, executing).
    chatState: pickOne(MOCK_CHAT_STATES, params.get('mock_chat_state')),
  });
  // e2e drives server-side changes (a payment landing) through the mock: `window.__gistiMock`.
  (window as unknown as { __gistiMock?: MockGistiStore }).__gistiMock = store;
  return store;
}

function pickOne<const T extends string>(allowed: readonly T[], value: string | null): T | undefined {
  return value !== null && (allowed as readonly string[]).includes(value) ? (value as T) : undefined;
}
