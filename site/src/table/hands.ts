/** Fingers and mouse on the sheets. */
import { pan, part, say } from './dom.ts';
import { RATIO, slots } from './layout.ts';
import { choose, goTo, showList } from './scenes.ts';
import { QUICK, type Sheet } from './sheet.ts';
import { play } from './sound.ts';
import { nameOf, reorder, stage, state } from './state.ts';

interface Hold {
	sheet: Sheet;
	x: number;
	y: number;
	/** Adding or removing, once the finger has begun to sweep. */
	sweep: boolean | null;
	moved: boolean;
}
let hold: Hold | null = null;

const reorders = (sheet: Sheet): boolean => state.scene === 'list' && state.chosen.includes(sheet.index);

function down(event: PointerEvent): void {
	const sheet = event.button === 0 ? stage.pick(event.clientX, event.clientY) : null;
	if (!sheet) return;
	hold = { sheet, x: event.clientX, y: event.clientY, sweep: null, moved: false };
	if (!reorders(sheet)) return;
	stage.canvas.setPointerCapture(event.pointerId);
	play('lift', pan(event.clientX));
}

function hover(event: PointerEvent): void {
	if (event.pointerType !== 'mouse') return;
	const sheet = stage.pick(event.clientX, event.clientY);
	stage.canvas.style.cursor = sheet && (state.scene === 'table' || reorders(sheet)) ? 'grab' : '';
}

function sweep(held: Hold, event: PointerEvent): void {
	stage.canvas.setPointerCapture(event.pointerId);
	held.sweep ??= !state.chosen.includes(held.sheet.index);
	choose(held.sheet.index, held.sweep);
	const over = stage.pick(event.clientX, event.clientY);
	if (over) choose(over.index, held.sweep);
}

function carry(sheet: Sheet, event: PointerEvent): void {
	const at = stage.toWorld(event.clientX, event.clientY);
	const area = stage.area;
	const inside = Math.abs(at.x - area.x) <= area.w / 2 && Math.abs(at.y - area.y) <= area.h / 2;
	const places = slots(area, state.chosen.length);
	const size = (places[0]?.size ?? 1) * 1.04;
	// Keep the carried page inside the table area, including its rotated edges.
	const turn = sheet.mesh.rotation.z;
	const halfWidth = Math.min(area.w / 2, size * (Math.abs(Math.cos(turn)) * RATIO + Math.abs(Math.sin(turn))) * 0.55);
	const halfHeight = Math.min(area.h / 2, size * (Math.abs(Math.sin(turn)) * RATIO + Math.abs(Math.cos(turn))) * 0.55);
	at.x = Math.max(area.x - area.w / 2 + halfWidth, Math.min(area.x + area.w / 2 - halfWidth, at.x));
	at.y = Math.max(area.y - area.h / 2 + halfHeight, Math.min(area.y + area.h / 2 - halfHeight, at.y));
	const far = places.map((place) => Math.hypot(place.x - at.x, place.y - at.y));
	const nearest = far.indexOf(Math.min(...far));
	if (inside && state.chosen.indexOf(sheet.index) !== nearest) {
		reorder(sheet.index, nearest);
		play('land', pan(event.clientX));
	}
	showList(sheet.index);
	part(`#order [data-sheet='${sheet.index}']`).classList.add('carrying');
	stage.canvas.style.cursor = 'grabbing';
	sheet.go({ ...at, z: 0.7, size, bow: 0.06, curl: 0.16 }, QUICK);
	stage.wake();
}

function move(event: PointerEvent): void {
	if (!hold) {
		hover(event);
		return;
	}
	hold.moved ||= Math.hypot(event.clientX - hold.x, event.clientY - hold.y) > 8;
	if (!hold.moved) return;
	if (state.scene === 'table') sweep(hold, event);
	else if (reorders(hold.sheet)) carry(hold.sheet, event);
}

function tap(index: number): void {
	if (state.scene === 'table') choose(index, !state.chosen.includes(index));
	else if (state.scene === 'gather') goTo('list');
	else if (state.scene === 'list' && state.chosen.includes(index)) {
		state.focus = index;
		goTo('page');
	}
}

function up(event: PointerEvent): void {
	const held = hold;
	hold = null;
	stage.canvas.style.cursor = '';
	if (!held) return;
	const { index } = held.sheet;
	if (event.type === 'pointerup' && !held.moved) tap(index);
	else if (reorders(held.sheet)) {
		showList();
		play('land', pan(event.clientX));
		say(`${nameOf(index)} is now page ${state.chosen.indexOf(index) + 1}.`);
	}
	stage.wake();
}

export function listen(canvas: HTMLCanvasElement): void {
	canvas.addEventListener('pointerdown', down);
	canvas.addEventListener('pointermove', move);
	canvas.addEventListener('pointerup', up);
	canvas.addEventListener('pointercancel', up);
	canvas.addEventListener('lostpointercapture', up);
}
