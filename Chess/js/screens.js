/* The bigger pop-up screens: home, choosing an opponent, puzzles, profile, settings, the end of a game, sharing.
   app.js calls Screens(A) once and hands over what these need (A). */
(function () {
  'use strict';
  window.Screens = function (A) {
    const { $, esc, I, S, prefs, head, COLOR_NAME } = A;
    const { other } = Chess;
    const modal = A.showModal, bots = Faces.BOTS;
    const av = (ch, mood, cls = '') => `<span class="av ${cls}" style="background:${Faces.pastel(ch)}">${Faces.svg(ch, mood)}</span>`;
    const mini = (fen, flip) => { const b = new Chess.Game(fen).board; let h = ''; for (let k = 0; k < 64; k++) { const i = flip ? 63 - k : k; h += `<i${((i >> 3) + (i & 7)) % 2 ? ' class="k"' : ''}>${b[i] ? Pieces.svg(b[i]) : ''}</i>`; } return `<div class="mini">${h}</div>`; };
    const plural = (n, one, many = one + 's') => `${n} ${n === 1 ? one : many}`;
    const tabs = (id, list, on) => `<div class="seg" id="${id}">${list.map(([v, l]) => `<button data-v="${v}" class="${v === on ? 'on' : ''}">${l}</button>`).join('')}</div>`;
    /** one segmented switch that shows one of several panels */
    function bindTabs(id) {
      $(id).onclick = (e) => {
        const b = e.target.closest('button'); if (!b) return;
        Sound.select();
        $(id).querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
        document.querySelectorAll(`[data-of="${id}"]`).forEach((p) => p.classList.toggle('hidden', p.dataset.p !== b.dataset.v));
      };
    }
    const panel = (id, v, on, html) => `<div class="stack ${v === on ? '' : 'hidden'}" data-of="${id}" data-p="${v}">${html}</div>`;

    /* ================= HOME ================= */
    function home() {
      const online = S.mode === 'online', busy = !online && S.mode !== 'puzzle' && S.mode !== 'study' && !S.over && S.game.history.length > 0;
      const room = online ? null : A.savedRoom(), solo = online || busy || room ? null : A.savedSolo();
      const d = Me.data, day = Puzzles.daily(), done = Me.dailyDone(), run = Me.dailyRun(), AC = A.academy();
      const games = d.w + d.l + d.d, bar = (n, c) => (n ? `<i class="${c}" style="flex:${n}"></i>` : '');
      const line = games ? `${plural(d.w, 'win')}${d.run > 1 ? `, ${d.run} in a row` : ''}` : 'Set up your profile';
      let go = '';
      if (online) go = `<button class="btn" id="mBack">${I('back')}Back to your online game</button>`;
      else if (room) go = `<button class="btn accent" id="mRejoin">${I('refresh')}Rejoin your game with ${esc(room.opp)}</button>`;
      else if (solo) go = `<button class="btn accent" id="mSolo">${I('play')}Continue ${solo.mode === 'ai' ? `against ${Faces.bot(solo.bot).name}` : 'your two-player game'}, move ${Math.ceil((solo.moves.length + 1) / 2)}</button>`;
      modal(`
        <div class="h-top">
          <button class="h-me" id="mMe" title="Your profile">${av(A.myFace(), 'happy')}<span><b>${prefs.name ? `Hi, ${esc(prefs.name)}` : 'Hi there!'}</b><small>${line}</small></span></button>
          <button class="btn h-app hidden" id="mInstall">${I('down')}Install</button>
          <button class="m-close" data-close title="Close">${I('x')}</button>
        </div>
        ${go}
        <div class="h-grid">
          <button class="h-tile h-ai" id="mAI"><span class="h-txt"><b>Play the computer</b><span>Eight characters, from ${bots[0].name} (${bots[0].rating}) to ${bots[7].name} (${bots[7].rating})</span></span>
            <span class="line-up">${[7, 3, 1, 6, 4, 0].map((k, i) => `<span style="--i:${i}">${Faces.svg(bots[k], Me.beaten(bots[k].id) ? 'sad' : 'calm')}</span>`).join('')}</span></button>
          <div class="h-tile h-friend"><span class="h-txt"><b>Play a friend</b><span>On the same Wi-Fi or anywhere</span></span>
            <button class="btn dark" id="mHost">${I('wifi')}Create a room</button>
            <form class="h-join" id="hJoin"><input class="field" id="hCode" maxlength="5" placeholder="Room code" autocomplete="off" spellcheck="false" autocapitalize="characters" aria-label="Room code"><button class="btn" id="mJoin">Join</button></form>
            <button class="linkish" id="mManual">${I('offline')}No internet? Pair offline</button></div>
          <button class="h-tile h-puz" id="mPuz">${mini(day.f, day.my === 'b')}<span class="h-txt"><b>Puzzles</b><span>${done ? 'Today’s is solved' : `Today: ${day.mate ? `mate in ${day.n}` : 'find the winning move'}`}${run ? `<br>${plural(run, 'day')} in a row` : ''}</span></span></button>
          <button class="h-tile h-local" id="mLocal"><span class="h-txt"><b>Pass &amp; play</b><span>Two players, one screen</span></span><span class="h-duo">${Faces.svg(Faces.WHITE, 'smug')}${Faces.svg(Faces.BLACK, 'smug')}</span></button>
          <button class="h-tile h-stats" id="mStats"><span class="h-txt"><b>${games ? plural(d.w, 'win') : 'Your stats'}</b><span>${games ? `${plural(games, 'game')} · best streak ${d.best}` : 'Finish a game to start'}</span></span><span class="wld">${bar(d.w, 'w')}${bar(d.d, 'd')}${bar(d.l, 'l')}</span></button>
          ${AC.open ? `<button class="h-tile h-acad" id="mAcad"><span class="h-txt"><b>Opening Academy</b><span>${AC.summary()}</span></span><span class="h-prof">${Faces.svg(AC.face, 'happy')}</span></button>` : ''}
        </div>`, () => {
        const go2 = (id, fn) => { if ($(id)) $(id).onclick = fn; };
        go2('mAI', () => A.leaveThen(pickBot));
        go2('mLocal', () => A.leaveThen(A.openLocalSetup));
        go2('mHost', () => A.leaveThen(A.openHost));
        go2('mManual', () => A.leaveThen(A.openManual));
        go2('mPuz', () => A.leaveThen(puzzles));
        go2('mAcad', () => A.leaveThen(() => AC.home()));
        go2('mMe', () => profile()); go2('mStats', () => profile('games'));
        go2('mBack', A.closeModal);
        go2('mRejoin', () => A.leaveThen(() => A.resumeRoom(room)));
        go2('mSolo', () => A.resumeSolo(solo));
        const code = $('hCode');
        code.oninput = () => { code.value = Net.cleanCode(code.value).slice(0, 5); };
        $('hJoin').onsubmit = (e) => { e.preventDefault(); const c = Net.cleanCode(code.value); if (AC.secret(c)) return; A.leaveThen(() => A.openJoin(c, c.length === 5)); };
        A.install($('mInstall'));
      }, { cls: 'home' });
    }

    /* ================= CHOOSE AN OPPONENT ================= */
    /** from = { fen, side }: play on from a position instead of starting a new game */
    function pickBot(from) {
      if (!from || !from.fen) from = null;
      let id = Faces.bot(prefs.bot).id, side = from ? from.side : prefs.aiSide;
      const show = (mood) => { const b = Faces.bot(id), r = Me.data.bots[id];
        return `<div class="p-face">${Faces.svg(b, mood)}</div><div class="p-txt"><small>${b.style}</small><b>${b.name}</b><span>${b.tag}</span>${r ? `<em>You ${r.w}, ${b.name} ${r.l}${r.d ? `, draws ${r.d}` : ''}</em>` : '<em>You haven’t played yet</em>'}</div><div class="p-rate" title="An estimate, measured by letting the eight play each other"><b>${b.rating}</b><small>rating</small></div>`; };
      const traits = () => { const b = Faces.bot(id); return `<div><small>Likes</small>${b.likes}</div><div><small>Weak spot</small>${b.weak}</div>`; };
      const groups = [...new Set(bots.map((b) => b.style))];
      const face = (b) => `<button data-v="${b.id}" class="${b.id === id ? 'on' : ''}" title="${b.name}, ${b.rating}" style="--c:${Faces.pastel(b)}">${Faces.svg(b, 'calm')}<small>${b.name}</small><em>${b.rating}</em>${Me.beaten(b.id) ? `<i class="crown" title="Beaten">${Pieces.glyph('q')}</i>` : ''}</button>`;
      modal(`
        ${from ? head('Play from here', 'You start from the position on the board. It is for practice and does not count for your stats.') : head('Pick an opponent', '')}
        <div class="stack">
          <div class="pick" id="botShow"></div>
          <div class="traits" id="botTraits"></div>
          <div class="bots" id="botPick">${groups.map((g) => `<div class="b-group"><span>${g}</span>${bots.filter((b) => b.style === g).map(face).join('')}</div>`).join('')}</div>
          <div class="label">You play</div>
          ${A.sidesPicker('aiSide', side)}
          ${from ? '' : A.timePicker('aiTime')}
        </div>
        <div class="m-foot"><button class="btn" id="aiBack">${I('back')}Back</button><button class="btn accent" id="aiGo"></button></div>`, () => {
        const paint = (mood) => { const el = $('botShow'); el.innerHTML = show(mood); el.style.background = Faces.pastel(Faces.bot(id)); el.classList.remove('pop'); void el.offsetWidth; el.classList.add('pop'); $('botTraits').innerHTML = traits(); $('aiGo').innerHTML = `Play ${Faces.bot(id).name}${I('arrow')}`; };
        paint('happy');
        A.bindPicker('botPick', (v) => { id = v; paint('happy'); });
        A.bindPicker('aiSide', (v) => { side = v; });
        if (!from) A.bindTime('aiTime');
        $('aiBack').onclick = from ? A.closeModal : home;
        $('aiGo').onclick = () => { prefs.bot = id; if (!from) prefs.aiSide = side; A.savePrefs(); if (from) A.leaveThen(() => A.startAI(id, side, from.fen)); else A.startAI(id, side); };
      }, { cls: 'wide' });
    }

    /* ================= PUZZLES ================= */
    function puzzles() {
      const z = Me.data.pz, d = Puzzles.daily(), done = Me.dailyDone(), run = Me.dailyRun(), n = z.done.length, N = Puzzles.ALL.length;
      modal(`
        ${head('Puzzles', 'Each one has a single move that wins. They all come from games this engine played against itself.')}
        <div class="pz-grid">
          <button class="h-tile pz-day" id="pzDay">${mini(d.f, d.my === 'b')}<span class="h-txt"><small>${new Date().toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long' })}</small><b>${done ? 'Solved!' : 'Daily puzzle'}</b>
            <span>${COLOR_NAME[d.my]} to play${d.mate ? `, mate in ${d.n}` : ' and win'}</span><span class="days">${[0, 1, 2, 3, 4].map((i) => `<i class="${i < Math.min(5, run) ? 'on' : ''}"></i>`).join('')}${run ? `${plural(run, 'day')} in a row` : 'Start a streak'}</span></span></button>
          <button class="h-tile pz-path" id="pzPath"><span class="h-txt"><b>The path</b><span>Easy to hard, at your own pace</span></span><span class="meter"><i style="width:${(n / N) * 100}%"></i></span><span class="pz-num">${n} of ${N} solved</span></button>
          <button class="h-tile pz-rush" id="pzRush"><span class="h-txt"><b>Rush</b><span>3 minutes. 3 mistakes and you’re out.</span></span><span class="pz-num">${z.rush ? `Best: ${z.rush}` : 'No score yet'}</span></button>
        </div>
        <button class="btn" id="pzBack">${I('back')}Back</button>`, () => {
        $('pzDay').onclick = () => A.startPuzzle(d, 'daily');
        $('pzPath').onclick = () => A.startPuzzle(Puzzles.next(z.done), 'path');
        $('pzRush').onclick = A.startRush;
        $('pzBack').onclick = home;
      }, { cls: 'wide' });
    }
    function rushOver(score, r) {
      modal(`
        <div class="result-hero ${r.best ? 'win' : 'draw'}"><div class="r-face">${Faces.svg(A.myFace(), score > 3 ? 'happy' : 'calm')}</div>
          <div class="kicker">${r.best && score ? 'New best' : 'Rush over'}</div><h2>${score}</h2><p>${score === 1 ? 'puzzle' : 'puzzles'} solved. ${r.best && score ? 'That’s your record.' : `Your best is ${Me.data.pz.rush}.`}</p></div>
        ${medals(r.badges)}
        <div class="stack"><button class="cta accent" id="ruAgain">${I('refresh')}<span>Go again</span></button>
          <button class="btn" id="ruBack">${I('back')}All puzzles</button></div>`, () => { $('ruAgain').onclick = A.startRush; $('ruBack').onclick = puzzles; }, { narrow: true, locked: true });
    }

    /* ================= BADGES ================= */
    const medal = (b, has) => `<span class="medal ${has ? '' : 'off'}" style="--c:${Faces.COLORS[b[4]][3]};--d:${Faces.COLORS[b[4]][1]}">${Pieces.glyph(b[3])}</span>`;
    const medals = (list) => (list && list.length ? `<div class="new-badges ${list.length > 1 ? 'many' : ''}">${list.map((b) => `<div>${medal(b, true)}<span><b>${b[1]}</b><small>New badge: ${b[2]}</small></span></div>`).join('')}</div>` : '');

    /* ================= PROFILE ================= */
    function profile(tab = 'me') {
      const d = Me.data, me = { ...A.myFace() }, got = Object.keys(d.badges).length;
      const stat = (n, l) => `<div><b>${n}</b><small>${l}</small></div>`;
      const shapes = ['p', 'n', 'b', 'r', 'q', 'k'], opt = (k, v, on, html, t) => `<button data-k="${k}" data-v="${v}" class="${on ? 'on' : ''}" title="${t}">${html}</button>`;
      const dress = { none: 'Nothing', shades: 'Sunglasses', specs: 'Glasses', cap: 'Cap', bow: 'Bow', monocle: 'Monocle' };
      const row = (g, i) => { const my = g.my, opp = g.mode === 'ai' ? Faces.bot(g.bot).name : my ? g.names[other(my)] : 'Two players', res = !g.winner ? 'd' : !my ? 'n' : g.winner === my ? 'w' : 'l';
        const face = g.mode === 'ai' ? Faces.bot(g.bot) : my ? Faces.parse(g.av) || Faces.BLACK : Faces.WHITE;
        return `<button class="g-row" data-i="${i}">${av(face, 'calm')}<span><b>${esc(opp)}</b><small>${{ w: 'You won', l: 'You lost', d: 'Draw', n: `${COLOR_NAME[g.winner] || ''} won` }[res]} by ${esc(g.reason)}, ${plural(Math.ceil(g.moves.split(' ').length / 2), 'move')}</small></span>${g.acc && my ? `<em>${g.acc[my]}%</em>` : ''}<i class="dot ${res}"></i>${I('next')}</button>`; };
      modal(`
        ${head('You', '')}
        <div class="stack">
          ${tabs('meTab', [['me', 'Profile'], ['badges', `Badges ${got}/${Me.BADGES.length}`], ['games', 'Games']], tab)}
          ${panel('meTab', 'me', tab, `
            <div class="maker"><div class="m-face" id="mkFace"></div>
              <div class="m-opts"><input id="nameIn" class="field" maxlength="16" placeholder="Your name" value="${esc(prefs.name)}" autocomplete="off" aria-label="Your name">
                <div class="o-row">${shapes.map((t) => opt('t', t, me.t === t, Pieces.glyph(t), Pieces.NAMES[t])).join('')}</div>
                <div class="o-row col">${Faces.COLORS.map((c, i) => opt('c', i, me.c === i, `<i style="background:${c[1]}"></i>`, c[0])).join('')}</div></div></div>
            <div class="o-row wear">${Faces.EXTRAS.map((x) => opt('x', x, (me.x || 'none') === x, dress[x], dress[x])).join('')}</div>
            <p class="note">Friends you play online see this face and name.</p>`)}
          ${panel('meTab', 'badges', tab, `<div class="badges">${Me.BADGES.map((b) => `<div class="${d.badges[b[0]] ? '' : 'off'}">${medal(b, d.badges[b[0]])}<b>${b[1]}</b><small>${b[2]}</small></div>`).join('')}</div>`)}
          ${panel('meTab', 'games', tab, `
            <div class="stats">${stat(d.w, 'Wins')}${stat(d.d, 'Draws')}${stat(d.l, 'Losses')}${stat(d.best, 'Best streak')}${stat(d.pz.done.length, 'Puzzles')}</div>
            <div class="trophies">${bots.map((b) => `<span class="${Me.beaten(b.id) ? '' : 'off'}" title="${b.name}${Me.beaten(b.id) ? ', beaten' : ''}">${av(b, Me.beaten(b.id) ? 'sad' : 'smug')}</span>`).join('')}</div>
            ${d.games.length ? `<div class="label">Last games. Tap one to review it.</div><div class="g-list">${d.games.map(row).join('')}</div>` : '<p class="note">Your finished games show up here, and you can review each one.</p>'}`)}
        </div>
        <div class="m-foot"><button class="btn dark" id="meOk">Done</button></div>`, () => {
        bindTabs('meTab');
        const paint = (mood) => { $('mkFace').innerHTML = Faces.svg(me, mood); $('mkFace').style.background = Faces.pastel(me); };
        paint('happy');
        A.bindName();
        A.box().addEventListener('click', (e) => {
          const b = e.target.closest('.o-row button'); if (!b) return;
          me[b.dataset.k] = b.dataset.k === 'c' ? +b.dataset.v : b.dataset.v;
          b.parentNode.querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
          prefs.av = Faces.code(me); A.savePrefs(); Sound.pop(); paint(['happy', 'shock', 'smug'][(Math.random() * 3) | 0]); A.profileChanged();
        }, { signal: A.modalSignal() });
        const list = A.box().querySelector('.g-list');
        if (list) list.onclick = (e) => { const b = e.target.closest('.g-row'); if (b) A.leaveThen(() => A.loadGame(d.games[+b.dataset.i])); };
        $('meOk').onclick = () => { A.profileChanged(); home(); };
      });
    }

    /* ================= SETTINGS ================= */
    function settings(tab = 'look') {
      const tog = (id, label, on) => `<label class="toggle">${label}<input type="checkbox" id="${id}" ${on ? 'checked' : ''}></label>`;
      const pickOf = (id, list, on) => `<div class="seg" id="${id}">${list.map(([v, l]) => `<button data-v="${v}" class="${String(on) === String(v) ? 'on' : ''}">${l}</button>`).join('')}</div>`;
      modal(`
        ${head('Settings', '')}
        <div class="stack">
          ${tabs('stTab', [['look', 'Look'], ['game', 'Game'], ['three', '3D']], tab)}
          ${panel('stTab', 'look', tab, `
            <div class="st-view">${mini('r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R w KQkq - 0 1')}</div>
            <div class="label">Board</div>
            <div class="swatches" id="sw">${A.BOARDS.map(([n, a, b]) => `<button class="swatch ${prefs.board === n ? 'on' : ''}" data-v="${n}" title="${n}"><i style="background:${a}"></i><i style="background:${b}"></i><i style="background:${b}"></i><i style="background:${a}"></i></button>`).join('')}</div>
            <div class="label">Pieces (2D)</div>
            <div class="sets" id="sets">${A.SETS.map(([v, l]) => `<button data-v="${v}" data-set="${v}" class="${prefs.set === v ? 'on' : ''}"><span>${Pieces.svg('wn')}${Pieces.svg('bq')}</span>${l}</button>`).join('')}</div>
            <div class="label">Move highlight <span id="hlVal" style="float:right;color:var(--ink)">${prefs.hl}%</span></div>
            <input type="range" class="range" id="hlRange" min="0" max="60" step="5" value="${prefs.hl}" aria-label="Move highlight">
            ${tog('tDark', 'Dark mode', prefs.mode === 'dark')}`)}
          ${panel('stTab', 'game', tab, `
            <div class="label">Animation speed</div>
            ${pickOf('spd', [[0.6, 'Snappy'], [1, 'Normal'], [1.6, 'Cinematic']], prefs.speed)}
            <div>${tog('tSound', 'Sound effects', prefs.sound)}${navigator.vibrate ? tog('tBuzz', 'Vibration', prefs.buzz) : ''}${tog('tHints', 'Show legal moves', prefs.hints)}${tog('tEval', 'Evaluation bar beside the board', prefs.evalBar)}${tog('tGuard', 'Warn me when I make a big mistake', prefs.guard)}${tog('tPre', 'Plan your next move while waiting', prefs.premove)}${tog('tCoords', 'Board coordinates', prefs.coords)}${tog('tFlip', 'Auto-flip board in pass &amp; play', prefs.autoFlip)}${tog('tTalk', 'Computer chats back', prefs.banter)}${tog('tFx', 'Reduce effects', prefs.reduceFx)}</div>`)}
          ${panel('stTab', 'three', tab, `
            <div class="label">Pieces (3D)</div>
            ${pickOf('fin', [['toy', 'Toy'], ['wood', 'Wood'], ['metal', 'Metal'], ['jelly', 'Jelly']], prefs.finish)}
            <div>${tog('tView', 'Show the board in 3D', prefs.view === '3d')}${tog('tFaces', 'Faces on the pieces', prefs.faces)}${tog('tGags', 'Silly moves and captures', prefs.gags)}${tog('tCine', 'Camera follows the action', prefs.cine)}</div>`)}
        </div>
        <div class="m-foot"><button class="btn dark" data-close>Done</button></div>`, () => {
        bindTabs('stTab');
        const done = () => { A.savePrefs(); A.applyPrefs(); };
        const choose = (id, fn) => A.bindPicker(id, (v) => { fn(v); done(); });
        choose('sw', (v) => { prefs.board = v; }); choose('sets', (v) => { prefs.set = v; });
        choose('spd', (v) => { prefs.speed = +v; }); choose('fin', (v) => { prefs.finish = v; });
        $('hlRange').oninput = (e) => { prefs.hl = +e.target.value; $('hlVal').textContent = prefs.hl + '%'; done(); };
        const bind = (id, fn) => { if ($(id)) $(id).onchange = (e) => { fn(e.target.checked); done(); A.renderMarks(); }; };
        $('tDark').onchange = (e) => { const r = e.target.getBoundingClientRect(); A.setMode(e.target.checked ? 'dark' : 'light', r.left + r.width / 2, r.top + r.height / 2); };
        bind('tSound', (v) => { prefs.sound = v; }); bind('tBuzz', (v) => { prefs.buzz = v; }); bind('tHints', (v) => { prefs.hints = v; }); bind('tPre', (v) => { prefs.premove = v; });
        bind('tEval', (v) => { prefs.evalBar = v; A.updateBar(); }); bind('tGuard', (v) => { prefs.guard = v; });
        bind('tCoords', (v) => { prefs.coords = v; }); bind('tFlip', (v) => { prefs.autoFlip = v; }); bind('tTalk', (v) => { prefs.banter = v; }); bind('tFx', (v) => { prefs.reduceFx = v; });
        $('tView').onchange = (e) => A.set3D(e.target.checked);
        bind('tFaces', (v) => { prefs.faces = v; }); bind('tGags', (v) => { prefs.gags = v; }); bind('tCine', (v) => { prefs.cine = v; });
      }, { narrow: true });
    }

    /* ================= END OF A GAME ================= */
    const who = (c) => (c === A.humanColor() ? 'You' : esc(S.names[c]));
    function gameOver(res, badges) {
      const me = A.humanColor(), n = Math.ceil(S.game.history.length / 2), w = res.winner, l = w ? other(w) : 'b';
      const won = !me || w === me, cls = !w ? 'draw' : won ? 'win' : 'lose';
      const title = !w ? 'It’s a draw' : !me ? `${COLOR_NAME[w]} wins` : won ? 'You win!' : `${esc(S.names[w])} wins`;
      const kicker = !w ? 'Game drawn' : res.reason === 'checkmate' ? 'Checkmate' : `By ${esc(res.reason)}`;
      const score = S.mode === 'ai' ? Me.data.bots[S.ai.bot] : null;
      const enough = !!S.review, up = S.mode === 'ai' && won && w && bots[bots.findIndex((b) => b.id === S.ai.bot) + 1]; // beaten: on to the next one
      modal(`
        <div class="result-hero ${cls}"><div class="r-face small">${Faces.svg(A.faceOf(l), w ? 'sad' : 'calm')}</div><div class="r-face">${Faces.svg(A.faceOf(w || 'w'), w ? 'happy' : 'calm')}</div>
          <div class="kicker">${kicker}</div><h2>${title}</h2><p>${w ? `In ${plural(n, 'move')}` : `By ${esc(res.reason)}, after ${plural(n, 'move')}`}.${score && score.w + score.l > 1 ? ` You ${score.w}, ${esc(S.names[S.ai.color])} ${score.l}.` : ''}</p></div>
        ${enough ? '<div class="acc" id="accBox"></div>' : ''}
        <div id="endMedals">${medals(badges)}</div>
        <div class="stack">
          <button class="cta accent" id="goAgain">${I('refresh')}<span>${S.mode === 'online' ? 'Rematch, colours swapped' : 'Play again'}</span></button>
          ${up ? `<button class="btn next-bot" id="goUp" style="background:${Faces.pastel(up)}">${Faces.svg(up, 'smug')}<span>Next: ${up.name} (${up.rating})</span>${I('arrow')}</button>` : ''}
          <div class="row">${enough ? `<button class="btn" id="goReview" disabled>${I('eye')}Review</button>` : `<button class="btn" id="goLook">${I('eye')}Board</button>`}<button class="btn" id="goShare">${I('share')}Share</button><button class="btn" id="goMenu">${I('grid')}Menu</button></div>
        </div>`, () => {
        $('goAgain').onclick = () => { A.closeModal(); A.newGameButton(true); };
        $('goMenu').onclick = home;
        if ($('goUp')) $('goUp').onclick = () => { prefs.bot = up.id; A.savePrefs(); A.startAI(up.id, prefs.aiSide); };
        $('goShare').onclick = () => share(() => gameOver(S.over, []));
        if ($('goLook')) $('goLook').onclick = A.closeModal;
        if ($('goReview')) $('goReview').onclick = A.beginReview;
        progress();
      }, { narrow: true, locked: true, cls: 'end' });
    }
    const CHIPS = ['brilliant', 'great', 'best', 'inaccuracy', 'mistake', 'blunder'];
    /** fills in the accuracy part of the end screen while the engine is still looking */
    function progress(fresh) {
      const box = $('accBox'), V = S.review;
      if (!box || !V) return;
      if (fresh && fresh.length) $('endMedals').insertAdjacentHTML('beforeend', medals(fresh));
      if (V.state === 'run') {
        if (!box.firstChild) box.innerHTML = '<span>Looking over every move</span><span class="meter"><i></i></span>';
        box.querySelector('.meter i').style.width = V.p * 100 + '%';
        return;
      }
      if ($('goReview')) $('goReview').disabled = !V.R;
      if (!V.R) { box.remove(); return; }
      const side = (c) => { const a = V.R.acc[c]; return a === null ? '' : `<div class="a-side"><div class="ring" style="--p:${a};--k:${a >= 80 ? 'var(--good)' : a >= 55 ? '#E9A23B' : 'var(--bad)'}"><b>${a}</b></div><div><b>${who(c)}</b><small>accuracy</small></div>
        <div class="chips">${CHIPS.filter((k) => V.R.count[c][k]).map((k) => `<span title="${Review.KINDS[k][1]}"><i class="q q-${k}">${Review.KINDS[k][0]}</i>${V.R.count[c][k]}</span>`).join('')}</div></div>`; };
      const first = A.humanColor() || 'w';
      box.classList.add('done');
      box.innerHTML = side(first) + side(other(first)) + `<div class="graph">${Review.graph(V.R)}</div>`;
    }

    /* ================= SHARE ================= */
    async function share(back) {
      const g = S.game, res = S.over, me = A.humanColor(), w = res && res.winner, n = Math.ceil(g.history.length / 2), V = S.review && S.review.R, a = A.flipped() ? 'b' : 'w';
      const p = (c) => ({ name: S.names[c], face: Faces.svg(A.faceOf(c), w ? (w === c ? 'happy' : 'sad') : 'calm'), bg: '#FFFFFF', note: `${COLOR_NAME[c]}${V && V.acc[c] !== null ? `, ${V.acc[c]}% accuracy` : ''}` });
      const title = !w ? 'It’s a draw' : res.reason === 'checkmate' ? `Checkmate in ${n}` : `${S.names[w]} wins`;
      const text = Review.pgn({ names: S.names, result: res ? res.result : '*', date: S.review && S.review.at, sans: g.history.map((h) => h.san), tc: S.tc && `${S.tc.split('+')[0] * 60}+${S.tc.split('+')[1]}` });
      modal(`${head('Share this game', '', false)}<div class="stack"><div class="shot" id="shot"><div class="spinner"></div></div>
        <div class="row"><button class="btn accent" id="shSave" disabled>${I('share')}${navigator.canShare ? 'Share picture' : 'Save picture'}</button><button class="btn" id="shPgn">${I('copy')}Copy moves</button></div>
        <button class="btn" id="shBack">${I('back')}Back</button></div>`, () => {
        $('shPgn').onclick = () => A.copyText(text, 'Moves copied');
        $('shBack').onclick = back || A.closeModal;
      }, { narrow: true });
      let blob;
      try {
        blob = await Review.card({ board: g.board, last: g.history[g.history.length - 1], flipped: A.flipped(), title, sub: w ? `${S.names[w]} beat ${S.names[other(w)]}${res.reason === 'checkmate' ? '' : ` by ${res.reason}`}` : `${S.names.w} and ${S.names.b}, by ${res ? res.reason : 'agreement'}`,
          players: [p(a), p(other(a))], bg: !w ? '#C8EBD5' : !me || w === me ? '#F8E59A' : '#CBE2F7' });
      } catch (e) { console.error(e); }
      if (!$('shot')) return;
      if (!blob) { $('shot').innerHTML = '<span class="note">The picture could not be made here. You can still copy the moves.</span>'; return; }
      const url = URL.createObjectURL(blob);
      $('shot').innerHTML = `<img src="${url}" alt="The final position">`;
      $('shSave').disabled = false;
      $('shSave').onclick = async () => {
        const file = new File([blob], 'chess-arena.png', { type: 'image/png' });
        if (navigator.canShare && navigator.canShare({ files: [file] })) { try { await navigator.share({ files: [file], title: 'Chess Arena' }); return; } catch (e) { if (e.name === 'AbortError') return; } }
        const l = document.createElement('a'); l.href = url; l.download = 'chess-arena.png'; l.click();
        A.toast('Picture saved', { timeout: 1600 });
      };
    }

    return { home, pickBot, puzzles, rushOver, profile, settings, gameOver, progress, share, av, mini, medals };
  };
})();
