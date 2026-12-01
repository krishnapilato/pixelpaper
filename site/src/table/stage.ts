/** The table: a lamp, a wool top, and the sheets on it. Draws only while something moves. */
import * as THREE from 'three';
import { RATIO, untidy, type Area } from './layout.ts';
import { Sheet, sheetGeometry } from './sheet.ts';

/** How many world units tall the window is. */
const TALL = 10;
const FOV = 24;
const FAR = TALL / 2 / Math.tan(THREE.MathUtils.degToRad(FOV / 2));

function wool(): THREE.CanvasTexture {
	const canvas = document.createElement('canvas');
	canvas.width = canvas.height = 512;
	const ctx = canvas.getContext('2d');
	if (ctx) {
		const image = ctx.createImageData(512, 512);
		for (let i = 0; i < 512 * 512; i++) {
			const value = 104 + Math.random() * 46;
			image.data.set([value, value, value * 1.02, 255], i * 4);
		}
		ctx.putImageData(image, 0, 0);
		// Short fibres in every direction, lighter and darker: felted wool, not fabric.
		for (let i = 0; i < 9000; i++) {
			const [x, y, a, l] = [Math.random() * 512, Math.random() * 512, Math.random() * 6.28, 4 + Math.random() * 11];
			ctx.strokeStyle = Math.random() < 0.5 ? 'rgb(255 255 255 / 7%)' : 'rgb(0 0 0 / 9%)';
			ctx.beginPath();
			ctx.moveTo(x, y);
			ctx.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l);
			ctx.stroke();
		}
	}
	const texture = new THREE.CanvasTexture(canvas);
	texture.wrapS = texture.wrapT = THREE.RepeatWrapping;
	texture.repeat.set(16, 11);
	texture.colorSpace = THREE.SRGBColorSpace;
	texture.anisotropy = 4;
	return texture;
}

/** The strip of blue paper that closes a gathering, with its shelfmark. */
function strip(): THREE.CanvasTexture {
	const canvas = document.createElement('canvas');
	canvas.width = 1024;
	canvas.height = 160;
	const ctx = canvas.getContext('2d');
	if (ctx) {
		ctx.fillStyle = '#33518c';
		ctx.fillRect(0, 0, 1024, 160);
		for (let i = 0; i < 2600; i++) {
			ctx.fillStyle = Math.random() < 0.5 ? 'rgb(255 255 255 / 4%)' : 'rgb(0 0 20 / 5%)';
			ctx.fillRect(Math.random() * 1024, Math.random() * 160, 2 + Math.random() * 14, 1.4);
		}
		ctx.fillStyle = '#efe8d6';
		ctx.fillRect(380, 30, 264, 100);
		ctx.fillStyle = '#2a2a2e';
		ctx.font = '500 46px "Roboto Flex Variable", sans-serif';
		ctx.textAlign = 'center';
		ctx.textBaseline = 'middle';
		ctx.fillText('Ms. 12', 512, 82);
	}
	const texture = new THREE.CanvasTexture(canvas);
	texture.colorSpace = THREE.SRGBColorSpace;
	return texture;
}

export class Stage {
	readonly sheets: Sheet[] = [];
	private readonly renderer: THREE.WebGLRenderer;
	private readonly scene = new THREE.Scene();
	private readonly camera = new THREE.PerspectiveCamera(FOV, 1, 1, 60);
	private readonly lamp = new THREE.SpotLight(0xfff4e6, 2.7, 0, 0.62, 1, 0);
	private readonly lampGoal = new THREE.Vector3();
	private readonly band: THREE.Mesh;
	private bandAt = 0;
	private bandGoal = 0;
	private bandPlace: Area & { z: number } = { x: 0, y: 0, w: 1, h: 1, z: 0 };
	private frame = 0;
	private last = 0;
	/** Called after every drawing, with the sheets where they are now. */
	ondraw: (() => void) | undefined;
	still = false;

	constructor(
		readonly canvas: HTMLCanvasElement,
		private readonly free: HTMLElement
	) {
		this.renderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' });
		this.renderer.setPixelRatio(Math.min(devicePixelRatio, 1.75));
		this.renderer.shadowMap.enabled = true;
		this.renderer.shadowMap.type = THREE.PCFShadowMap;
		this.renderer.toneMapping = THREE.NeutralToneMapping;
		this.renderer.setClearColor(0x0c0f15);
		this.camera.position.z = FAR;
		const top = wool();
		const desk = new THREE.Mesh(
			new THREE.PlaneGeometry(60, 40),
			new THREE.MeshStandardMaterial({ map: top, bumpMap: top, bumpScale: 2.2, color: 0x8494b4, roughness: 1 })
		);
		desk.receiveShadow = true;
		this.lamp.castShadow = true;
		this.lamp.shadow.mapSize.set(2048, 2048);
		this.lamp.shadow.radius = 5;
		this.lamp.shadow.bias = -0.0006;
		this.lamp.shadow.normalBias = 0.02;
		this.lamp.shadow.camera.near = 4;
		this.lamp.shadow.camera.far = 40;
		this.band = new THREE.Mesh(
			new THREE.PlaneGeometry(1, 1),
			new THREE.MeshStandardMaterial({ map: strip(), roughness: 0.85 })
		);
		this.band.castShadow = true;
		this.band.visible = false;
		this.scene.add(desk, this.lamp, this.lamp.target, this.band, new THREE.HemisphereLight(0xd5def2, 0x20232c, 0.95));
		this.resize();
	}

