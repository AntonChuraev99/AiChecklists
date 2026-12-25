import { defineConfig, type Project } from '@playwright/test';

// DESIGN_SPEC §12 screenshot matrix: widths 360 · 390 · 768 · 1024 · 1280 · 1440 · 1920, light and
// dark, plus browser zoom 200% and lang=hi. Baselines are platform-suffixed by Playwright
// (`…-win32.png`); only Windows baselines exist so far — Linux/CI baselines come with CI.
//
// The dev server runs on its own port with the mock store, so it never touches the 9090 origin
// (OPFS data) or another worktree's server.
const PORT = Number(process.env.PW_PORT ?? 5185);

const WIDTHS: { width: number; height: number }[] = [
  { width: 360, height: 780 },
  { width: 390, height: 844 },
  { width: 768, height: 1024 },
  { width: 1024, height: 768 },
  { width: 1280, height: 800 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
];

const matrix: Project[] = WIDTHS.flatMap(({ width, height }) =>
  (['light', 'dark'] as const).map((scheme) => ({
    name: `${width}-${scheme}`,
    use: { viewport: { width, height }, colorScheme: scheme },
  })),
);

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  retries: 0,
  reporter: [['list']],
  expect: {
    toHaveScreenshot: { maxDiffPixelRatio: 0.002, animations: 'disabled', caret: 'hide' },
  },
  use: {
    baseURL: `http://localhost:${PORT}`,
    locale: 'en-US',
    timezoneId: 'UTC',
    browserName: 'chromium',
  },
  projects: [
    ...matrix,
    // Browser zoom 200% at 1280: the layout sees 640 CSS px rendered at 2× (WCAG 1.4.4 / 1.4.10).
    { name: 'zoom200-1280-light', use: { viewport: { width: 640, height: 400 }, deviceScaleFactor: 2, colorScheme: 'light' } },
    // Hindi UI through the browser language (the app's default language preference is "system").
    { name: 'hi-1440-light', use: { viewport: { width: 1440, height: 900 }, locale: 'hi-IN', colorScheme: 'light' } },
    { name: 'hi-390-dark', use: { viewport: { width: 390, height: 844 }, locale: 'hi-IN', colorScheme: 'dark' } },
  ],
  webServer: {
    command: `npm run gen && npx vite --port ${PORT} --strictPort`,
    url: `http://localhost:${PORT}/`,
    reuseExistingServer: false,
    timeout: 120_000,
    env: { VITE_DATA_SOURCE: 'mock' },
  },
});
