import AxeBuilder from '@axe-core/playwright';
import { expect, test as base, type Page } from '@playwright/test';

/** Anything the browser complains about fails the test, and so does any request that leaves the site. */
const test = base.extend<{ quiet: string[] }>({
	quiet: [
		async ({ page, baseURL }, use): Promise<void> => {
			const complaints: string[] = [];
			const complain = (text: string): void => {
				complaints.push(text);
			};
			page.on('console', (message) => {
				complain(`${message.type()}: ${message.text()}`);
			});
			page.on('pageerror', ({ message }) => {
				complain(message);
			});
			page.on('requestfailed', (request) => {
				if (!request.url().startsWith('blob:')) complain(`failed: ${request.url()}`);
			});
			page.on('request', (request) => {
				const url = request.url();
				if (!url.startsWith(new URL(baseURL ?? '').origin) && !url.startsWith('blob:')) complain(`outside: ${url}`);
			});
			await use(complaints);
			// Without a graphics card the driver reports its own slowness: the page cannot help it.
			expect(complaints.filter((text) => !/GL Driver Message|software WebGL/.test(text))).toEqual([]);
		},
		{ auto: true }
	]
});

async function sit(page: Page): Promise<void> {
	await page.goto('./');
	await expect(page.locator('html')).toHaveClass(/ready/);
}

async function go(page: Page, id: string): Promise<void> {
	await page.evaluate((name) => {
		document.getElementById(name)?.scrollIntoView({ behavior: 'instant' });
	}, id);
	await expect(page.locator('html')).toHaveAttribute('data-scene', id);
}

test('the whole visit', async ({ page }) => {
	await sit(page);
	await page.locator('#gather-now').click();
	await expect(page.locator('html')).toHaveAttribute('data-scene', 'gather');
	await expect(page.locator('#live')).toHaveText('5 sheets gathered.');
	for (const id of ['list', 'page', 'camera', 'open', 'deliver']) await go(page, id);
	await page.locator('#write').click();
	await expect(page.locator('#result')).toContainText('5 photographs are in it byte for byte.');
	for (const [button, name] of [
		['#save-pdf', 'ms12.pdf'],
		['#save-zip', 'ms12.zip']
	] as const) {
		const download = page.waitForEvent('download');
		await page.locator(button).click();
		expect((await download).suggestedFilename()).toBe(name);
	}
});

test('order, recipe and shots', async ({ page }) => {
	await sit(page);
	await go(page, 'list');
	await page.getByRole('button', { name: 'Move Opening of the deed later' }).click();
	await expect(page.locator('#order li').first()).toContainText('Deed, verso');
	await go(page, 'page');
	await page.locator('#rotate').click();
	await expect(page.locator('#recipe')).toHaveText('Recipe: rotate 90°. No new JPEG is needed.');
	await page.locator('#light').fill('20');
	await expect(page.locator('#recipe')).toContainText('One new JPEG');
	await page.locator('#original').click();
	await expect(page.locator('#original')).toHaveAttribute('aria-pressed', 'true');
	await go(page, 'camera');
	await page.locator('#shutter').click();
	await expect(page.locator('#folio')).toHaveText('Ms. 12, c. 4v');
});

test('dragging reorders only inside the invisible boundary', async ({ page }) => {
	await page.emulateMedia({ reducedMotion: 'reduce' });
	await sit(page);
	await go(page, 'list');
	const boundary = page.locator('.free');
	await expect(boundary).toBeHidden();
	const firstBadge = page.locator('.badges span.on').first();
	await expect(firstBadge).toBeVisible();
	const first = await firstBadge.boundingBox();
	const area = await boundary.boundingBox();
	if (!first || !area) throw new Error('Missing drag area or page');
	const order = await page.locator('#order li').allTextContents();
	await page.mouse.move(first.x, first.y + first.height);
	await page.mouse.down();
	await page.mouse.move(area.x + area.width + 10, area.y + area.height / 2);
	expect(await page.locator('#order li').allTextContents()).toEqual(order);
	const last = await page.locator('.badges span.on').last().boundingBox();
	if (!last) throw new Error('Missing destination page');
	await page.mouse.move(last.x, last.y + last.height);
	await page.mouse.up();
	await expect(page.locator('#order li').last()).toContainText('Opening of the deed');
	await go(page, 'page');
	await expect(boundary).toBeHidden();
});

test('resetting edits', async ({ page }) => {
	await page.emulateMedia({ reducedMotion: 'reduce' });
	await sit(page);
	await go(page, 'page');
	await expect(page.locator('html')).toHaveAttribute('data-scene', 'page');
	await page.locator('#light').fill('20');
	await page.locator('#rotate').click();
	await page.locator('#reset-edits').click();
	await expect(page.locator('#light')).toHaveValue('0');
	await expect(page.locator('#reset-edits')).toBeDisabled();
	await expect(page.locator('#recipe')).toContainText('Recipe: nothing.');
});

test('the banner steps aside while reading on and comes back', async ({ page }) => {
	await sit(page);
	const bar = page.locator('.banner');
	// No address in the page for bots to find; a person reaching the link gets one.
	expect(await page.content()).not.toMatch(/[\w.]+@[\w.]+\.[a-z]{2,}/i);
	const scroll = (by: number): Promise<void> =>
		page.evaluate((y) => {
			scrollBy({ top: y, behavior: 'instant' });
		}, by);
	await expect(bar).not.toHaveClass(/away/);
	await scroll(900);
	await expect(bar).toHaveClass(/away/);
	await scroll(-200);
	await expect(bar).not.toHaveClass(/away/);
	await scroll(600);
	await expect(bar).toHaveClass(/away/);
	await page.evaluate(() => {
		scrollTo({ top: document.documentElement.scrollHeight, behavior: 'instant' });
	});
	await expect(bar).not.toHaveClass(/away/);
	const mail = bar.getByRole('link', { name: 'Write to me' });
	await mail.focus();
	await expect(mail).toHaveAttribute('href', /^mailto:\S+@\S+\.\S+$/);
});

for (const path of ['./', './privacy/'])
	test(`${path} is accessible, fits the window and refuses what is foreign`, async ({ page }) => {
		await page.emulateMedia({ reducedMotion: 'reduce' });
		await page.goto(path);
		const policy = await page.locator('meta[http-equiv=Content-Security-Policy]').getAttribute('content');
		expect(policy).toContain("default-src 'none'");
		expect(policy).not.toMatch(/unsafe|https?:|\*|data:|blob:/);
		expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
		const { violations } = await new AxeBuilder({ page }).analyze();
		expect(violations.map(({ id, nodes }) => [id, nodes.map(({ html }) => html)])).toEqual([]);
	});
