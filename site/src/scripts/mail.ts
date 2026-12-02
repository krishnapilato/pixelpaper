/**
 * The address is not written in the page, so bots that read pages for addresses find none. It is put together only when
 * a person reaches the link: a pointer over it, a finger on it, the keyboard on it. Without scripts the link opens the
 * issues of the repository instead.
 */

/** The parts are written backwards; an address is plain ASCII, so reversing it character by character is safe. */
const turn = (text: string): string => Array.from(text).reverse().join('');

for (const link of document.querySelectorAll<HTMLAnchorElement>('a[data-mail]')) {
	const [name = '', place = ''] = (link.dataset['mail'] ?? '').split(' ');
	const write = (): void => {
		link.href = `mailto:${turn(name)}@${turn(place)}`;
	};
	for (const type of ['pointerenter', 'pointerdown', 'focus', 'click']) link.addEventListener(type, write);
}
