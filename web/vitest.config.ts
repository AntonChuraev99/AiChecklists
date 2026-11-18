import { defineConfig } from 'vitest/config';

// Unit tests are pure logic (generators, mock store, routing helpers, useFlow's source) — no DOM.
export default defineConfig({
  test: {
    environment: 'node',
    include: ['src/**/*.test.ts', 'scripts/**/*.test.ts'],
  },
});
