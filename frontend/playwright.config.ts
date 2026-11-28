import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './tests', testMatch: '**/*.spec.ts', timeout: 40_000,
  expect: { timeout: 10000 }, retries: 0, workers: 2,
  reporter: 'list',
  use: {
    ...devices['Desktop Chrome'], baseURL: process.env.KADAI_E2E_URL || 'http://localhost:3000',
    trace: 'retain-on-failure',
    launchOptions: process.env.KADAI_BROWSER ? { executablePath: process.env.KADAI_BROWSER } : {},
  },
});
