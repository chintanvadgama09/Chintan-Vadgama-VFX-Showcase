/* Copies Beam's page into this app, from ../../EXP/Beam.
   Only the files on this list: the private folder with the relay login can never end up in an installer. */
'use strict';
const fs = require('fs'), path = require('path');
const FILES = ['index.html', 'style.css', 'social.js', 'msgs.js', 'gif.js', 'timer.js', 'link.js', 'voice.js', 'sound.js', 'party.js', 'snap.js', 'zoom.js', 'levels.js', 'screens.js', 'app.js', 'worklets/beam-audio.js',
  'vendor/peerjs.min.js', 'vendor/qrcode.js', 'vendor/noise/LICENSE', 'vendor/noise/gtcrn.js', 'vendor/noise/gtcrn.wasm', 'vendor/noise/rnnoise.js', 'vendor/noise/rnnoise.wasm', 'vendor/noise/rnnoise_simd.wasm'];
/** inject: tags to add before app.js, base: where the app's own files are served */
module.exports = function sync(src, out, inject) {
  for (const f of FILES) {
    const to = path.join(out, f);
    fs.mkdirSync(path.dirname(to), { recursive: true });
    fs.copyFileSync(path.join(src, f), to);
  }
  const p = path.join(out, 'index.html');
  let s = fs.readFileSync(p, 'utf8').replace(/\r\n/g, '\n');
  s = s.replace(/^.*fonts\.(googleapis|gstatic)\.com.*\n/gm, '').replace(/(\.(?:css|js))\?v=\d+/g, '$1'); // the font comes with the app
  const css = '<link rel="stylesheet" href="style.css">', js = '<script src="app.js"></script>';
  if (!s.includes(css) || !s.includes(js)) throw new Error('index.html changed: update sync-web.js');
  s = s.replace(css, css + '\n  ' + inject.css.map(f => `<link rel="stylesheet" href="${f}">`).join('\n  '));
  s = s.replace(js, inject.js.map(f => `<script src="${f}"></script>`).join('\n') + '\n' + js);
  fs.writeFileSync(p, s);
  return FILES.length;
};
if (require.main === module) {
  const here = path.join(__dirname, '..');
  const n = module.exports(path.join(here, '..', '..', 'EXP', 'Beam'), path.join(here, 'web'), { css: ['_app/fonts.css', '_app/native.css'], js: ['_app/native.js'] });
  console.log(`Beam's page copied (${n} files)`);
}
