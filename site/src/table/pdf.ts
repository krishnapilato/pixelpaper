/**
 * Writes a PDF the way the new app will: each photograph's JPEG bytes are copied in as they are, and a rotation is only
 * an instruction next to them. Nothing is decoded, so nothing is lost.
 */

export interface PdfPage {
	jpeg: Uint8Array<ArrayBuffer>;
	width: number;
	height: number;
	/** Clockwise quarter turns. */
	turns: number;
}

const SHORT_EDGE_PT = 420;

export function writePdf(title: string, pages: readonly PdfPage[]): Uint8Array<ArrayBuffer> {
	const text = new TextEncoder();
	const parts: Uint8Array<ArrayBuffer>[] = [];
	const offsets: number[] = [];
	let length = 0;
	const put = (chunk: string | Uint8Array<ArrayBuffer>): void => {
		const bytes = typeof chunk === 'string' ? text.encode(chunk) : chunk;
		parts.push(bytes);
		length += bytes.length;
	};
	const object = (id: number, body: () => void): void => {
		offsets[id] = length;
		put(`${id} 0 obj\n`);
		body();
		put('\nendobj\n');
	};
	const pageId = (i: number): number => 4 + i * 3;

	put('%PDF-1.7\n');
	object(1, () => {
		put('<< /Type /Catalog /Pages 2 0 R >>');
	});
	object(2, () => {
		put(`<< /Type /Pages /Count ${pages.length} /Kids [${pages.map((_, i) => `${pageId(i)} 0 R`).join(' ')}] >>`);
	});
	object(3, () => {
		put(`<< /Title (${title.replace(/[()\\]/g, '\\$&')}) /Creator (PixelPaper) >>`);
	});
	for (const [i, page] of pages.entries()) {
		const id = pageId(i);
		const scale = SHORT_EDGE_PT / Math.min(page.width, page.height);
		const [w, h] = [page.width * scale, page.height * scale].map((n) => Math.round(n)) as [number, number];
		object(id, () => {
			put(
				`<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${w} ${h}] /Rotate ${(page.turns % 4) * 90} ` +
					`/Resources << /XObject << /P ${id + 1} 0 R >> >> /Contents ${id + 2} 0 R >>`
			);
		});
		object(id + 1, () => {
			put(
				`<< /Type /XObject /Subtype /Image /Width ${page.width} /Height ${page.height} /ColorSpace /DeviceRGB ` +
					`/BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpeg.length} >>\nstream\n`
			);
			put(page.jpeg);
			put('\nendstream');
		});
		const draw = `q ${w} 0 0 ${h} 0 0 cm /P Do Q`;
		object(id + 2, () => {
			put(`<< /Length ${draw.length} >>\nstream\n${draw}\nendstream`);
		});
	}
	const start = length;
	const count = pageId(pages.length);
	put(`xref\n0 ${count}\n0000000000 65535 f \n`);
	for (let id = 1; id < count; id++) put(`${String(offsets[id] ?? 0).padStart(10, '0')} 00000 n \n`);
	put(`trailer\n<< /Size ${count} /Root 1 0 R /Info 3 0 R >>\nstartxref\n${start}\n%%EOF\n`);
	return join(parts, length);
}

function join(parts: readonly Uint8Array<ArrayBuffer>[], length: number): Uint8Array<ArrayBuffer> {
	const out = new Uint8Array(length);
	let at = 0;
	for (const part of parts) {
		out.set(part, at);
		at += part.length;
	}
	return out;
}

/* ---- the folder handed over: a ZIP that only stores, because JPEGs do not get smaller ---- */

const CRC = Uint32Array.from({ length: 256 }, (_, n) => {
	let c = n;
	for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
	return c >>> 0;
});

function crc32(bytes: Uint8Array): number {
	let c = 0xffffffff;
	for (const byte of bytes) c = (CRC[(c ^ byte) & 255] ?? 0) ^ (c >>> 8);
	return (c ^ 0xffffffff) >>> 0;
}

export function writeZip(files: readonly { name: string; bytes: Uint8Array<ArrayBuffer> }[]): Uint8Array<ArrayBuffer> {
	const text = new TextEncoder();
	const parts: Uint8Array<ArrayBuffer>[] = [];
	const directory: Uint8Array<ArrayBuffer>[] = [];
	let at = 0;
	const header = (signature: number, fields: readonly [size: 2 | 4, value: number][]): Uint8Array<ArrayBuffer> => {
		const all: readonly [2 | 4, number][] = [[4, signature], ...fields];
		const view = new DataView(new ArrayBuffer(all.reduce((sum, [size]) => sum + size, 0)));
		let offset = 0;
		for (const [size, value] of all) {
			if (size === 2) view.setUint16(offset, value, true);
			else view.setUint32(offset, value, true);
			offset += size;
		}
		return new Uint8Array(view.buffer);
	};
	for (const { name, bytes } of files) {
		const title = text.encode(name);
		const common: [2 | 4, number][] = [
			[2, 20],
			[2, 0x0800],
			[2, 0],
			[2, 0],
			[2, 0x5c21],
			[4, crc32(bytes)],
			[4, bytes.length],
			[4, bytes.length],
			[2, title.length],
			[2, 0]
		];
		const local = header(0x04034b50, common);
		directory.push(header(0x02014b50, [[2, 20], ...common, [2, 0], [2, 0], [2, 0], [4, 0], [4, at]]), title);
		parts.push(local, title, bytes);
		at += local.length + title.length + bytes.length;
	}
	const size = directory.reduce((sum, { length }) => sum + length, 0);
	const end = header(0x06054b50, [
		[2, 0],
		[2, 0],
		[2, files.length],
		[2, files.length],
		[4, size],
		[4, at],
		[2, 0]
	]);
	return join([...parts, ...directory, end], at + size + end.length);
}
