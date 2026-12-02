// Play Store art for PixelPaper: the 512 px icon and the 1024 x 500 feature graphic.
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
const { chromium } = createRequire(new URL('../../site/package.json', import.meta.url))('@playwright/test');

const REPO = fileURLToPath(new URL('../..', import.meta.url));
const OUT = `${REPO}/docs/store`;
fs.mkdirSync(OUT, { recursive: true });
const font = fs.readFileSync(`${REPO}/site/node_modules/@fontsource-variable/roboto-flex/files/roboto-flex-latin-wdth-normal.woff2`).toString('base64');
const sheet = (n) => `data:image/jpeg;base64,${fs.readFileSync(`${REPO}/site/public/sheets/${String(n).padStart(2, '0')}.jpg`).toString('base64')}`;

// The mark, as in the app's adaptive icon: Play rounds the corners itself, so the square is full.
const mark = (size) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="${size}" height="${size}">
<rect width="108" height="108" fill="#adc6ff"/>
<rect x="31" y="32" width="28" height="40" rx="3" fill="#102f60"/>
<rect x="62" y="52" width="10" height="10" rx="1.5" fill="#102f60"/>
<rect x="74" y="65" width="7" height="7" rx="1" fill="#102f60"/></svg>`;

const style = `@font-face{font-family:Flex;src:url(data:font/woff2;base64,${font}) format('woff2');font-weight:100 1000;font-stretch:25% 151%}
*{margin:0;box-sizing:border-box}body{background:#111318}`;

const b = await chromium.launch({});
const p = await b.newPage({ viewport: { width: 512, height: 512 } });
await p.setContent(`<style>${style}</style>${mark(512)}`);
await p.screenshot({ path: `${OUT}/icon-512.png`, clip: { x: 0, y: 0, width: 512, height: 512 }, omitBackground: false });

await p.setViewportSize({ width: 1024, height: 500 });
await p.setContent(`<style>${style}
.g{position:relative;width:1024px;height:500px;overflow:hidden;background:radial-gradient(120% 140% at 78% 40%,#24304a 0%,#151a24 55%,#0f1218 100%)}
.t{position:absolute;left:64px;top:0;bottom:0;display:flex;flex-direction:column;justify-content:center;gap:22px;width:470px}
.n{display:flex;align-items:center;gap:16px;color:#e2e2e9;font:600 30px/1 Flex;font-stretch:108%}
.n svg{border-radius:14px}
h1{color:#e2e2e9;font:460 46px/1.06 Flex;font-stretch:116%;letter-spacing:-.028em}
p{color:#c4c6d0;font:400 21px/1.4 Flex}
.s{position:absolute;width:210px;aspect-ratio:3/4;background-size:cover;box-shadow:0 18px 40px rgba(0,0,0,.55),0 2px 6px rgba(0,0,0,.4);border-radius:2px}
.band{position:absolute;left:0;right:0;top:58%;height:13%;background:#2b4678;display:grid;place-items:center}
.band i{font:500 17px/1 Flex;font-style:normal;color:#2a2a2e;background:#efe8d6;padding:6px 16px}
</style>
<div class="g">
 <div class="s" style="left:600px;top:70px;transform:rotate(-7deg);background-image:url(${sheet(6)})"></div>
 <div class="s" style="left:800px;top:40px;transform:rotate(6deg);background-image:url(${sheet(9)})"></div>
 <div class="s" style="left:690px;top:150px;transform:rotate(-1.5deg);width:240px;background-image:url(${sheet(1)})"><div class="band"><i>Ms. 12</i></div></div>
 <div class="t">
  <div class="n">${mark(56).replace('<rect width="108" height="108" fill="#adc6ff"/>', '<rect width="108" height="108" rx="26" fill="#adc6ff"/>')}PixelPaper</div>
  <h1>Every page you photograph,<br>on one table.</h1>
  <p>Gather pages into a PDF. Originals are never written over.</p>
 </div>
</div>`);
await p.waitForTimeout(300);
await p.screenshot({ path: `${OUT}/feature-1024x500.png`, clip: { x: 0, y: 0, width: 1024, height: 500 } });
await b.close();
for (const f of ['icon-512.png', 'feature-1024x500.png']) console.log(f, fs.statSync(`${OUT}/${f}`).size, 'byte');
