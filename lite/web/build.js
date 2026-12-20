#!/usr/bin/env node
/* Builds assets/lite for the Android 4.4 edition.
 *
 * The 4.4 WebView is Chrome 30–33: ES5 only, no Promise, no CSS variables.
 * So: engine + reader + lite UI go through Babel (target chrome 30), core-js adds
 * the missing built-ins, and every output file is parsed as ES5 to be sure.
 * The engine (app/build/engine, from tools/fetch-engine.sh) and the reader
 * (app/src/main/assets/siddur) are shared with the main app, not copied in git.
 */
'use strict';
const fs = require('fs');
const path = require('path');
const babel = require('@babel/core');
const acorn = require('acorn');

const ROOT = path.resolve(__dirname, '../..');
const ENGINE = path.join(ROOT, 'app/build/engine/siddur');
const MAIN = path.join(ROOT, 'app/src/main/assets/siddur');
const SRC = path.join(__dirname, 'src');
const OUT = path.join(__dirname, '../build/web/lite');

// Static fonts only: the old WebView ignores variable-font weight ranges.
const FONTS = ['Frank Ruehl CLM', 'David Libre', 'Keter YG', 'Shofar', 'Alef', 'Simple CLM', 'Stam Ashkenaz CLM'];

function mkdirp(p) { fs.mkdirSync(p, { recursive: true }); }
function write(rel, text) { const f = path.join(OUT, rel); mkdirp(path.dirname(f)); fs.writeFileSync(f, text); return f; }
function read(f) { return fs.readFileSync(f, 'utf8'); }

const babelOpts = {
  babelrc: false, configFile: false, sourceType: 'script', compact: true, comments: false,
  presets: [['@babel/preset-env', { targets: 'chrome 30', modules: false, bugfixes: true }]],
};
function es5(code, name) {
  const out = babel.transformSync(code, Object.assign({ filename: name }, babelOpts)).code;
  if (/regeneratorRuntime/.test(out)) throw new Error(name + ' needs regenerator-runtime');
  return out;
}
function checkEs5(file) {
  try { acorn.parse(read(file), { ecmaVersion: 5, sourceType: 'script' }); } catch (e) {
    throw new Error('not ES5: ' + path.relative(OUT, file) + ': ' + e.message);
  }
}
function walk(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap(d =>
    d.isDirectory() ? walk(path.join(dir, d.name)) : [path.join(dir, d.name)]);
}

if (!fs.existsSync(path.join(ENGINE, 'js/services.js'))) {
  console.error('engine missing: run tools/fetch-engine.sh'); process.exit(1);
}
fs.rmSync(OUT, { recursive: true, force: true });
mkdirp(OUT);
const written = [];

// 1. polyfills: core-js (ES5 already) + our DOM shims
written.push(write('js/polyfill.js',
  read(require.resolve('core-js-bundle/minified.js')).replace(/\/\/# sourceMappingURL=.*$/m, '') + '\n' +
  es5(read(path.join(SRC, 'shim.js')), 'shim.js')));

// 2. CSS: reader.css + lite.css become one template; shim.js fills in the var(--x)
//    values at run time (the old WebView has no CSS variables). Logical properties
//    become their RTL physical ones.
const css = (read(path.join(MAIN, 'reader.css')) + '\n' + read(path.join(SRC, 'lite.css')))
  .replace(/border-inline-start/g, 'border-right')
  .replace(/border-inline-end/g, 'border-left');
written.push(write('js/css.js', 'window.SIDURI_CSS=' + JSON.stringify(css) + ';\n'));

// 3. engine, reader and UI, transpiled
// hebcal: the engine ships the minified bundle; Babel mis-scopes a variable in it, so the
// same version's readable bundle from npm is transpiled instead (the versions must match).
const hebcalNpm = path.join(__dirname, 'node_modules/@hebcal/core/dist/bundle.js');
const ver = f => (/@hebcal\/core v([\d.]+)/.exec(read(f)) || [])[1];
if (ver(hebcalNpm) !== ver(path.join(ENGINE, 'vendor/hebcal.js'))) {
  throw new Error('hebcal version mismatch: npm ' + ver(hebcalNpm) + ', engine ' + ver(path.join(ENGINE, 'vendor/hebcal.js')) +
    ' (update @hebcal/core in lite/web/package.json)');
}
const scripts = [
  [hebcalNpm, 'vendor/hebcal.js'],
  ...['data-loader', 'calendar', 'assembler', 'render', 'services', 'extras']
    .map(n => [path.join(ENGINE, 'js', n + '.js'), 'js/' + n + '.js']),
  [path.join(MAIN, 'divine-name.js'), 'divine-name.js'],
  [path.join(MAIN, 'reader.js'), 'reader.js'],
  [path.join(SRC, 'app.js'), 'app.js'],
];
for (const [from, to] of scripts) written.push(write(to, es5(read(from), path.basename(from))));

// 4. data: catalog + chunks are generated ES5; copied as they are and checked below
for (const f of walk(path.join(ENGINE, 'data'))) {
  const rel = path.join('data', path.relative(path.join(ENGINE, 'data'), f));
  mkdirp(path.dirname(path.join(OUT, rel)));
  fs.copyFileSync(f, path.join(OUT, rel));
  if (f.endsWith('.js')) written.push(path.join(OUT, rel));
}

// 5. Tehillim (public domain, see app/src/main/assets/tehillim/SOURCE.txt) as a script
const teh = path.join(ROOT, 'app/src/main/assets/tehillim/tehillim.json');
written.push(write('tehillim.js', 'window.TEHILLIM=' + JSON.stringify(JSON.parse(read(teh))) + ';\n'));

// 6. fonts
const fontsCss = read(path.join(MAIN, 'fonts.css')).split('\n')
  .filter(l => FONTS.some(f => l.includes('"' + f + '"')));
write('fonts.css', fontsCss.join('\n') + '\n');
mkdirp(path.join(OUT, 'fonts'));
for (const l of fontsCss) {
  const m = /url\(fonts\/([^)]+)\)/.exec(l);
  fs.copyFileSync(path.join(MAIN, 'fonts', m[1]), path.join(OUT, 'fonts', m[1]));
}
for (const lic of ['OFL.txt', 'CULMUS-LICENSE.txt', 'CULMUS-GNU-GPL.txt']) {
  fs.copyFileSync(path.join(MAIN, 'fonts', lic), path.join(OUT, 'fonts', lic));
}

// 7. page
fs.copyFileSync(path.join(SRC, 'index.html'), path.join(OUT, 'index.html'));

written.forEach(checkEs5);
console.log('lite web: ' + written.length + ' scripts checked as ES5 -> ' + path.relative(ROOT, OUT));
