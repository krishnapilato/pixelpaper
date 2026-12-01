/** The visitor sits down at the table. */
import { connect } from './controls.ts';
import { offer } from './deliver.ts';
import { calm, find, part } from './dom.ts';
import { listen } from './hands.ts';
import type { Scene } from './layout.ts';
import { drawBadges, drawChosen } from './panels.ts';
import { layDown, show } from './scenes.ts';
import { Stage } from './stage.ts';
import { setStage, stage, state, urls } from './state.ts';

function badgePlace(index: number): { x: number; y: number } {
	const sheet = stage.sheets[index];
	return sheet ? stage.project(sheet, 0.86, 0.9) : { x: 0, y: 0 };
}

/** The section in the middle of the window is the scene. */
function watch(): void {
	const observer = new IntersectionObserver(
		(entries) => {
			for (const { isIntersecting, target } of entries)
				if (isIntersecting && target.id !== state.scene) show(target.id as Scene);
		},
		{ rootMargin: '-48% 0px -48% 0px' }
	);
	for (const section of document.querySelectorAll('main > section')) observer.observe(section);
	let again: ReturnType<typeof setTimeout> | undefined;
	addEventListener('resize', () => {
		stage.resize();
		clearTimeout(again);
		again = setTimeout(() => {
			show(state.scene);
		}, 120);
	});
}

async function begin(): Promise<void> {
	const canvas = find('.stage', HTMLCanvasElement);
	setStage(new Stage(canvas, part('.free')));
	stage.still = calm.matches;
	calm.addEventListener('change', () => {
		stage.still = calm.matches;
	});
	stage.ondraw = (): void => {
		drawBadges(badgePlace);
	};
	await Promise.all([stage.load(urls), document.fonts.ready]);
	layDown();
	listen(canvas);
	connect();
	offer();
	watch();
	drawChosen();
	document.documentElement.classList.add('ready');
	stage.wake();
}

begin().catch(() => {
	// No WebGL: the words are still there.
	document.documentElement.classList.add('flat');
});
