/* Chess Arena piece set: original artwork. Plain shapes with one outline around the whole piece and one soft shade.
   viewBox 0 0 100 100. The colours come from --w1.. and --b1.. in style.css.
   The outline is the same shapes again, underneath and a little fatter, so lines never cross the inside of a piece. */
(function () {
  'use strict';
  const FOOT = '<path d="M25 76 H75 C78.5 76 81 78.5 81 82 V86 C81 88.2 79.2 90 77 90 H23 C20.8 90 19 88.2 19 86 V82 C19 78.5 21.5 76 25 76 Z"/>';
  const FOOT_SHADE = '<path d="M71 76 H75 C78.5 76 81 78.5 81 82 V86 C81 88.2 79.2 90 77 90 H67 C70 86 71.5 81 71 76 Z"/>';

  const SHAPES = {
    p: '<circle cx="50" cy="29" r="13.5"/><path d="M36.5 43 H63.5 C66.2 43 67.4 46.2 65.4 48 L60 52.5 H40 L34.6 48 C32.6 46.2 33.8 43 36.5 43 Z"/>' +
       '<path d="M43 40 H57 C57.5 55 63 63 70.5 69.5 C76 74.3 78.5 79.5 78.5 86 C78.5 88.3 76.8 90 74.5 90 H25.5 C23.2 90 21.5 88.3 21.5 86 C21.5 79.5 24 74.3 29.5 69.5 C37 63 42.5 55 43 40 Z"/>',
    r: '<path d="M28 13 H36.5 C37.6 13 38.5 13.9 38.5 15 V21 H44.5 V15 C44.5 13.9 45.4 13 46.5 13 H53.5 C54.6 13 55.5 13.9 55.5 15 V21 H61.5 V15 C61.5 13.9 62.4 13 63.5 13 H72 C73.7 13 75 14.3 75 16 V31 C75 34 73.8 36.6 71.5 38.5 L66.5 42.5 H33.5 L28.5 38.5 C26.2 36.6 25 34 25 31 V16 C25 14.3 26.3 13 28 13 Z"/>' +
       '<path d="M34 40 H66 C66 55 68 66 73 78 H27 C32 66 34 55 34 40 Z"/>' + FOOT,
    n: '<path d="M27 78 C27 66 37 61 44 52 C38 53.5 34.5 56 31 60 C28.6 62.8 25.4 63.4 22.3 61.6 L18 59 C14 56.6 13 52 15.2 48 L27 27.5 C30 21.5 34.6 17 40.5 14.6 L43.2 7.6 C44 5.6 46.6 5.2 48 6.8 L53.6 13.2 C71.5 17 80.5 35 78 57 C77.2 64.5 75.5 71.5 73.5 78 Z"/>' + FOOT,
    b: '<circle cx="50" cy="13.5" r="6.5"/>' +
       '<path d="M50 17 C38.5 25 30 37.5 30 49.5 C30 56 32.6 61 37.5 64.5 C36.4 69.5 33.5 74 28.5 78 H71.5 C66.5 74 63.6 69.5 62.5 64.5 C67.4 61 70 56 70 49.5 C70 37.5 61.5 25 50 17 Z"/>' + FOOT,
    q: '<circle cx="14.5" cy="29.5" r="6"/><circle cx="31.5" cy="17.5" r="6"/><circle cx="50" cy="13" r="6"/><circle cx="68.5" cy="17.5" r="6"/><circle cx="85.5" cy="29.5" r="6"/>' +
       '<path d="M28.5 78 C27.5 62 22 44 14.5 31 C21 37.5 27.5 43.5 33 48.5 C33.6 38 33 28 31.5 18 C36.5 27 41 36 44.5 45 C47 35 49 24 50 13 C51 24 53 35 55.5 45 C59 36 63.5 27 68.5 18 C67 28 66.4 38 67 48.5 C72.5 43.5 79 37.5 85.5 31 C78 44 72.5 62 71.5 78 Z"/>' + FOOT,
    k: '<path d="M48 5.5 H52 C53.4 5.5 54.5 6.6 54.5 8 V11.5 H59 C60.4 11.5 61.5 12.6 61.5 14 V17 C61.5 18.4 60.4 19.5 59 19.5 H54.5 V40 H45.5 V19.5 H41 C39.6 19.5 38.5 18.4 38.5 17 V14 C38.5 12.6 39.6 11.5 41 11.5 H45.5 V8 C45.5 6.6 46.6 5.5 48 5.5 Z"/>' +
       '<path d="M50 38 C46.5 30.5 39.5 26.5 31.5 26.5 C20 26.5 12.5 34 12.5 44 C12.5 57 26.5 64 28.5 78 H71.5 C73.5 64 87.5 57 87.5 44 C87.5 34 80 26.5 68.5 26.5 C60.5 26.5 53.5 30.5 50 38 Z"/>' + FOOT,
  };

  // the side away from the light. Its right edge follows the shape above it
  const SHADE = {
    p: '<path d="M56 16.9 A13.5 13.5 0 0 1 57.5 40.2 C61.5 32 61 23.5 56 16.9 Z"/><path d="M41.6 47.5 H65.8 L60 52.5 H57.7 C59.9 60.3 64.5 64.3 70.5 69.5 C76 74.3 78.5 79.5 78.5 86 C78.5 88.3 76.8 90 74.5 90 H66.5 C68.5 76 55 66 50.5 52.5 C48.5 50.5 45.5 48.6 41.6 47.5 Z"/>',
    r: '<path d="M68 13 H72 C73.7 13 75 14.3 75 16 V31 C75 34 73.8 36.6 71.5 38.5 L66.5 42.5 H61 C66 39 68 35 68 30 Z"/><path d="M34 42.5 H66.05 C66.4 55.9 68.4 67 72.2 76 H61.5 C59 66 58 57 57.8 48 C50 47.6 42 46 34 42.5 Z"/>' + FOOT_SHADE,
    n: '<path d="M53.6 13.2 C71.5 17 80.5 35 78 57 C77.3 63.8 75.8 70 74.1 76 H60.5 C71.5 57 71 29 53.6 13.2 Z"/>' + FOOT_SHADE,
    b: '<path d="M50 17 C61.5 25 70 37.5 70 49.5 C70 56 67.4 61 62.5 64.5 C63.4 68.9 65.8 72.7 69.3 76 H58 C54.5 71.5 53.2 67.5 53.4 63.4 C61.5 57 62.5 38 50 17 Z"/>' + FOOT_SHADE,
    q: '<path d="M85.5 31 C78 44 72.6 61 71.6 76 H60.5 C63.5 66 65.5 57 67 48.5 C72.5 43.5 79 37.5 85.5 31 Z"/>' + FOOT_SHADE,
    k: '<path d="M72.5 26.8 C81.9 28.2 87.5 35 87.5 44 C87.5 56.4 74.8 63.3 71.8 76 H61 C63 62 77.5 57 77.5 42 C77.5 36 75.8 31 72.5 26.8 Z"/>' + FOOT_SHADE,
  };

  // the few lines a piece cannot do without: the knight's eye, the bishop's cut, where the king's arches meet, the edge of the foot
  const EDGE = '<path class="d" d="M27 76 H73"/>';
  const DETAIL = {
    p: '', r: EDGE, q: EDGE,
    k: '<path class="d" d="M50 41 V57"/>' + EDGE,
    n: '<circle class="e" cx="39" cy="31" r="3.8"/>' + EDGE,
    b: '<path class="d cut" d="M58.5 31 L50.5 45.5"/>' + EDGE,
  };

  function pieceSVG(code) {
    const c = code[0], t = code[1];
    return `<svg viewBox="0 0 100 100" class="pc ${c === 'w' ? 'pw' : 'pb'}" aria-hidden="true">` +
      `<g class="ol">${SHAPES[t]}</g><g class="body">${SHAPES[t]}</g><g class="shade">${SHADE[t]}</g>${DETAIL[t]}</svg>`;
  }

  /** single-colour silhouette (uses currentColor) for icons and decoration */
  function glyph(t, cls) {
    return `<svg viewBox="0 0 100 100" class="glyph ${cls || ''}" aria-hidden="true"><g fill="currentColor">${SHAPES[t]}</g></svg>`;
  }

  /** the same look as in style.css, for pictures made outside the page. v(name) reads a colour variable */
  const css = (c, v) => `.ol{fill:${v(`--${c}s`)};stroke:${v(`--${c}s`)};stroke-width:6;stroke-linejoin:round}.body{fill:${v(`--${c}1`)}}.shade{fill:${v(`--${c}2`)}}.d{fill:none;stroke:${v(`--${c}s`)};stroke-width:3;stroke-linecap:round}.cut{stroke-width:4.4}.e{fill:${v(`--${c}e`)}}`;

  const NAMES = { p: 'Pawn', n: 'Knight', b: 'Bishop', r: 'Rook', q: 'Queen', k: 'King' };
  window.Pieces = { svg: pieceSVG, glyph, css, NAMES };
})();
