import { defineConfig } from '@playwright/test';

/** E2E-тесты интерфейса. Требуют запущенного стенда (docker compose up): BASE_URL по умолчанию http://localhost. */
export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  retries: 1,
  use: {
    baseURL: process.env['BASE_URL'] ?? 'http://localhost',
    locale: 'ru-RU',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure'
  },
  reporter: [['list'], ['html', { open: 'never' }]]
});
