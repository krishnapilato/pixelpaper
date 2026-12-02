/**
 * The banner steps aside while the visitor reads on, and comes back as soon as they turn back, at the top and at the
 * end of the page. The table does not move: the room it leaves stays where it was.
 */

/** Pixels of scrolling in one direction before the banner answers: a trembling finger is not a decision. */
const STEADY = 24;
/** Near the top or the end of the page it always shows. */
const EDGE = 80;

export function banner(): void {
	const bar = document.querySelector<HTMLElement>('.banner');
	if (!bar) return;
	let last = scrollY;
	let travelled = 0;
	let pending = false;

	const place = (): void => {
		pending = false;
		const now = scrollY;
		const step = now - last;
		last = now;
		// A change of direction starts the count again.
		travelled = Math.sign(step) === Math.sign(travelled) ? travelled + step : step;
		const end = document.documentElement.scrollHeight - innerHeight - now < EDGE;
		const away = now > EDGE && !end && !bar.contains(document.activeElement);
		if (!away) bar.classList.remove('away');
		else if (Math.abs(travelled) >= STEADY) bar.classList.toggle('away', travelled > 0);
	};

	addEventListener(
		'scroll',
		() => {
			if (pending) return;
			pending = true;
			requestAnimationFrame(place);
		},
		{ passive: true }
	);
	// Reached with the keyboard, it is there to be used.
	bar.addEventListener('focusin', () => {
		bar.classList.remove('away');
	});
}
