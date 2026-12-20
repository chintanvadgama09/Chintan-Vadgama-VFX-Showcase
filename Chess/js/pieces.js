/* Chess Arena piece set — original artwork, classic Staunton proportions with soft shading.
   viewBox 0 0 100 100. Body uses gradients #pW / #pB defined in index.html. */
(function () {
  'use strict';
  const DOME = '<path d="M25 84 C25 77.5 29.5 73 36 73 H64 C70.5 73 75 77.5 75 84 Z"/>';
  const SLAB = '<rect x="20" y="82" width="60" height="10.5" rx="4.5"/>';
  const BASE = DOME + SLAB;
  const ROYAL_BODY = '<path d="M36 73 C39 62 41.5 55 40.5 48 H59.5 C58.5 55 61 62 64 73 Z"/><rect x="34" y="62" width="32" height="7.5" rx="3.75"/>';
  const BAND = '<rect x="29" y="43" width="42" height="8.5" rx="4.25"/>';

  const SHAPES = {
    p: '<path d="M39 46 C41 56 37 66 31 75 H69 C63 66 59 56 61 46 Z"/>' +
       '<path d="M28 84 C28 78 32 74 38 74 H62 C68 74 72 78 72 84 Z"/><rect x="23" y="82" width="54" height="10.5" rx="4.5"/>' +
       '<rect x="35.5" y="39.5" width="29" height="8.5" rx="4.25"/>' +
       '<circle cx="50" cy="26.5" r="14.5"/>',
    r: '<path d="M35 73 L37.5 43 H62.5 L65 73 Z"/>' +
       '<rect x="32" y="63" width="36" height="8" rx="3"/>' + BASE +
       '<path d="M27.5 16 H38 V23.5 H45 V16 H55 V23.5 H62 V16 H72.5 V36 C72.5 40.5 70 43.5 65.5 43.5 H34.5 C30 43.5 27.5 40.5 27.5 36 Z"/>',
    n: '<path d="M32 74 C30 64 33 56 41 50 L30 55.5 C23 58.5 17 53.5 19 47 L35 24 C39 18 45 14.5 52 13.5 L56 5 L62 13.5 C74 18.5 81 33 80 49 C79 60 76 67 73.5 74 Z"/>' + BASE,
    b: '<path d="M38 73 C40 66 43 62 44 58 H56 C57 62 60 66 62 73 Z"/>' + BASE +
       '<path d="M50 15 C37 23 32 35 36 44 C38.5 49.5 44 52 50 52 C56 52 61.5 49.5 64 44 C68 35 63 23 50 15 Z"/>' +
       '<rect x="35" y="50.5" width="30" height="8.5" rx="4.25"/>' +
       '<circle cx="50" cy="11" r="5.5"/>',
    q: ROYAL_BODY + BASE +
       '<path d="M29 46 L22 21 L35 33 L38 15 L46 31 L50 11 L54 31 L62 15 L65 33 L78 21 L71 46 Z"/>' +
       '<circle cx="22" cy="19.5" r="4.6"/><circle cx="38" cy="13" r="4.6"/><circle cx="50" cy="9" r="4.6"/><circle cx="62" cy="13" r="4.6"/><circle cx="78" cy="19.5" r="4.6"/>' +
       BAND,
    k: ROYAL_BODY + BASE +
       '<rect x="46" y="3" width="8" height="26" rx="2"/><rect x="39" y="9.5" width="22" height="8" rx="2"/>' +
       '<path d="M30 46 C24 36 27 26.5 36.5 26.5 C43.5 26.5 47.5 31.5 50 35.5 C52.5 31.5 56.5 26.5 63.5 26.5 C73 26.5 76 36 70 46 Z"/>' +
       BAND,
  };

  // outline details (.d), eyes (.e), and soft highlights (.hl fill, .hs stroke)
  const DETAIL = {
    p: '<ellipse class="hl" cx="44" cy="20.5" rx="5" ry="3.2" transform="rotate(-35 44 20.5)"/><path class="hs" d="M42 52 C42 58 40 64 37 69"/>',
    r: '<path class="d" d="M31 36.5 H69"/><path class="hs" d="M41 48 L40 60"/><path class="hs" d="M32 21 V32"/>',
    n: '<circle class="e" cx="44" cy="28" r="3.4"/><circle class="e" cx="24.5" cy="49" r="1.8"/>' +
       '<path class="d" d="M63 20 C71 30 73 45 69 61"/><path class="d" d="M42 50 C48 46 52 41 54 35"/>' +
       '<path class="hs" d="M33 33 L44 19"/>',
    b: '<path class="d" d="M57 25 L48 37"/><path class="hs" d="M41 41 C39 35 41 29 45 25"/><ellipse class="hl" cx="48" cy="9.5" rx="2" ry="1.5"/>',
    q: '<path class="hs" d="M44 54 L43 60"/><circle class="hl" cx="48.5" cy="7.6" r="1.5"/>',
    k: '<path class="hs" d="M44 54 L43 60"/><path class="hs" d="M35 31 C37 29.5 40 29.5 42 30.5"/>',
  };

  const SHADOW = '<ellipse class="sh" cx="50" cy="92.5" rx="31" ry="4"/>';

  function pieceSVG(code) {
    const c = code[0], t = code[1];
    return `<svg viewBox="0 0 100 100" class="pc ${c === 'w' ? 'pw' : 'pb'}" aria-hidden="true">${SHADOW}` +
      `<g class="body">${SHAPES[t]}</g>${DETAIL[t]}</svg>`;
  }

  /** single-colour silhouette (uses currentColor) for icons and decoration */
  function glyph(t, cls) {
    return `<svg viewBox="0 0 100 100" class="glyph ${cls || ''}" aria-hidden="true"><g fill="currentColor">${SHAPES[t]}</g></svg>`;
  }

  const NAMES = { p: 'Pawn', n: 'Knight', b: 'Bishop', r: 'Rook', q: 'Queen', k: 'King' };
  window.Pieces = { svg: pieceSVG, glyph, shape: (t) => SHAPES[t], NAMES };
})();
