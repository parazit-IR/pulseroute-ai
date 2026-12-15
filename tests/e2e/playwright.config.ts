import { defineConfig } from '@playwright/test';
import fs from 'node:fs';

const chromeCandidates = [
  process.env.CHROME_EXECUTABLE_PATH,
  '/usr/bin/google-chrome',
  '/opt/google/chrome/google-chrome',
  '/usr/bin/google-chrome-stable',
  '/usr/bin/chromium',
  '/usr/bin/chromium-browser',
].filter((p): p is string => Boolean(p) && fs.existsSync(p!));

export default defineConfig({
  testDir: './specs',
  timeout: 60_000,
  expect: {
    timeout: 15_000,
  },
  fullyParallel: false,
  retries: 0,
  reporter: [['list'], ['json', { outputFile: '../../reports/playwright_e2e_report.json' }]],
  use: {
    baseURL: process.env.E2E_BASE_URL || 'http://127.0.0.1:3000',
    headless: true,
    viewport: { width: 1440, height: 900 },
    trace: 'retain-on-failure',
    launchOptions: {
      executablePath: chromeCandidates[0],
      args: [
        '--no-sandbox',
        '--disable-setuid-sandbox',
        '--disable-dev-shm-usage',
        '--no-proxy-server',
      ],
    },
  },
});
