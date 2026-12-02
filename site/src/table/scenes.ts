/** Where the sheets go when the visitor scrolls. */
import { calm, pan, part, say, wait } from './dom.ts';
import { aside, fits, folio, pile, slots, table, type Area, type Pose, type Scene } from './layout.ts';
import { drawChosen, drawOrder, drawPage } from './panels.ts';
import { CALM, QUICK, type Sheet } from './sheet.ts';
import { play } from './sound.ts';
import { readyMade, recipe, stage, state } from './state.ts';

const AS_SHOT = { light: 1, contrast: 1 };
const BRIGHT = { ...AS_SHOT, dim: 1 };
let gathering = 0;

const sheetOf = (index: number): Sheet | undefined => stage.sheets[index];

function look(index: number): typeof BRIGHT {
	const { light, contrast } = recipe(index);
	return { light, contrast, dim: 1 };
}

/** Open, a gathering shows each sheet turned as it will be read. Closed, its edges are even. */
const turned = (index: number): number => (-recipe(index).turns * Math.PI) / 2;

const loose = (area: Area): Pose[] => table(area, stage.sheets.length);

/** Every sheet that is not in the gathering, with its place on the table. */
function others(area: Area): { sheet: Sheet; pose: Pose }[] {
	return loose(area).flatMap((pose, i) => {
		const sheet = sheetOf(i);
		return sheet && !state.chosen.includes(i) ? [{ sheet, pose }] : [];
	});
}

function putAside(area: Area): void {
	for (const { sheet, pose } of others(area)) sheet.go({ ...aside(pose, stage.view, sheet.index), ...BRIGHT });
}

/** The photographs left on the table, out of the light. */
function leave(area: Area): void {
	for (const { sheet, pose } of others(area))
		sheet.go({ ...pose, bow: 0.02, curl: 0.02, ...AS_SHOT, dim: 0.34 }, CALM, calm.matches ? 0 : sheet.index * 0.015);
}

/** They are put down one after the other. */
export function layDown(): void {
	const { area, view } = stage;
	stage.light(area, true);
	for (const [i, pose] of loose(area).entries()) {
		const sheet = sheetOf(i);
		sheet?.go({ ...aside(pose, view, i), z: 0.6 });
		sheet?.jump();
		sheet?.go({ ...pose, dim: 1 }, CALM, 0.1 + i * 0.07);
	}
}

function showTable(): void {
	stage.bind(false);
	for (const [i, pose] of loose(stage.area).entries()) {
		const up = state.chosen.includes(i) ? 1 : 0;
		sheetOf(i)?.go(
			{ ...pose, z: pose.z + up * 0.34, curl: pose.curl + up * 0.16, ...BRIGHT },
			CALM,
			calm.matches ? 0 : i * 0.02
		);
	}
}

const pileSize = (area: Area): number => fits(area, 0.74);

interface Settling {
	feel?: typeof CALM;
	stagger?: number;
	landed?: () => void;
}

function settle(area: Area, square: number, { feel = CALM, stagger = 0, landed }: Settling = {}): void {
	const count = state.chosen.length;
	const poses = pile(area, count, pileSize(area), square);
	for (const [order, index] of state.chosen.entries()) {
		const [pose, sheet] = [poses[order], sheetOf(index)];
		if (!pose || !sheet) continue;
		// The last page goes down first: the first one ends on top, and flies over the others.
		sheet.over = count - 1 - order;
		sheet.go({ ...pose, ...look(index) }, feel, sheet.over * stagger, landed);
	}
}

function bindPile(area: Area): void {
	stage.bind(true, { x: area.x, y: area.y, size: pileSize(area), z: state.chosen.length * 0.036 + 0.18 });
}

