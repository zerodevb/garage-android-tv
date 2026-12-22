'use strict';
// Takes the icons, weather icons and brand table from icons.js.
// Writes build/gen/drawable/ic_*.xml (vector drawables) and build/assets/brands.json.
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, 'icons.js'), 'utf8');
const grab = (name, open, close) => {
  const at = src.indexOf('var ' + name + ' = ' + open), end = src.indexOf('\n  ' + close + ';', at);
  if (at < 0 || end < 0) throw new Error('icons.js: ' + name + ' not found');
  return new Function('return ' + src.slice(src.indexOf(open, at), end) + '\n' + close)();
};
const attr = (tag, k, d) => { const m = tag.match(new RegExp('\\b' + k + '="([^"]*)"')); return m ? m[1] : d; };
const toPath = tag => {
  const n = k => Number(attr(tag, k, 0));
  if (tag.startsWith('<path')) return attr(tag, 'd');
  if (tag.startsWith('<circle')) { const r = n('r'); return `M${n('cx') - r},${n('cy')}a${r},${r} 0 1,0 ${2 * r},0a${r},${r} 0 1,0 ${-2 * r},0z`; }
  const [x, y, w, h, r] = ['x', 'y', 'width', 'height', 'rx'].map(n);
  return `M${x + r},${y}h${w - 2 * r}a${r},${r} 0 0,1 ${r},${r}v${h - 2 * r}a${r},${r} 0 0,1 ${-r},${r}h${2 * r - w}a${r},${r} 0 0,1 ${-r},${-r}v${2 * r - h}a${r},${r} 0 0,1 ${r},${-r}z`;
};
const out = path.join(__dirname, 'build/gen/drawable'), assets = path.join(__dirname, 'build/assets');
fs.mkdirSync(out, {recursive: true}); fs.mkdirSync(assets, {recursive: true});
const write = (name, svg) => {
  const paths = svg.match(/<(path|circle|rect)\b[^>]*>/g).map(t => `<path android:pathData="${toPath(t)}" android:strokeColor="#fff" android:strokeWidth="${attr(t, 'stroke-width', '1.75')}" android:strokeLineCap="round" android:strokeLineJoin="round"/>`);
  fs.writeFileSync(path.join(out, `ic_${name}.xml`), `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="48dp" android:height="48dp" android:viewportWidth="24" android:viewportHeight="24">${paths.join('')}</vector>`);
};
const icons = grab('ICONS', '{', '}'), wx = grab('WX', '{', '}');
for (const k in icons) write(k, icons[k]);
for (const k in wx) write('wx_' + k, wx[k]);
fs.writeFileSync(path.join(assets, 'brands.json'), JSON.stringify(grab('BRANDS', '[', ']').map(b => [b[0].source, b[1], b[2]])));
