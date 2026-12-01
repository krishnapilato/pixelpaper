import { defineConfig } from 'astro/config';

// SITE_BASE is the folder the site lives in, such as /pixelpaper on GitHub Pages.
export default defineConfig({
	site: 'https://krishnapilato.github.io',
	base: process.env.SITE_BASE ?? '/',
	trailingSlash: 'ignore',
	devToolbar: { enabled: false },
	// Nothing inline: the content security policy refuses it.
	build: { format: 'directory', inlineStylesheets: 'never' },
	// Three.js is one chunk; the real limits are in .size-limit.json.
	vite: { build: { assetsInlineLimit: 0, chunkSizeWarningLimit: 700 } }
});
