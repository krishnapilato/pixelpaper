/** What is written beside the table. */
import { find, part } from './dom.ts';
import { nameOf, names, plain, readyMade, recipe, state, toned, type Recipe } from './state.ts';

/**
 * Before anything is chosen, the list and the page show what the button would gather. Otherwise they would fill in
 * while the visitor scrolls, and the page would grow under the finger.
 */
export function drawAhead(): void {
	const { chosen } = state;
	readyMade();
	drawOrder();
	drawPage();
	state.chosen = chosen;
}

export const light = find('#light', HTMLInputElement);
export const contrast = find('#contrast', HTMLInputElement);

export function drawChosen(): void {
	const { chosen } = state;
	const count = chosen.length;
	part('#gather-now').textContent =
		count === 0 ? 'Gather five for me' : `Gather ${count} ${count === 1 ? 'sheet' : 'sheets'}`;
	for (const [i, box] of document.querySelectorAll<HTMLInputElement>('#pick input').entries())
		box.checked = chosen.includes(i);
}

function line(index: number, at: number): HTMLElement {
	const copy = document.importNode(find('#order-line', HTMLTemplateElement).content, true);
	const item = copy.querySelector('li');
	if (!item) throw new Error('Missing a line');
	item.dataset['sheet'] = String(index);
	item.querySelector('span')?.append(nameOf(index));
	for (const button of item.querySelectorAll('button')) {
		const to = at + Number(button.value);
		button.disabled = to < 0 || to >= state.chosen.length;
		button.ariaLabel = `Move ${nameOf(index)} ${button.value === '1' ? 'later' : 'earlier'}`;
	}
	return item;
}

export function drawOrder(): void {
	part('#order').replaceChildren(...state.chosen.map(line));
}

function words(made: Recipe): string {
	if (plain(made)) return 'Recipe: nothing. The photograph goes into the PDF as it was shot.';
	const steps = [
		made.turns % 4 === 0 ? '' : `rotate ${(made.turns % 4) * 90}°`,
		made.light === 1 ? '' : `light ${light.value}`,
		made.contrast === 1 ? '' : `contrast ${contrast.value}`
	].filter((step) => step !== '');
	const cost = toned(made) ? 'One new JPEG will be made, from the original.' : 'No new JPEG is needed.';
	return `Recipe: ${steps.join(', ')}. ${cost}`;
}

function paintSlider(slider: HTMLInputElement): void {
	const [min, max] = [Number(slider.min), Number(slider.max)];
	slider.style.setProperty('--at', String((Number(slider.value) - min) / (max - min)));
	part(`#${slider.id}-value`).textContent = Number(slider.value) > 0 ? `+${slider.value}` : slider.value;
}

export function drawPage(): void {
	const { focus, chosen } = state;
	const made = recipe(focus);
	find('#reset-edits', HTMLButtonElement).disabled = plain(made);
	light.value = String(Math.round((made.light - 1) * 100));
	contrast.value = String(Math.round((made.contrast - 1) * 100));
	for (const slider of [light, contrast]) paintSlider(slider);
	part('#page-name').textContent = `${nameOf(focus)}, page ${chosen.indexOf(focus) + 1} of ${chosen.length}`;
	part('#recipe').textContent = words(made);
}

/** Numbers on the sheets. */
export function drawBadges(place: (index: number) => { x: number; y: number }): void {
	const badges = part('.badges');
	const numbered = state.scene === 'table' || state.scene === 'list';
	while (badges.childElementCount < names.length) badges.append(document.createElement('span'));
	for (const [i, badge] of [...badges.children].entries()) {
		const at = state.chosen.indexOf(i);
		badge.classList.toggle('on', numbered && at >= 0);
		if (at < 0 || !(badge instanceof HTMLElement)) continue;
		const { x, y } = place(i);
		badge.textContent = String(at + 1);
		badge.style.translate = `${x}px ${y}px`;
	}
}
