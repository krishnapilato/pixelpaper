/** A sheet of paper: a bent plane that casts its real shadow, and ten springs that carry it. */
import * as THREE from 'three';
import { RATIO, type Pose } from './layout.ts';

const KEYS = ['x', 'y', 'z', 'turn', 'size', 'bow', 'curl', 'light', 'contrast', 'dim'] as const;
type Key = (typeof KEYS)[number];

interface Spring {
	at: number;
	speed: number;
	goal: number;
}

/** Material 3 Expressive, "slow spatial": a hint of overshoot, like paper finding its place. */
export const CALM = { stiffness: 62, damping: 0.86 };
export const QUICK = { stiffness: 320, damping: 0.8 };

const BEND = /* glsl */ `
	uniform float uBow, uCurl;
	float corner(vec2 p) { return max(0.0, p.x / 0.375 - p.y / 0.5 - 0.92); }
	float lift(vec2 p) { float d = corner(p); return uBow * (p.y * p.y * 1.6 + p.x * p.x * 0.9) + uCurl * d * d; }
	vec3 bent(vec2 p) {
		float d = corner(p);
		return normalize(vec3(-(uBow * 1.8 * p.x + uCurl * 2.0 * d / 0.375), -(uBow * 3.2 * p.y - uCurl * 2.0 * d / 0.5), 1.0));
	}
`;

type Uniforms = Record<'uBow' | 'uCurl' | 'uLight' | 'uContrast' | 'uDim', { value: number }>;

function bend(material: THREE.Material, uniforms: Uniforms, look: boolean): void {
	material.onBeforeCompile = (shader) => {
		Object.assign(shader.uniforms, uniforms);
		shader.vertexShader = shader.vertexShader
			.replace('#include <common>', `#include <common>\n${BEND}`)
			.replace('#include <beginnormal_vertex>', 'vec3 objectNormal = bent(position.xy);')
			.replace('#include <begin_vertex>', 'vec3 transformed = vec3(position.xy, position.z + lift(position.xy));');
		if (!look) return;
		shader.fragmentShader = shader.fragmentShader
			.replace('#include <common>', '#include <common>\nuniform float uLight, uContrast, uDim;')
			.replace(
				'#include <map_fragment>',
				// The sliders work on what one sees, so on display values: as the canvas that writes the file does.
				`#include <map_fragment>
				vec3 seen = pow(max(diffuseColor.rgb, 0.0), vec3(1.0 / 2.2));
				seen = clamp((seen * uLight - 0.5) * uContrast + 0.5, 0.0, 1.0);
				diffuseColor.rgb = pow(seen, vec3(2.2)) * uDim;`
			);
	};
}

export class Sheet {
	readonly mesh: THREE.Mesh;
	readonly springs: Record<Key, Spring>;
	private readonly uniforms: Uniforms = {
		uBow: { value: 0 },
		uCurl: { value: 0 },
		uLight: { value: 1 },
		uContrast: { value: 1 },
		uDim: { value: 1 }
	};
	private wait = 0;
	private feel = CALM;
	/** Called once, when it has flown and touches down. */
	private landed: (() => void) | undefined;
	/** Who flies over whom: the order they will lie in, so they never cross. */
	over: number;
	/** Under a finger it bends as it is carried. */
	private carried = 0;

	constructor(
		readonly index: number,
		texture: THREE.Texture,
		geometry: THREE.PlaneGeometry
	) {
		this.over = index * 0.5;
		const material = new THREE.MeshStandardMaterial({ map: texture, roughness: 0.94, side: THREE.DoubleSide });
		bend(material, this.uniforms, true);
		const depth = new THREE.MeshDepthMaterial({ depthPacking: THREE.RGBADepthPacking, side: THREE.DoubleSide });
		bend(depth, this.uniforms, false);
		this.mesh = new THREE.Mesh(geometry, material);
		this.mesh.customDepthMaterial = depth;
		this.mesh.castShadow = this.mesh.receiveShadow = true;
		this.mesh.userData['sheet'] = this;
		const one = (value: number): Spring => ({ at: value, speed: 0, goal: value });
		this.springs = Object.fromEntries(
			KEYS.map((key) => [key, one(key === 'size' || key === 'light' || key === 'contrast' || key === 'dim' ? 1 : 0)])
		) as Record<Key, Spring>;
	}

	go(pose: Partial<Record<Key, number>> & Partial<Pose>, feel = CALM, wait = 0, landed?: () => void): void {
		for (const key of KEYS) {
			const value = pose[key];
			if (value !== undefined) this.springs[key].goal = value;
		}
		this.feel = feel;
		this.wait = wait;
		this.landed = landed;
	}

	/** The visitor is scrolling fast: it goes where it is going without waiting, and briskly. */
	hurry(): void {
		this.feel = QUICK;
		this.wait = Math.min(this.wait, 0.04);
	}

	jump(): void {
		this.wait = 0;
		for (const key of KEYS) Object.assign(this.springs[key], { at: this.springs[key].goal, speed: 0 });
		this.landed?.();
		this.landed = undefined;
	}

	/** True while it moves. */
	step(seconds: number): boolean {
		if (this.wait > 0) {
			this.wait -= seconds;
			return true;
		}
		const steps = Math.max(1, Math.ceil(seconds * 120));
		const dt = seconds / steps;
		const { stiffness, damping } = this.feel;
		let moving = false;
		for (const key of KEYS) {
			const spring = this.springs[key];
			for (let i = 0; i < steps; i++) {
				spring.speed +=
					((spring.goal - spring.at) * stiffness - spring.speed * 2 * Math.sqrt(stiffness) * damping) * dt;
				spring.at += spring.speed * dt;
			}
			if (Math.abs(spring.goal - spring.at) < 0.0004 && Math.abs(spring.speed) < 0.002) {
				spring.at = spring.goal;
				spring.speed = 0;
			} else moving = true;
		}
		if (this.landed && this.away() < 0.08) {
			this.landed();
			this.landed = undefined;
		}
		return moving;
	}

	private away(): number {
		const { x, y } = this.springs;
		return Math.hypot(x.goal - x.at, y.goal - y.at);
	}

	place(): void {
		const { x, y, z, turn, size, bow, curl, light, contrast, dim } = this.springs;
		// What flies is carried in an arc and bends with the air.
		const pace = Math.hypot(x.speed, y.speed);
		const air = Math.min(1, pace / 10) * Math.min(1, this.away() / 0.7);
		this.carried += (air - this.carried) * 0.25;
		this.mesh.position.set(x.at, y.at, Math.max(0.004, z.at) + this.carried * (0.75 + this.over * 0.13));
		this.mesh.rotation.z = turn.at;
		this.mesh.scale.setScalar(size.at);
		this.uniforms.uBow.value = Math.max(0, bow.at) + this.carried * 0.17;
		this.uniforms.uCurl.value = Math.max(0, curl.at) + this.carried * 0.12;
		this.uniforms.uLight.value = light.at;
		this.uniforms.uContrast.value = contrast.at;
		this.uniforms.uDim.value = dim.at;
	}
}

export const sheetGeometry = (): THREE.PlaneGeometry => new THREE.PlaneGeometry(RATIO, 1, 18, 24);