	async load(urls: readonly string[]): Promise<void> {
		const loader = new THREE.TextureLoader();
		const geometry = sheetGeometry();
		await Promise.all(
			urls.map(async (url, i) => {
				const texture = await loader.loadAsync(url);
				texture.colorSpace = THREE.SRGBColorSpace;
				texture.anisotropy = 8;
				const sheet = new Sheet(i, texture, geometry);
				this.sheets[i] = sheet;
				this.scene.add(sheet.mesh);
			})
		);
	}

	private get unit(): number {
		return this.canvas.clientHeight / TALL;
	}

	get view(): Area {
		return { x: 0, y: 0, w: this.canvas.clientWidth / this.unit, h: TALL };
	}

	toWorld(x: number, y: number): { x: number; y: number } {
		return {
			x: (x - this.canvas.clientWidth / 2) / this.unit,
			y: (this.canvas.clientHeight / 2 - y) / this.unit
		};
	}

	/** The part of the window the words leave free. */
	get area(): Area {
		const rect = this.free.getBoundingClientRect();
		return {
			...this.toWorld(rect.left + rect.width / 2, rect.top + rect.height / 2),
			w: rect.width / this.unit,
			h: rect.height / this.unit
		};
	}

	resize(): void {
		const { clientWidth, clientHeight } = this.canvas;
		this.renderer.setSize(clientWidth, clientHeight, false);
		this.camera.aspect = clientWidth / Math.max(1, clientHeight);
		this.camera.updateProjectionMatrix();
		this.wake();
	}

	light(area: Area, jump: boolean): void {
		this.lampGoal.set(area.x, area.y, 0);
		if (jump) this.lamp.target.position.copy(this.lampGoal);
		this.wake();
	}

	/** Closes a pile with its band, or takes it off. */
	bind(on: boolean, pile?: { x: number; y: number; size: number; z: number }): void {
		this.bandGoal = on ? 1 : 0;
		if (pile) this.bandPlace = { x: pile.x, y: pile.y, w: pile.size * RATIO * 1.012, h: pile.size * 0.12, z: pile.z };
		if (this.still) this.bandAt = this.bandGoal;
		this.wake();
	}

	pick(x: number, y: number): Sheet | null {
		const ray = new THREE.Raycaster();
		ray.setFromCamera(
			new THREE.Vector2((x / this.canvas.clientWidth) * 2 - 1, 1 - (y / this.canvas.clientHeight) * 2),
			this.camera
		);
		const [hit] = ray.intersectObjects(this.sheets.map(({ mesh }) => mesh));
		return (hit?.object.userData['sheet'] as Sheet | undefined) ?? null;
	}

	/** Where a corner of a sheet is on the screen. */
	project(sheet: Sheet, across: number, up: number): { x: number; y: number } {
		const point = new THREE.Vector3((across * RATIO) / 2, up / 2, 0);
		sheet.mesh.updateMatrixWorld();
		sheet.mesh.localToWorld(point).project(this.camera);
		return { x: ((point.x + 1) / 2) * this.canvas.clientWidth, y: ((1 - point.y) / 2) * this.canvas.clientHeight };
	}

	wake(): void {
		if (this.frame) return;
		this.last = performance.now();
		this.frame = requestAnimationFrame(this.tick);
	}

	private readonly tick = (now: number): void => {
		const seconds = Math.min(0.05, Math.max(0, now - this.last) / 1000);
		this.last = now;
		let moving = false;
		for (const sheet of this.sheets) {
			if (this.still) sheet.jump();
			else if (sheet.step(seconds)) moving = true;
			sheet.place();
		}
		moving = this.follow(seconds) || moving;
		this.renderer.render(this.scene, this.camera);
		this.ondraw?.();
		this.frame = moving ? requestAnimationFrame(this.tick) : 0;
	};

	/** Lamp and band. */
	private follow(seconds: number): boolean {
		const near = 1 - Math.exp(-seconds * (this.still ? 1000 : 2.6));
		const target = this.lamp.target.position;
		target.lerp(this.lampGoal, near);
		this.lamp.position.set(target.x - 5.5, target.y + 7.5, 15);
		this.bandAt += (this.bandGoal - this.bandAt) * (1 - Math.exp(-seconds * 7));
		if (Math.abs(this.bandGoal - this.bandAt) < 0.002) this.bandAt = this.bandGoal;
		const { x, y, w, h, z } = this.bandPlace;
		this.band.visible = this.bandAt > 0.004;
		this.band.scale.set(Math.max(0.001, w * this.bandAt), h, 1);
		// It comes round from the left.
		this.band.position.set(x - (w * (1 - this.bandAt)) / 2, y - h * 0.9 + untidy(3) * 0.004, z + 0.03);
		return target.distanceTo(this.lampGoal) > 0.004 || this.bandAt !== this.bandGoal;
	}
}
