// Play Store phone screenshots: each one on a 1080 x 2160 canvas (Play wants the long side at most twice the short one),
// with a short caption. Usage: node store-shots.mjs [folder with screenshots]   (default: docs/screenshots)
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { createRequire } from 'node:module';
const { chromium } = createRequire(new URL('../../site/package.json', import.meta.url))('@playwright/test');

const REPO = fileURLToPath(new URL('../..', import.meta.url));
const SRC = process.argv[2] ?? `${REPO}/docs/screenshots`;
const OUT = `${REPO}/docs/store/screenshots`;
fs.mkdirSync(OUT, { recursive: true });
const font = fs.readFileSync(`${REPO}/site/node_modules/@fontsource-variable/roboto-flex/files/roboto-flex-latin-wdth-normal.woff2`).toString('base64');

const shots = [
	['table', 'Every page you photograph,\non one table'],
	['gather', 'Pick sheets in order:\nthey become a PDF'],
	['crop', 'Crop and straighten.\nThe original stays'],
	['paper', 'Clean, white paper\nfrom a photograph'],
	['draw', 'Pen, highlighter\nand redaction'],
	['document', 'A document is a list,\nnot a copy'],
	['storage', 'See what takes space,\nand free it']
];

const find = (name) => fs.readdirSync(SRC).find((f) => path.parse(f).name === name);
const b = await chromium.launch({});
const p = await b.newPage({ viewport: { width: 1080, height: 2160 } });
for (const [i, [name, caption]] of shots.entries()) {
	const file = find(name);
	if (!file) {
		console.log('manca', name);
		continue;
	}
	const type = path.extname(file).slice(1).replace('jpg', 'jpeg');
	const data = fs.readFileSync(path.join(SRC, file)).toString('base64');
	await p.setContent(`<style>
@font-face{font-family:Flex;src:url(data:font/woff2;base64,${font}) format('woff2');font-weight:100 1000;font-stretch:25% 151%}
*{margin:0;box-sizing:border-box}
body{width:1080px;height:2160px;overflow:hidden;background:radial-gradient(120% 80% at 50% 0%,#24304a 0%,#151a24 60%,#0f1218 100%);display:flex;flex-direction:column;align-items:center}
h1{margin:120px 80px 0;height:250px;color:#e2e2e9;font:460 76px/1.08 Flex;font-stretch:116%;letter-spacing:-.025em;text-align:center;white-space:pre-line}
img{margin-top:40px;height:1640px;border-radius:44px;box-shadow:0 40px 90px rgba(0,0,0,.55),0 0 0 2px rgba(173,198,255,.14)}
</style><h1>${caption}</h1><img src="data:image/${type};base64,${data}">`);
	await p.waitForTimeout(150);
	const out = `${OUT}/${String(i + 1).padStart(2, '0')}-${name}.png`;
	await p.screenshot({ path: out, clip: { x: 0, y: 0, width: 1080, height: 2160 } });
	console.log(path.basename(out), Math.round(fs.statSync(out).size / 1024), 'kB');
}
await b.close();
