/** Where every sheet belongs in each scene. Only numbers: world units, y up, the table at z = 0. */

export type Scene = 'table' | 'gather' | 'list' | 'page' | 'deliver' | 'camera' | 'open';

export interface Area {
	x: number;
	y: number;
	w: number;
	h: number;
}

export interface Pose {
	x: number;
	y: number;
	z: number;
	turn: number;
	size: number;
	/** How much it bows, and how far its free corner lifts. */
	bow: number;
	curl: number;
}

/** A sheet is three wide and four tall. */
export const RATIO = 0.75;
const STEP_Z = 0.012;

/** The same untidiness every time: a hand put them down, not a grid. */
export function untidy(seed: number): number {
	const s = Math.sin(seed * 127.1 + 311.7) * 43758.5453;
	return (s - Math.floor(s)) * 2 - 1;
}

const rest = (i: number): Pick<Pose, 'bow' | 'curl'> => ({
	bow: 0.02 + 0.022 * (untidy(i * 3.1) + 1),
	curl: 0.03 + 0.05 * (untidy(i * 5.7) + 1)
});

function grid(area: Area, count: number, gap: number): { x: number; y: number; size: number; cols: number }[] {
	let best = { size: 0, cols: 1 };
	for (let cols = 1; cols <= count; cols++) {
		const rows = Math.ceil(count / cols);
		const size = Math.min(area.h / (rows + (rows - 1) * gap), area.w / RATIO / (cols + (cols - 1) * gap));
		if (size > best.size) best = { size, cols };
	}
	const { size, cols } = best;
	const rows = Math.ceil(count / cols);
	const [sx, sy] = [size * RATIO * (1 + gap), size * (1 + gap)];
	return Array.from({ length: count }, (_, i) => {
		const row = Math.floor(i / cols);
		const inRow = row === rows - 1 ? count - cols * (rows - 1) : cols;
		return {
			x: area.x + ((i % cols) - (inRow - 1) / 2) * sx,
			y: area.y - (row - (rows - 1) / 2) * sy,
			size,
			cols
		};
	});
}

export function slots(area: Area, count: number): { x: number; y: number; size: number }[] {
	// Leave room around the sheets so a lifted page still fits inside the drag area.
	return grid({ ...area, w: area.w * 0.9, h: area.h * 0.9 }, count, 0.1);
}

/** Loose photographs, close enough to cover the table. */
export function table(area: Area, count: number): Pose[] {
	return grid(area, count, 0.07).map(({ x, y, size }, i) => ({
		x: x + untidy(i) * size * 0.045,
		y: y + untidy(i + 40) * size * 0.04,
		z: STEP_Z * (1 + (i % 4)),
		turn: untidy(i + 80) * 0.055,
		size,
		...rest(i)
	}));
}

/** One pile in the middle of the area. `square`: 0 as it fell, 1 perfectly even. */
export function pile(area: Area, count: number, size: number, square: number): Pose[] {
	return Array.from({ length: count }, (_, i) => ({
		x: area.x + untidy(i + 9) * size * 0.06 * (1 - square),
		y: area.y + untidy(i + 19) * size * 0.05 * (1 - square),
		// The first page is on top.
		z: 0.16 + STEP_Z * (count - i) * 3,
		turn: untidy(i + 29) * 0.1 * (1 - square),
		size,
		bow: 0.006,
		curl: 0.004
	}));
}

/** Out of the way, off the edge of what one is looking at. */
export function aside(pose: Pose, view: Area, i: number): Pose {
	const angle = Math.atan2(pose.y - view.y, pose.x - view.x) + untidy(i + 60) * 0.3;
	const far = Math.hypot(view.w, view.h) * 0.75 + pose.size;
	return { ...pose, x: view.x + Math.cos(angle) * far, y: view.y + Math.sin(angle) * far, turn: untidy(i) * 0.8 };
}

export const fits = (area: Area, share: number): number => Math.min(area.h, area.w / RATIO) * share;

/** The folio a shot gets: 4r, 4v, 5r… */
export const folio = (shot: number): string => `${4 + Math.floor(shot / 2)}${shot % 2 ? 'v' : 'r'}`;
