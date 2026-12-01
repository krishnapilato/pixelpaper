/** What the visitor has chosen so far. */
import { list } from './dom.ts';
import type { Scene } from './layout.ts';
import type { Stage } from './stage.ts';

export interface Recipe {
	turns: number;
	light: number;
	contrast: number;
}

/** What one gathers if one just presses the button. */
const READY_MADE = [0, 1, 5, 8, 11];

export const urls = list('#sheets');
export const names = list('#names');

interface State {
	scene: Scene;
	chosen: readonly number[];
	/** The sheet being adjusted. */
	focus: number;
	shots: number;
}

export const state: State = { scene: 'table', chosen: [], focus: 0, shots: 0 };

/** Set once, as soon as there is a table. */
export let stage: Stage;
export function setStage(made: Stage): void {
	stage = made;
}

const recipes = new Map<number, Recipe>();
export function recipe(index: number): Recipe {
	const known = recipes.get(index) ?? { turns: 0, light: 1, contrast: 1 };
	recipes.set(index, known);
	return known;
}

export const toned = ({ light, contrast }: Recipe): boolean => light !== 1 || contrast !== 1;
export const plain = (made: Recipe): boolean => made.turns % 4 === 0 && !toned(made);
export const nameOf = (index: number): string => names[index] ?? '';

export function readyMade(): void {
	if (state.chosen.length === 0) state.chosen = READY_MADE;
}

export function reorder(index: number, to: number): void {
	const rest = state.chosen.filter((other) => other !== index);
	rest.splice(Math.max(0, Math.min(rest.length, to)), 0, index);
	state.chosen = rest;
}