/** They come together, square their edges with two taps, and the band closes them. */
async function showGather(area: Area, from: Scene): Promise<void> {
	const run = ++gathering;
	const over = (): boolean => run !== gathering || state.scene !== 'gather';
	leave(area);
	if (from !== 'table' || calm.matches) {
		settle(area, 1);
		await wait(calm.matches ? 0 : 520);
		if (!over()) bindPile(area);
		return;
	}
	stage.bind(false);
	const landed = (): void => {
		play('land');
	};
	settle(area, 0, { stagger: 0.12, landed });
	play('lift');
	await wait(900 + state.chosen.length * 120);
	for (const square of [0.6, 1]) {
		if (over()) return;
		settle(area, square, { feel: QUICK });
		play('tap');
		await wait(square === 1 ? 380 : 260);
	}
	if (over()) return;
	bindPile(area);
	play('band');
	say(`${state.chosen.length} sheets gathered.`);
}

export function showList(held: number | null = null): void {
	const { area } = stage;
	const first = held === null;
	stage.bind(false);
	putAside(area);
	for (const [order, slot] of slots(area, state.chosen.length).entries()) {
		const index = state.chosen[order];
		if (index === undefined || index === held) continue;
		sheetOf(index)?.go(
			{ ...slot, z: 0.02, turn: turned(index) + Math.sin(index * 7) * 0.008, bow: 0.035, curl: 0.06, ...look(index) },
			first ? CALM : QUICK,
			first && !calm.matches ? order * 0.04 : 0
		);
	}
	drawOrder();
}

export function showPage(asShot = false): void {
	const { area, view } = stage;
	const { focus } = state;
	stage.bind(false);
	putAside(area);
	const poses = loose(area);
	for (const index of state.chosen) {
		const pose = poses[index];
		if (index !== focus && pose) sheetOf(index)?.go({ ...aside(pose, view, index), ...look(index) });
	}
	const lying = !asShot && recipe(focus).turns % 2 !== 0;
	sheetOf(focus)?.go({
		x: area.x,
		y: area.y,
		z: 0.12,
		turn: asShot ? 0 : turned(focus),
		size: lying ? Math.min(area.w, area.h / 0.75) * 0.96 : fits(area, 0.98),
		bow: 0.02,
		curl: 0.03,
		...(asShot ? BRIGHT : look(focus))
	});
	part('#original').ariaPressed = String(asShot);
	drawPage();
}

/** Only the light changes: nothing has to be put in place again. */
export function showLight(): void {
	sheetOf(state.focus)?.go(look(state.focus), QUICK);
	drawPage();
	stage.wake();
}

async function showClosed(area: Area): Promise<void> {
	if (state.scene === 'open') leave(area);
	else putAside(area);
	settle(area, 1);
	await wait(calm.matches ? 0 : 620);
	if (state.scene === 'deliver' || state.scene === 'open') bindPile(area);
}

export function showCamera(settling = false): void {
	const { area, view, sheets } = stage;
	stage.bind(false);
	const under = state.shots % sheets.length;
	const size = fits(area, 0.8);
	const poses = loose(area);
	const corner = { x: area.x - area.w / 2 + size * 0.2, y: area.y - area.h / 2 + size * 0.16, size: size * 0.24 };
	for (const sheet of sheets) {
		const { index } = sheet;
		const age = (under - index + sheets.length) % sheets.length;
		const pose = poses[index];
		if (age === 0) sheet.go({ x: area.x, y: area.y, z: 0.02, turn: 0.006, size, bow: 0.03, curl: 0.05, ...BRIGHT });
		else if (age <= Math.min(state.shots, 4)) {
			const turn = Math.sin(index * 9) * 0.12;
			sheet.go(
				{
					...corner,
					y: corner.y - (settling ? size * 0.012 : 0),
					z: 0.4 + 0.03 * (5 - age),
					turn: turn + (settling ? 0.025 : 0),
					bow: 0.01,
					curl: 0.01,
					...BRIGHT
				},
				settling ? QUICK : CALM
			);
		} else if (pose) sheet.go({ ...aside(pose, view, index), ...BRIGHT });
	}
	part('#folio').textContent = `Ms. 12, c. ${folio(state.shots)}`;
}

