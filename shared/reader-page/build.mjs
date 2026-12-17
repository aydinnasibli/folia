// Builds the book page (src/) into one HTML file, ../assets/reader/page.html,
// which both apps ship: iOS copies shared/assets into its bundle, Android uses
// it as an assets folder. Run `npm run build` here after changing src/; the
// built file is committed so the apps build without Node.

import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

const HERE = dirname(fileURLToPath(import.meta.url));
const SRC = join(HERE, 'src');
const OUT = join(HERE, '../assets/reader/page.html');

const out = await build({
  entryPoints: [join(SRC, 'main.ts')],
  bundle: true,
  write: false,
  format: 'iife',
  minify: true,
  target: ['chrome80', 'safari15'],
  logLevel: 'warning',
});
const js = out.outputFiles[0].text.replace(/<\/script/gi, '<\\/script');
const css = readFileSync(join(SRC, 'base.css'), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '').replace(/\s*\n\s*/g, '');
const html =
  '<!doctype html><html><head><meta charset="utf-8">' +
  '<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no,viewport-fit=cover">' +
  `<style>${css}</style><style id="fonts"></style><style id="book"></style><style id="marks"></style></head>` +
  `<body><div id="viewport"></div><div id="scroll"></div><script>${js}</script></body></html>`;
writeFileSync(OUT, html);
console.log(`shared/assets/reader/page.html: ${(html.length / 1024).toFixed(1)} KB`);
