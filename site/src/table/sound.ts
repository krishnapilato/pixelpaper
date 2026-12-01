/** Paper, computed sample by sample: no recordings. Quiet, and only after a touch. */

type Kind = 'lift' | 'land' | 'tap' | 'band' | 'shutter';

class Filter {
	private low = 0;
	private band = 0;

	constructor(private readonly rate: number) {}

	step(input: number, hertz: number, q: number): { low: number; band: number } {
		const f = 2 * Math.sin(Math.PI * Math.min(0.22, hertz / this.rate));
		this.low += f * this.band;
		this.band += f * (input - this.low - this.band / q);
		return { low: this.low, band: this.band };
	}
}

const noise = (): number => Math.random() * 2 - 1;

function render(rate: number, seconds: number, sample: (time: number, t: number) => number): Float32Array<ArrayBuffer> {
	const out = new Float32Array(Math.ceil(rate * seconds));
	for (let i = 0; i < out.length; i++) out[i] = sample(i / rate, i / out.length);
	const loudest = out.reduce((most, value) => Math.max(most, Math.abs(value)), 0.001);
	return out.map((value) => value / loudest);
}

function make(kind: Kind, rate: number): Float32Array<ArrayBuffer> {
	const [a, b, c] = [new Filter(rate), new Filter(rate), new Filter(rate)];
	const decay = (time: number, seconds: number): number => Math.min(1, time / 0.002) * Math.exp(-time / seconds);
	let grain = 0;
	const crackle = (density: number): number => {
		if (Math.random() < density / rate) grain = 0.4 + Math.random() * 0.6;
		grain *= 0.986;
		return c.step(grain * noise(), 2900, 1).band;
	};
	switch (kind) {
		case 'lift':
			return render(rate, 0.22, (_, t) => {
				const body = Math.sin(Math.PI * t) ** 0.8;
				return a.step(noise(), 900 + 2100 * t, 0.7).band * body * 0.5 + crackle(420 * body) * body;
			});
		case 'land':
			return render(
				rate,
				0.16,
				(time, t) => a.step(noise(), 620, 0.6).band * decay(time, 0.02) + crackle(300 * (1 - t)) * (1 - t) * 0.4
			);
		case 'tap':
			return render(
				rate,
				0.12,
				(time) =>
					a.step(noise(), 1500, 0.6).band * decay(time, 0.008) + b.step(noise(), 420, 0.7).band * decay(time, 0.014)
			);
		case 'band':
			return render(rate, 0.3, (_, t) => {
				const pull = Math.sin(Math.PI * t) * (0.4 + 0.6 * t);
				return a.step(noise(), 1500 - 500 * t, 0.6).band * pull * 0.6 + crackle(200 * pull);
			});
		case 'shutter':
			return render(
				rate,
				0.1,
				(time) =>
					a.step(noise(), 2600, 0.8).band * decay(time, 0.005) +
					(time > 0.045 ? b.step(noise(), 1900, 0.8).band * decay(time - 0.045, 0.006) * 0.8 : 0)
			);
	}
}

const LOUD: Record<Kind, number> = { lift: 0.05, land: 0.09, tap: 0.14, band: 0.09, shutter: 0.1 };

let context: AudioContext | null = null;
let enabled = true;

export function toggleSound(): boolean {
	enabled = !enabled;
	return enabled;
}
const buffers = new Map<Kind, AudioBuffer>();

function wake(): void {
	if (context) return;
	const audio = new AudioContext();
	context = audio;
	for (const [i, kind] of (Object.keys(LOUD) as Kind[]).entries())
		setTimeout(
			() => {
				const samples = make(kind, audio.sampleRate);
				const buffer = audio.createBuffer(1, samples.length, audio.sampleRate);
				buffer.copyToChannel(samples, 0);
				buffers.set(kind, buffer);
			},
			60 + i * 40
		);
}

addEventListener('pointerdown', wake, { once: true, capture: true });
addEventListener('keydown', wake, { once: true, capture: true });

/** `x` from -1 (left) to 1. */
export function play(kind: Kind, x = 0): void {
	if (!enabled) return;
	const buffer = buffers.get(kind);
	if (!context || !buffer) return;
	// Suspended in the background, or interrupted by a call.
	if (context.state !== 'running') void context.resume();
	const source = new AudioBufferSourceNode(context, { buffer, playbackRate: 0.92 + Math.random() * 0.16 });
	const gain = new GainNode(context, { gain: LOUD[kind] * (0.8 + Math.random() * 0.4) });
	source
		.connect(gain)
		.connect(new StereoPannerNode(context, { pan: Math.max(-1, Math.min(1, x)) * 0.7 }))
		.connect(context.destination);
	source.start();
	// Not every browser can.
	if (kind !== 'lift' && 'vibrate' in navigator) navigator.vibrate(kind === 'tap' ? 12 : 6);
}
