/** The document, for real. */
import { find, part, say } from './dom.ts';
import { folio } from './layout.ts';
import { writePdf, writeZip } from './pdf.ts';
import { play } from './sound.ts';
import { nameOf, recipe, state, toned, urls } from './state.ts';

type Bytes = Uint8Array<ArrayBuffer>;

interface Shot {
	index: number;
	file: string;
	folio: string;
	bytes: Bytes;
	sha: string;
}

const WIDTH = 900;
const HEIGHT = 1200;
const photographs = new Map<number, Bytes>();
let written: { pdf: Bytes; zip: Bytes } | null = null;

async function photograph(index: number): Promise<Bytes> {
	const known = photographs.get(index);
	if (known) return known;
	const response = await fetch(urls[index] ?? '');
	if (!response.ok) throw new Error(`No photograph: ${response.status}`);
	const bytes = new Uint8Array(await response.arrayBuffer());
	photographs.set(index, bytes);
	return bytes;
}

/** Made again, once, from the original. */
async function developed(index: number, bytes: Bytes): Promise<Bytes> {
	const { light, contrast } = recipe(index);
	const bitmap = await createImageBitmap(new Blob([bytes]));
	const sheet = new OffscreenCanvas(WIDTH, HEIGHT);
	const ctx = sheet.getContext('2d');
	if (!ctx) throw new Error('No canvas');
	ctx.filter = `brightness(${light}) contrast(${contrast})`;
	ctx.drawImage(bitmap, 0, 0);
	bitmap.close();
	const blob = await sheet.convertToBlob({ type: 'image/jpeg', quality: 0.95 });
	return new Uint8Array(await blob.arrayBuffer());
}

async function digest(bytes: Bytes): Promise<string> {
	const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
	return [...hash].map((byte) => byte.toString(16).padStart(2, '0')).join('');
}

async function shot(index: number, i: number): Promise<Shot> {
	const bytes = await photograph(index);
	return { index, file: `originals/ms12_c${folio(i)}.jpg`, folio: folio(i), bytes, sha: await digest(bytes) };
}

function bundle(pdf: Bytes, shots: readonly Shot[]): Bytes {
	const text = new TextEncoder();
	const rows = shots.map(
		({ index, ...made }, i) => `${i + 1},Ms. 12,${made.folio},"${nameOf(index)}",${made.file},${made.sha}`
	);
	const sums = shots.map(({ sha, file }) => `${sha}  ${file}\n`);
	return writeZip([
		{ name: 'ms12.pdf', bytes: pdf },
		...shots.map(({ file, bytes }) => ({ name: file, bytes })),
		{ name: 'index.csv', bytes: text.encode(['page,shelfmark,folio,title,file,sha256', ...rows].join('\r\n')) },
		{ name: 'checksums.sha256', bytes: text.encode(sums.join('')) }
	]);
}

const size = (bytes: number): string =>
	bytes < 1e6 ? `${Math.round(bytes / 1e3)} kB` : `${(bytes / 1e6).toFixed(1)} MB`;

function result(pdf: Bytes, shots: readonly Shot[], took: number): string {
	const redone = shots.filter(({ index }) => toned(recipe(index))).length;
	const same = shots.length - redone;
	const time = took < 10 ? took.toFixed(1) : Math.round(took);
	const pages = shots.length === 1 ? 'page' : 'pages';
	const again = `; ${redone} ${redone === 1 ? 'was' : 'were'} made once more from the original, because you changed the light`;
	return (
		`${shots.length} ${pages}, ${size(pdf.length)}, put together in ${time} ms. ` +
		`${same} ${same === 1 ? 'photograph is' : 'photographs are'} in it byte for byte${redone > 0 ? again : ''}.`
	);
}

function sum({ folio: at, sha }: Shot): HTMLElement {
	const item = document.createElement('li');
	item.className = 'sum';
	const [name, code] = [document.createElement('span'), document.createElement('code')];
	name.textContent = `c. ${at}`;
	code.textContent = `${sha.slice(0, 20)}…`;
	item.append(name, code);
	return item;
}

async function write(): Promise<void> {
	const shots = await Promise.all(state.chosen.map(shot));
	const pages = await Promise.all(
		shots.map(async ({ index, bytes }) => ({
			jpeg: toned(recipe(index)) ? await developed(index, bytes) : bytes,
			width: WIDTH,
			height: HEIGHT,
			turns: recipe(index).turns
		}))
	);
	const began = performance.now();
	const pdf = writePdf('Ms. 12', pages);
	const took = performance.now() - began;
	written = { pdf, zip: bundle(pdf, shots) };
	part('#result').textContent = result(pdf, shots, took);
	part('#hashes').replaceChildren(...shots.map(sum));
	part('#made').hidden = false;
	play('tap');
	say('The PDF is written.');
}

function save(bytes: Bytes | undefined, name: string, type: string): void {
	if (!bytes) return;
	const link = document.createElement('a');
	link.href = URL.createObjectURL(new Blob([bytes], { type }));
	link.download = name;
	link.click();
	setTimeout(() => {
		URL.revokeObjectURL(link.href);
	}, 4000);
}

export function offer(): void {
	find('#write', HTMLButtonElement).addEventListener('click', () => {
		write().catch(() => {
			part('#result').textContent = 'A photograph did not load. Check the connection, then write the PDF again.';
		});
	});
	part('#save-pdf').addEventListener('click', () => {
		save(written?.pdf, 'ms12.pdf', 'application/pdf');
	});
	part('#save-zip').addEventListener('click', () => {
		save(written?.zip, 'ms12.zip', 'application/zip');
	});
}
