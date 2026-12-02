/** The page around the table. */

export function find<T extends HTMLElement>(selector: string, kind: new () => T): T {
	const element = document.querySelector(selector);
	if (!(element instanceof kind)) throw new Error(`Missing ${selector}`);
	return element;
}

export const part = (selector: string): HTMLElement => find(selector, HTMLElement);

export const calm = matchMedia('(prefers-reduced-motion: reduce)');

export const wait = (ms: number): Promise<void> => new Promise((done) => setTimeout(done, ms));

/** Where something sounds, from -1 (left) to 1. */
export const pan = (x: number): number => (x / innerWidth) * 2 - 1;

/** For those who listen to the page: screen readers say it, nobody sees it. */
export function say(text: string): void {
	part('#live').textContent = text;
}

export function list(selector: string): string[] {
	return JSON.parse(part(selector).textContent) as string[];
}
