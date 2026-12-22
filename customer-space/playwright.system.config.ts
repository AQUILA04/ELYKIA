import { defineConfig, devices } from '@playwright/test';

const isCI = !!process.env['CI'];

export default defineConfig({
  testDir: './e2e/system',
  fullyParallel: false,
  forbidOnly: isCI,
  retries: isCI ? 1 : 0,
  workers: 1,
  reporter: [['html', { open: 'never', outputFolder: 'playwright-report-system' }], ['list']],
  timeout: 120_000,
  use: {
    baseURL: process.env['E2E_CUSTOMER_BASE_URL'] ?? 'http://localhost:8100',
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
    video: isCI ? 'retain-on-failure' : 'off',
    launchOptions: process.env['PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH']
      ? { executablePath: process.env['PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH'] }
      : undefined,
  },
  projects: [
    {
      name: 'customer-mobile-system',
      testIgnore: /desktop\//,
      use: { ...devices['Pixel 5'] },
    },
    {
      name: 'customer-desktop-system',
      testMatch: /desktop\/.*\.spec\.ts/,
      use: {
        ...devices['Desktop Chrome'],
        viewport: { width: 1440, height: 900 },
      },
    },
  ],
  webServer: process.env['E2E_SKIP_WEB_SERVER']
    ? undefined
    : {
        command: isCI ? 'npm run serve:e2e:static' : 'npm run start:e2e',
        url: 'http://localhost:8100',
        reuseExistingServer: !isCI,
        timeout: isCI ? 300_000 : 180_000,
      },
});
