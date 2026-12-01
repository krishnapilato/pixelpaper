import { defineConfig, devices } from '@playwright/test';

// On a computer it is the Edge that is already there; on GitHub, Chromium without a graphics card.
const { CI, SITE_BASE = '' } = process.env;
const browser = CI ? { launchOptions: { args: ['--enable-unsafe-swiftshader'] } } : { channel: 'msedge' };

export default defineConfig({
	testDir: 'e2e',
	timeout: 90_000,
	expect: { timeout: 30_000 },
	workers: 1,
	forbidOnly: true,
	reporter: 'list',
	use: { baseURL: `http://localhost:4329${SITE_BASE}/`, trace: 'retain-on-failure' },
	webServer: { command: 'npm run preview -- --port 4329', port: 4329, reuseExistingServer: false },
	projects: [
		{ name: 'desktop', use: { ...devices['Desktop Chrome'], ...browser } },
		{ name: 'phone', use: { ...devices['Pixel 7'], ...browser } }
	]
});
