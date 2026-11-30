import { defineConfig, devices } from '@playwright/test'

const PORT = 5199

/**
 * Mobile e2e on real engines: Chromium (Android, Pixel 7) and WebKit (iOS Safari, iPhone 14).
 * The API is mocked per test with page.route, so no backend or database is needed.
 */
export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://localhost:${PORT}`,
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'android-pixel7', use: { ...devices['Pixel 7'] } },
    { name: 'ios-iphone14', use: { ...devices['iPhone 14'] } },
  ],
  webServer: {
    // Tests the production build (same bundle users get). Set E2E_SKIP_BUILD=1 when dist/ is fresh.
    command: `${process.env.E2E_SKIP_BUILD ? '' : 'npm run build && '}npx vite preview --port ${PORT} --strictPort`,
    url: `http://localhost:${PORT}`,
    reuseExistingServer: !process.env.CI,
    timeout: 60_000,
  },
})
