import path from 'node:path';
import { defineConfig, devices } from '@playwright/test';

const baseURL = process.env['E2E_BASE_URL'] ?? 'http://localhost:4200';
const isCI = !!process.env['CI'];
const gestionnaireState = path.resolve(__dirname, 'e2e/.auth/gestionnaire.json');

export default defineConfig({
  testDir: './e2e/system',
  fullyParallel: false,
  forbidOnly: isCI,
  retries: isCI ? 1 : 0,
  workers: 1,
  reporter: [['html', { open: 'never', outputFolder: 'playwright-report-system' }], ['list']],
  timeout: 120_000,
  globalTimeout: 1_800_000,
  expect: { timeout: 15_000 },
  use: {
    baseURL,
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
    ...devices['Desktop Chrome'],
  },
  projects: [
    {
      name: 'setup-auth',
      testMatch: /fixtures\/auth\.setup\.ts/,
    },
    {
      name: 'layer-0',
      dependencies: ['setup-auth'],
      testMatch: /layer-0-foundation\/.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-1',
      dependencies: ['setup-auth'],
      testMatch: /layer-1-stock\/.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-2-sale',
      dependencies: ['setup-auth'],
      testMatch: /layer-2-operations\/.*sale.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-2-tontine',
      dependencies: ['setup-auth'],
      testMatch: /layer-2-operations\/.*tontine.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-2-finance',
      dependencies: ['setup-auth'],
      testMatch: /layer-2-operations\/.*finance.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-3',
      dependencies: ['setup-auth'],
      testMatch: /layer-3-downstream\/.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'layer-4',
      dependencies: ['setup-auth'],
      testMatch: /layer-4-analytics\/(?!.*golden-chain).*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
    {
      name: 'golden-chain',
      dependencies: ['setup-auth'],
      testMatch: /layer-4-analytics\/.*golden-chain.*\.spec\.ts/,
      use: { storageState: gestionnaireState },
    },
  ],
  webServer: process.env['E2E_SKIP_WEB_SERVER']
    ? undefined
    : {
        command: isCI ? 'npm run serve:e2e:static' : 'npm run start -- --port 4200 --host 127.0.0.1',
        url: baseURL,
        reuseExistingServer: !isCI,
        timeout: 180_000,
      },
});
