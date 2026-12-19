/* Flat geometric chess pieces (viewBox 0 0 100 100). Original artwork.
   Solid fills, one outline weight, flat ground shadow — no gradients or gloss. */
(function () {
  'use strict';
  const BASE = '<rect x="21" y="79" width="58" height="11" rx="5.5"/>';
  const ROYAL_BODY = '<path d="M36 80 Q40 64 40 53 H60 Q60 64 64 80 Z"/>';
  const BAND = '<rect x="29" y="45" width="42" height="9.5" rx="4.75"/>';

  const SHAPES = {
    p: '<path d="M35 80 Q37 62 44 53 H56 Q63 62 65 80 Z"/>' +
       '<rect x="36" y="45" width="28" height="9" rx="4.5"/>' +
       '<circle cx="50" cy="30" r="14"/>' + BASE,
    r: '<path d="M34 80 L37 47 H63 L66 80 Z"/>' +
       '<path d="M30 42 V19 h9.5 v8 h6.5 v-8 h8 v8 h6.5 v-8 h9.5 V42 Z"/>' +
       '<rect x="28" y="40" width="44" height="9" rx="3"/>' + BASE,
    n: '<path d="M35 80 C32 67 35 57 44 50 L31 55.5 C24.5 58 18.5 53.5 20.5 47 L36 24 C40 18 46 14 54 13 L58.5 4.5 L64.5 14 C75.5 20.5 80.5 34 79 50 C78 63 74.5 72 72.5 80 Z"/>' + BASE,
    b: '<path d="M38 80 Q42 67 45 60 H55 Q58 67 62 80 Z"/>' +
       '<path d="M50 17 C38 26 33.5 38 38 47.5 Q40.5 53 50 53 Q59.5 53 62 47.5 C66.5 38 62 26 50 17 Z"/>' +
       '<circle cx="50" cy="12.5" r="5.5"/>' +
       '<rect x="35.5" y="52" width="29" height="9" rx="4.5"/>' + BASE,
    q: ROYAL_BODY +
       '<path d="M30 48 L23 21 L37 34 L41 14 L50 31 L59 14 L63 34 L77 21 L70 48 Z"/>' +
       '<circle cx="23" cy="20" r="5"/><circle cx="41" cy="13" r="5"/><circle cx="59" cy="13" r="5"/><circle cx="77" cy="20" r="5"/>' +
       BAND + BASE,
    k: ROYAL_BODY +
       '<rect x="45.5" y="4" width="9" height="30" rx="2.5"/><rect x="38" y="11" width="24" height="9" rx="2.5"/>' +
       '<path d="M31 48 C25.5 38 28 29.5 37 29.5 C44 29.5 48 34.5 50 38.5 C52 34.5 56 29.5 63 29.5 C72 29.5 74.5 38 69 48 Z"/>' +
       BAND + BASE,
  };

  // contrasting detail strokes (dark on white pieces, light on black pieces)
  const DETAIL = {
    p: '',
    r: '<path class="d" d="M38 62 h24"/>',
    n: '<circle class="e" cx="45" cy="29" r="3.6"/><path class="d" d="M64.5 22 C71.5 32 73.5 46 69.5 62"/>',
    b: '<path class="d" d="M56 27 L46.5 39"/>',
    q: '<path class="d" d="M42 65 h16"/>',
    k: '<path class="d" d="M42 65 h16"/>',
  };

  const SHADOW = '<ellipse class="sh" cx="50" cy="91.5" rx="31" ry="4.5"/>';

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
  window.Pieces = { svg: pieceSVG, glyph, NAMES };
})();
