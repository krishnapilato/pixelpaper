/** Buttons, boxes and sliders. */
import { calm, part, say } from './dom.ts';
import { folio } from './layout.ts';
import { contrast, light } from './panels.ts';
import { choose, goTo, showCamera, showLight, showList, showPage } from './scenes.ts';
import { play, toggleSound } from './sound.ts';
import { nameOf, readyMade, recipe, reorder, stage, state } from './state.ts';

function gather(): void {
	readyMade();
	goTo('gather');
}

function pick(i: number, on: boolean): void {
	choose(i, on);
	say(on ? `${nameOf(i)}, page ${state.chosen.length}.` : `${nameOf(i)} put back.`);
}

function moveLine(event: Event): void {
	const button = event.target instanceof Element ? event.target.closest('button') : null;
	const index = Number(button?.closest('li')?.dataset['sheet']);
	if (!button || Number.isNaN(index)) return;
	const to = state.chosen.indexOf(index) + Number(button.value);
	reorder(index, to);
	showList();
	play('land');
	stage.wake();
	say(`${nameOf(index)} is now page ${to + 1}.`);
	part(`#order [data-sheet='${index}'] button:enabled`).focus();
}

function turnPage(by: number): void {
	const { chosen, focus } = state;
	state.focus = chosen[(chosen.indexOf(focus) + by + chosen.length) % chosen.length] ?? focus;
	showPage();
	play('lift');
	stage.wake();
}

function rotate(): void {
	recipe(state.focus).turns++;
	showPage();
	play('lift');
	stage.wake();
}

function shoot(): void {
	if (!calm.matches) {
		const finder = part('.finder');
		for (const animation of finder.getAnimations()) animation.cancel();
		finder.animate(
			[
				{ backgroundColor: 'transparent' },
				{ backgroundColor: 'rgb(255 255 255 / 12%)', offset: 0.2 },
				{ backgroundColor: 'transparent' }
			],
			{ duration: 220, easing: 'ease-out' }
		);
	}
	play('shutter');
	say(`Folio ${folio(state.shots)} kept.`);
	state.shots++;
	showCamera();
	const shot = state.shots;
	setTimeout(() => {
		if (state.scene !== 'camera' || state.shots !== shot) return;
		play('land', -0.4);
		if (!calm.matches) {
			showCamera(true);
			stage.wake();
			setTimeout(() => {
				if (state.scene !== 'camera' || state.shots !== shot) return;
				showCamera();
				stage.wake();
			}, 140);
		}
	}, 420);
	stage.wake();
}

function adjust(key: 'light' | 'contrast', slider: HTMLInputElement): void {
	slider.addEventListener('input', () => {
		recipe(state.focus)[key] = 1 + Number(slider.value) / 100;
		showLight();
	});
}

function onClick(selector: string, act: () => void): void {
	part(selector).addEventListener('click', act);
}

export function connect(): void {
	onClick('#sound-toggle', () => {
		const enabled = toggleSound();
		part('#sound-toggle').ariaPressed = String(enabled);
		part('#sound-toggle').title = enabled ? 'Mute sound' : 'Enable sound';
	});
	onClick('#reset-edits', () => {
		Object.assign(recipe(state.focus), { turns: 0, light: 1, contrast: 1 });
		showPage();
		stage.wake();
		say('Edits reset. Your original is untouched.');
	});
	onClick('#gather-now', gather);
	onClick('#rotate', rotate);
	onClick('#shutter', shoot);
	onClick('#previous', () => {
		turnPage(-1);
	});
	onClick('#next', () => {
		turnPage(1);
	});
	onClick('#original', () => {
		showPage(part('#original').ariaPressed !== 'true');
		stage.wake();
	});
	part('#order').addEventListener('click', moveLine);
	for (const [i, box] of document.querySelectorAll<HTMLInputElement>('#pick input').entries())
		box.addEventListener('change', () => {
			pick(i, box.checked);
		});
	adjust('light', light);
	adjust('contrast', contrast);
}
