/* The characters: chess pieces with faces. Used for the eight computer opponents and for player avatars.
   Everything is drawn here as SVG on the same 100 x 100 grid as pieces.js. */
(function () {
  'use strict';
  const INK = '#1C1A17';
  // the bodies of the characters. They have thicker heads than the pieces on the board (pieces.js), so a face fits on them
  const DOME = '<path d="M25 84 C25 77.5 29.5 73 36 73 H64 C70.5 73 75 77.5 75 84 Z"/>';
  const SLAB = '<rect x="20" y="82" width="60" height="10.5" rx="4.5"/>';
  const BASE = DOME + SLAB + '<rect x="38" y="70" width="24" height="6"/>';
  const ROYAL_BODY = '<path d="M36 73 C39 62 41.5 55 40.5 48 H59.5 C58.5 55 61 62 64 73 Z"/><rect x="34" y="62" width="32" height="7.5" rx="3.75"/>';
  const BAND = '<rect x="29" y="43" width="42" height="8.5" rx="4.25"/>';

  const BODY = {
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
  // what part of the piece to show, where the face sits, and where the head ends (for hats)
  const FACE = {
    p: { box: '18 3 64 64', x: 50, y: 27, gap: 6, r: 4.3, mouth: 8, top: 12, w: 14 },
    n: { box: '11 1 78 78', x: 45, y: 31, gap: 7, r: 5, mouth: 17, top: 14, w: 14, mx: -9 },
    b: { box: '18 4 64 64', x: 50, y: 33, gap: 6.4, r: 4.6, mouth: 9.5, top: 16, w: 9 },
    r: { box: '17 7 66 66', x: 50, y: 29.5, gap: 9.5, r: 5, mouth: 8.5, top: 16, w: 21 },
    q: { box: '13 0 74 74', x: 50, y: 34, gap: 8, r: 4.8, mouth: 8.5, top: 11, w: 16 },
    k: { box: '13 0 74 74', x: 50, y: 35.5, gap: 10.5, r: 5, mouth: 7, top: 26, w: 20 },
  };
  // name, body, shade, and the soft card colour behind it
  const COLORS = [
    ['Mint', '#58C08F', '#3C9F71', '#C8EBD5'], ['Butter', '#F4CB3B', '#D6A71C', '#F8E59A'], ['Lilac', '#9C8AF0', '#7A66D6', '#DAD3FA'],
    ['Sky', '#5CA8EF', '#3D86CC', '#CBE2F7'], ['Coral', '#FF7B4A', '#DE5A2A', '#FFD3BF'], ['Rose', '#F283A6', '#D25F85', '#FBD5E0'],
    ['Stone', '#98A1AD', '#77808C', '#DDE2E8'], ['Night', '#45403B', '#2C2825', '#D8D1C6'], ['Cream', '#F7F0E2', '#DCCFB6', '#E9E0CE'],
  ];
  // brow: tilt and lift, eye: how far open, look: where the pupils point, m: mouth
  const MOODS = {
    calm: { eye: 1, look: [0, 0], brow: null, m: 'smile' },
    happy: { eye: 1.05, look: [0, -0.5], brow: [0, -2.6], m: 'grin' },
    smug: { eye: 0.62, look: [1.2, 0.3], brow: [10, -0.6], m: 'smirk' },
    think: { eye: 0.9, look: [1.3, -1.5], brow: [-10, -1.4], m: 'flat' },
    shock: { eye: 1.28, look: [0, 0], brow: [-14, -3.4], m: 'oh' },
    sad: { eye: 0.85, look: [0, 1.1], brow: [-20, -1], m: 'frown' },
    angry: { eye: 0.78, look: [0, 0.4], brow: [20, 0.6], m: 'frown' },
    sleep: { eye: 0.08, look: [0, 0], brow: null, m: 'flat' },
  };
  const line = (d, w = 2.2, c = INK) => `<path d="${d}" fill="none" stroke="${c}" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round"/>`;
  const MOUTH = {
    smile: (x, y, s, c) => line(`M${x - 4 * s} ${y} Q${x} ${y + 4.4 * s} ${x + 4 * s} ${y}`, 2.2, c),
    grin: (x, y, s) => `<path d="M${x - 5 * s} ${y - 0.8} H${x + 5 * s} C${x + 4.6 * s} ${y + 6.4 * s} ${x - 4.6 * s} ${y + 6.4 * s} ${x - 5 * s} ${y - 0.8}Z" fill="${INK}"/><path d="M${x - 2.6 * s} ${y + 3.1 * s} Q${x} ${y + 1.6 * s} ${x + 2.6 * s} ${y + 3.1 * s} Q${x} ${y + 5.2 * s} ${x - 2.6 * s} ${y + 3.1 * s}Z" fill="#FF6B6B"/>`,
    smirk: (x, y, s, c) => line(`M${x - 3.4 * s} ${y + 1} Q${x + 1.5 * s} ${y + 3.2 * s} ${x + 4.6 * s} ${y - 1.4 * s}`, 2.2, c),
    flat: (x, y, s, c) => line(`M${x - 3 * s} ${y + 1} H${x + 3 * s}`, 2.2, c),
    oh: (x, y, s) => `<ellipse cx="${x}" cy="${y + 1.6}" rx="${2.7 * s}" ry="${3.7 * s}" fill="${INK}"/>`,
    frown: (x, y, s, c) => line(`M${x - 4 * s} ${y + 2.6} Q${x} ${y - 2.2 * s} ${x + 4 * s} ${y + 2.6}`, 2.2, c),
  };
  // things to wear; f = face position
  const WEAR = {
    none: () => '',
    shades: (f) => { const a = f.x - f.gap, b = f.x + f.gap, r = f.r; return `<g class="wear"><path d="M${a - r - 2.5} ${f.y - r} H${b + r + 2.5} V${f.y - r + 2.6} H${a - r - 2.5}Z" fill="${INK}"/>${[a, b].map((x) => `<path d="M${x - r - 1.5} ${f.y - r} H${x + r + 1.5} V${f.y + 1} Q${x + r + 1} ${f.y + r + 1.4} ${x} ${f.y + r + 1.4} Q${x - r - 1} ${f.y + r + 1.4} ${x - r - 1.5} ${f.y + 1}Z" fill="${INK}"/><path d="M${x - r + 1} ${f.y - r + 4.6} L${x - r + 4.2} ${f.y - r + 2.2}" stroke="#fff" stroke-width="1.5" stroke-linecap="round" opacity=".7"/>`).join('')}</g>`; },
    cap: (f) => { const t = f.top, w = f.w; return `<g class="wear"><path d="M${f.x - w} ${t + 8} C${f.x - w} ${t - 5} ${f.x + w} ${t - 5} ${f.x + w} ${t + 8}Z" fill="#E5383B" stroke="${INK}" stroke-width="2"/><path d="M${f.x} ${t - 1.6} V${t + 8}" stroke="${INK}" stroke-width="1.3" opacity=".5"/><path d="M${f.x - 2} ${t + 8} H${f.x + w + 9} C${f.x + w + 8} ${t + 3.5} ${f.x + w} ${t + 3.6} ${f.x + w - 3} ${t + 3.6}Z" fill="#C32A2D" stroke="${INK}" stroke-width="2" stroke-linejoin="round"/></g>`; },
    bow: (f) => { const x = f.x + f.w * 0.62, y = f.top + 3; return `<g class="wear" transform="rotate(16 ${x} ${y})"><path d="M${x} ${y} L${x - 9} ${y - 5.6} V${y + 5.6}Z M${x} ${y} L${x + 9} ${y - 5.6} V${y + 5.6}Z" fill="#F0548A" stroke="${INK}" stroke-width="1.9" stroke-linejoin="round"/><circle cx="${x}" cy="${y}" r="2.7" fill="#FF8BB4" stroke="${INK}" stroke-width="1.8"/></g>`; },
    specs: (f) => `<g class="wear" fill="none" stroke="${INK}" stroke-width="1.9"><circle cx="${f.x - f.gap}" cy="${f.y}" r="${f.r + 1.7}"/><circle cx="${f.x + f.gap}" cy="${f.y}" r="${f.r + 1.7}"/><path d="M${f.x - f.gap + f.r + 1.7} ${f.y} H${f.x + f.gap - f.r - 1.7}"/></g>`,
    monocle: (f) => { const x = f.x + f.gap; return `<g class="wear" fill="none" stroke="#C8901A" stroke-width="2"><circle cx="${x}" cy="${f.y}" r="${f.r + 2}"/><path d="M${x + 4} ${f.y + f.r + 1} Q${x + 8} ${f.y + 17} ${x + 4} ${f.y + 24}" stroke-width="1.4"/></g><path d="M${f.x - 8.5} ${f.y + f.mouth - 0.6} Q${f.x - 4} ${f.y + f.mouth - 4.4} ${f.x} ${f.y + f.mouth - 1.2} Q${f.x + 4} ${f.y + f.mouth - 4.4} ${f.x + 8.5} ${f.y + f.mouth - 0.6} Q${f.x + 4} ${f.y + f.mouth + 2} ${f.x} ${f.y + f.mouth + 0.3} Q${f.x - 4} ${f.y + f.mouth + 2} ${f.x - 8.5} ${f.y + f.mouth - 0.6}Z" fill="${INK}"/>`; },
    beanie: (f) => { const t = f.top, w = f.w; return `<g class="wear"><path d="M${f.x - w} ${t + 7} C${f.x - w} ${t - 5} ${f.x + w} ${t - 5} ${f.x + w} ${t + 7}Z" fill="#FF5A1F" stroke="${INK}" stroke-width="2"/><path d="M${f.x - 4.5} ${t - 2} Q${f.x - 5} ${t + 4} ${f.x - 4} ${t + 7} H${f.x + 4} Q${f.x + 5} ${t + 4} ${f.x + 4.5} ${t - 2}Z" fill="#F4CB3B"/><path d="M${f.x} ${t - 2.4} V${t - 5.4}" stroke="${INK}" stroke-width="2"/><g class="spin" style="transform-origin:${f.x}px ${t - 6}px"><ellipse cx="${f.x - 5.4}" cy="${t - 6}" rx="5.4" ry="1.9" fill="#5CA8EF" stroke="${INK}" stroke-width="1.4"/><ellipse cx="${f.x + 5.4}" cy="${t - 6}" rx="5.4" ry="1.9" fill="#5CA8EF" stroke="${INK}" stroke-width="1.4"/></g></g>`; },
    leaf: (f) => `<g class="wear"><path d="M50 14 Q50 6 47 3" fill="none" stroke="${INK}" stroke-width="2.2" stroke-linecap="round"/><path d="M50 11 C52 2 62 1 69 4 C66 12 57 16 50 11Z" fill="#7BC96F" stroke="${INK}" stroke-width="2" stroke-linejoin="round"/><path d="M53 10 L63 6.2" stroke="${INK}" stroke-width="1.2" opacity=".5"/></g>`,
    scarf: () => `<g class="wear"><path d="M29 63 Q52 71 77 62 L78 71 Q52 80 28 72Z" fill="#E5383B" stroke="${INK}" stroke-width="2.2" stroke-linejoin="round"/><path d="M34 71 L31 82 H41 L42 73Z" fill="#C32A2D" stroke="${INK}" stroke-width="2.2" stroke-linejoin="round"/></g>`,
    goggles: (f) => `<g class="wear"><path d="M${f.x - 14} ${f.y - 1} L${f.x + 34} ${f.y - 7}" stroke="${INK}" stroke-width="6.4"/><path d="M${f.x - 14} ${f.y - 1} L${f.x + 34} ${f.y - 7}" stroke="#E5383B" stroke-width="3.4"/>${[-1, 1].map((k) => `<circle cx="${f.x + k * f.gap}" cy="${f.y}" r="${f.r + 2.4}" fill="#FFE9A8" stroke="${INK}" stroke-width="2.2"/>`).join('')}</g>`,
    cracks: (f) => `${line('M66 18 L62 23 L65.5 26', 1.5)}${line('M33 41 L36.5 37 L34 34', 1.5)}<path d="M27.5 16.8 H38 V21 C36 23.6 34 20 32 22 C30 24 28.6 22 27.5 22.4Z" fill="#7BC96F" stroke="${INK}" stroke-width="1.6" stroke-linejoin="round"/>`,
    lashes: (f) => [-1, 1].map((k) => { const x = f.x + k * f.gap, r = f.r; return line(`M${x + k * r * 0.5} ${f.y - r * 0.95} l${k * 2.2} -2.8 M${x + k * r * 0.95} ${f.y - r * 0.4} l${k * 3.2} -1.7`, 1.5); }).join('') + `<circle cx="${f.x + f.gap + 4}" cy="${f.y + f.mouth - 1}" r="1" fill="${INK}"/>`,
    prof: (f) => { const t = f.top, x = f.x; return `${WEAR.specs(f)}<g class="wear" stroke="${INK}" stroke-linejoin="round"><path d="M${x - 11} ${t - 2} V${t + 6} Q${x} ${t + 10} ${x + 11} ${t + 6} V${t - 2}Z" fill="#35302B" stroke-width="2"/><path d="M${x - 20} ${t - 2} L${x} ${t - 8.5} L${x + 20} ${t - 2} L${x} ${t + 4.5}Z" fill="#4A443D" stroke-width="2"/><path d="M${x} ${t - 2} L${x + 15.5} ${t} V${t + 9}" fill="none" stroke="#FF5A1F" stroke-width="1.8" stroke-linecap="round"/><circle cx="${x + 15.5}" cy="${t + 10}" r="2.3" fill="#FF5A1F" stroke-width="1.4"/></g>`; },
  };
  const EXTRAS = ['none', 'shades', 'specs', 'cap', 'bow', 'monocle'];
  const BEHIND = ['goggles']; // drawn under the eyes

  let uid = 0;
  const mix = (a, b, k) => '#' + [1, 3, 5].map((i) => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - k) + parseInt(b.slice(i, i + 2), 16) * k).toString(16).padStart(2, '0')).join('');
  /** ch = { t: piece, c: colour number, x: what it wears }. cls 'full' shows the whole piece, otherwise it is cropped to the head. */
  function svg(ch, mood = 'calm', cls = '') {
    const f = FACE[ch.t], [, body, shade] = COLORS[ch.c], M = MOODS[mood] || MOODS.calm, id = 'fc' + (++uid);
    const wear = WEAR[ch.x || 'none'](f), under = BEHIND.includes(ch.x), hidden = ch.x === 'shades';
    const mx = f.x + (f.mx || 0), my = f.y + f.mouth, s = f.r / 4.6, pen = ch.c === 7 ? '#F7F0E2' : INK;
    const eye = (k) => { const x = f.x + k * f.gap; return `<g class="eye" style="transform-origin:${x}px ${f.y}px"><ellipse cx="${x}" cy="${f.y}" rx="${f.r}" ry="${(f.r * M.eye).toFixed(2)}" fill="#fff" stroke="${INK}" stroke-width="1.5"/>${M.eye > 0.2 ? `<g class="pu"><circle cx="${x + M.look[0]}" cy="${f.y + M.look[1]}" r="${(f.r * 0.56).toFixed(2)}" fill="${INK}"/><circle cx="${x + M.look[0] + 0.9}" cy="${f.y + M.look[1] - 0.9}" r="${(f.r * 0.19).toFixed(2)}" fill="#fff"/></g>` : ''}</g>`; };
    const brow = (k) => { if (!M.brow) return ''; const x = f.x + k * f.gap, y = f.y - f.r - 2.6 + M.brow[1]; return `<path d="M${x - 3.6} ${y} H${x + 3.6}" stroke="${pen}" stroke-width="2.3" stroke-linecap="round" transform="rotate(${k < 0 ? M.brow[0] : -M.brow[0]} ${x} ${y})"/>`; };
    const cheeks = mood === 'happy' || mood === 'calm' ? [-1, 1].map((k) => `<ellipse cx="${mx + k * (f.gap + f.r * 0.9)}" cy="${my - 1.5}" rx="2.3" ry="1.4" fill="#FF6B6B" opacity=".4"/>`).join('') : '';
    return `<svg viewBox="${cls === 'full' ? '8 -3 84 102' : f.box}" class="face ${mood} ${cls}" aria-hidden="true"><defs><clipPath id="${id}"><rect x="62" y="-5" width="45" height="110"/></clipPath></defs>` +
      `<g fill="${INK}" stroke="${INK}" stroke-width="6" stroke-linejoin="round">${BODY[ch.t]}</g><g fill="${body}">${BODY[ch.t]}</g>` + // one outline around the whole body
      `<g clip-path="url(#${id})" fill="${mix(body, shade, 0.55)}">${BODY[ch.t]}</g>` + // the side away from the light
      `<g class="look">${under ? wear : ''}${hidden ? '' : eye(-1) + eye(1)}${brow(-1)}${brow(1)}${cheeks}${MOUTH[M.m](mx, my, s, pen)}${under ? '' : wear}</g></svg>`;
  }

  /* ---------------- the eight computer opponents, weakest first ----------------
     lv: how deep it looks, how long it may think, how much it fudges the scores (noise), and its character (see engine.js).
     rating: an estimate. The steps between them were measured by letting them play hundreds of games against each other.
     pace: how long it takes over a move, in ms. likes and weak: what the picker says, in words, about lv */
  const BOTS = [
    { id: 'pip', name: 'Pip', t: 'p', c: 0, x: 'beanie', lv: { depth: 1, time: 300, noise: 130, slip: 0.85, like: { p: 30, edge: 30, q: 10 } }, rating: 250, style: 'Beginner', pace: [500, 1500],
      likes: 'Pushing pawns, any pawns', weak: 'Leaves pieces where you can take them', tag: 'Still learning which way pawns go.',
      hi: ['Hi! I’m Pip. Is the horse the one that jumps?', 'I practised all morning! Mostly snacks.'], win: ['I WON? Can we take a picture?'], lose: ['Aww. You’re really good! Again?'] },
    { id: 'biscuit', name: 'Biscuit', t: 'n', c: 1, x: 'scarf', lv: { depth: 1, time: 300, noise: 60, slip: 0.38, blind: 'diagonal', like: { n: 45, check: 35 } }, rating: 500, style: 'Beginner', pace: [400, 1200],
      likes: 'Knights and surprise checks', weak: 'Misses long diagonals', tag: 'Jumps first, thinks later.',
      hi: ['Neigh! I mean, good luck.', 'Let’s gallop. I have no plan at all.'], win: ['Yeehaw! Never saw it coming. Me neither.'], lose: ['I jumped into that one, didn’t I?'] },
    { id: 'olive', name: 'Olive', t: 'b', c: 5, x: 'leaf', lv: { depth: 2, time: 500, noise: 32, slip: 0.08, blind: 'line', like: { b: 45 } }, rating: 750, style: 'Intermediate', pace: [600, 1700],
      likes: 'Bishops on the longest diagonals', weak: 'Misses rooks and queens on open lines', tag: 'Only sees diagonals.',
      hi: ['Hello! Let’s meet on the light squares.', 'I’m a little sideways today.'], win: ['Diagonally delicious.'], lose: ['Straight lines. My one weakness.'] },
    { id: 'boulder', name: 'Boulder', t: 'r', c: 6, x: 'cracks', lv: { depth: 2, time: 600, noise: 44, slip: 0.095, like: { castle: 60, shelter: 35, trade: -20, r: 12 } }, rating: 1000, style: 'Intermediate', pace: [1200, 2600],
      likes: 'Castling early and keeping its walls up', weak: 'Slow to attack', tag: 'Slow. Solid. Grumpy before noon.',
      hi: ['Hmph. Sit.', 'I have been here since the board was a forest.'], win: ['The wall stands.'], lose: ['Hmph. Even mountains crumble.'] },
    { id: 'dash', name: 'Dash', t: 'n', c: 3, x: 'goggles', lv: { depth: 3, time: 600, noise: 25, slip: 0.05, like: { check: 40, attack: 9, push: 5, q: 12, trade: -10 } }, rating: 1250, style: 'Advanced', pace: [120, 350],
      likes: 'Running straight at your king', weak: 'Rushes, and leaves things behind', tag: 'Plays fast and never looks back.',
      hi: ['Ready? Set? You’re already late!', 'Blink and you’ll miss my queen.'], win: ['New lap record!'], lose: ['Okay. That corner was sharper than I thought.'] },
    { id: 'marlow', name: 'Marlow', t: 'b', c: 2, x: 'monocle', lv: { depth: 4, time: 1000, noise: 21, slip: 0.02, like: { check: 20, attack: 6, trade: -18 } }, rating: 1550, style: 'Advanced', pace: [900, 2200],
      likes: 'Gambits, traps and messy positions', weak: 'Gives pawns away to get them', tag: 'Has read one book on tactics. Twice.',
      hi: ['Ah, a challenger. Do mind the carpet.', 'Chapter one: never trust a quiet move.'], win: ['Precisely as foretold on page forty.'], lose: ['Remarkable. I must write this down.'] },
    { id: 'vera', name: 'Vera', t: 'q', c: 4, x: 'lashes', lv: { depth: 5, time: 1500, noise: 8, slip: 0.007, like: { castle: 25, trade: 6, cash: 28, q: 6 } }, rating: 1850, style: 'Master', pace: [800, 1900],
      likes: 'Swapping pieces once it is ahead', weak: 'Very few. Keep it complicated', tag: 'Very polite, right up to move ten.',
      hi: ['Darling, do get comfortable. This won’t take long.', 'Lovely position you have. Shame about it.'], win: ['Beautifully played, darling. Mostly by me.'], lose: ['Well! I do enjoy a worthy rival.'] },
    { id: 'rex', name: 'Rex', t: 'k', c: 7, x: 'shades', lv: { depth: 64, time: 3000, noise: 0 }, rating: 2150, style: 'Master', pace: [500, 1200],
      likes: 'Looking further ahead than you', weak: 'None that anybody has found', tag: 'Thinks for up to three seconds. Never blinks.',
      hi: ['…', 'You may begin. I already have.'], win: ['Expected.'], lose: ['…Impossible. Again.'] },
  ];
  // lives behind the hidden door, see academy.js
  const PROF = { id: 'quill', name: 'Professor Quill', t: 'p', c: 1, x: 'prof', tag: 'The only pawn who read every book.', style: 'Teacher' };
  const bot = (id) => BOTS.find((b) => b.id === id) || BOTS[2];

  /* ---------------- avatars: "n-3-1" = knight, colour 3, extra 1. Short enough to send to the other player ---------------- */
  const code = (a) => `${a.t}-${a.c}-${EXTRAS.indexOf(a.x || 'none')}`;
  function parse(s) {
    const m = /^([pnbrqk])-(\d)-(\d)$/.exec(String(s || ''));
    return m && COLORS[+m[2]] && EXTRAS[+m[3]] ? { t: m[1], c: +m[2], x: EXTRAS[+m[3]] } : null;
  }
  window.Faces = { svg, BOTS, PROF, bot, code, parse, COLORS, EXTRAS, pastel: (ch) => COLORS[ch.c][3],
    WHITE: { t: 'k', c: 8, x: 'none' }, BLACK: { t: 'k', c: 7, x: 'none' }, DEFAULT: 'k-1-0' };
})();