function showScene(scene: Scene, from: Scene): void {
	const { area } = stage;
	switch (scene) {
		case 'table':
			showTable();
			break;
		case 'gather':
			void showGather(area, from);
			break;
		case 'list':
			showList();
			break;
		case 'page':
			showPage();
			break;
		case 'camera':
			showCamera();
			break;
		case 'deliver':
		case 'open':
			void showClosed(area);
			break;
	}
}

/** The scenes in the order of the page. */
const ORDER: readonly Scene[] = ['table', 'gather', 'list', 'page', 'deliver', 'camera', 'open'];
let shown = 0;

/** Scenes skipped, or one left almost at once: the sheets must already be there when the words arrive. */
function hurried(from: Scene, next: Scene): boolean {
	const now = performance.now();
	const fast = now - shown < 450 || Math.abs(ORDER.indexOf(next) - ORDER.indexOf(from)) > 1;
	shown = now;
	return fast && !calm.matches;
}

/** The PDF is being written: the band comes off, the edges are squared once more, and it closes again. */
export async function seal(): Promise<void> {
	const { area } = stage;
	const here = (): boolean => state.scene === 'deliver';
	if (!here()) return;
	stage.bind(false);
	stage.wake();
	if (!calm.matches) {
		settle(area, 0.5, { feel: QUICK, stagger: 0.03 });
		play('lift');
		stage.wake();
		await wait(360);
		if (!here()) return;
		settle(area, 1, { feel: QUICK });
		play('tap');
		stage.wake();
		await wait(220);
	}
	if (!here()) return;
	bindPile(area);
	play('band');
	stage.wake();
	await wait(calm.matches ? 0 : 280);
}

/** On a table nobody has touched yet, a few sheets lift a corner, the way a hand would run across them. */
export function invite(): void {
	if (state.scene !== 'table' || state.chosen.length > 0 || calm.matches) return;
	const poses = loose(stage.area);
	for (const i of [0, 1, 2, 3]) {
		const [pose, sheet] = [poses[i], sheetOf(i)];
		if (!pose || !sheet) continue;
		const untouched = (): boolean => state.scene === 'table' && !state.chosen.includes(i);
		setTimeout(() => {
			if (!untouched()) return;
			sheet.go({ ...pose, z: pose.z + 0.18, curl: pose.curl + 0.22, ...BRIGHT }, QUICK);
			stage.wake();
			setTimeout(() => {
				if (!untouched()) return;
				sheet.go({ ...pose, ...BRIGHT }, CALM);
				stage.wake();
			}, 240);
		}, i * 120);
	}
}

export function show(next: Scene): void {
	const from = state.scene;
	const fast = hurried(from, next);
	state.scene = next;
	document.documentElement.dataset['scene'] = next;
	for (const section of document.querySelectorAll('main > section')) {
		section.classList.toggle('is-current', section.id === next);
	}
	if (next !== 'table' && next !== 'camera') readyMade();
	if (!state.chosen.includes(state.focus)) state.focus = state.chosen[0] ?? 0;
	// On the list a finger carries a sheet; elsewhere it scrolls.
	stage.canvas.style.touchAction = next === 'list' ? 'none' : 'pan-y';
	stage.light(stage.area, false);
	showScene(next, from);
	if (fast) for (const sheet of stage.sheets) sheet.hurry();
	rustle(from, next);
	drawChosen();
	stage.wake();
}

/** Coming from the table the gathering has sounds of its own; every other change of scene rustles. */
function rustle(from: Scene, next: Scene): void {
	const gathers = next === 'gather' && from === 'table' && !calm.matches;
	if (next !== from && !gathers) play('lift');
}

export function goTo(id: Scene): void {
	part(`#${id}`).scrollIntoView({ behavior: calm.matches ? 'auto' : 'smooth' });
}

export function choose(index: number, on: boolean): void {
	const { chosen } = state;
	if (chosen.includes(index) === on) return;
	state.chosen = on ? [...chosen, index] : chosen.filter((other) => other !== index);
	drawChosen();
	showTable();
	const sheet = sheetOf(index);
	play(on ? 'lift' : 'land', sheet ? pan(stage.project(sheet, 0, 0).x) : 0);
	stage.wake();
}
