/* Beam · quick chat. Opens over your movie or game with a shortcut, hidden from viewers. */
'use strict';
(function () {
  const SOC = window.BeamSocial, MSGS = window.BeamMsgs, PARTY = window.BeamParty, app = window.beamApp, $ = s => document.querySelector(s);
  const qc = $('#qc');
  qc.classList.add('away');
  const fx = SOC.FX(() => $('#qcFx'), { side: 'right', scale: 0.7, calm: false });
  const react = (def, btn) => { app.act('react', def.id); fx.play(def, { from: btn, self: true }); };
  const chat = MSGS.View($('#qcChat'), {
    placeholder: 'Message everyone…', empty: 'Only you can see this box. Say hi 👋',
    me: () => 'host', looking: () => !qc.classList.contains('away'),
    onSend(text, re) { app.act('say', text, re ? re.id : ''); }, onTyping() { app.act('typing'); },
    react(id, e) { app.act('mrx', id, e); }, seen(ids) { app.act('seen', ids); }
  });
  SOC.Strip($('#qcStrip'), { count: 7, onPick: react });
  const cards = PARTY.Cards($('#qcCards'), { me: () => 'host', party() {}, onVote: (id, i) => app.act('vote', i), onReady() {} });

  let pinned = false;
  const pin = $('#qcPin');
  pin.addEventListener('click', () => { pinned = !pinned; pin.classList.toggle('on', pinned); app.act('pin', pinned); });
  $('#qcX').addEventListener('click', () => app.act('close'));
  document.addEventListener('keydown', e => { if (e.key === 'Escape') app.act('close'); });
  // Enter with nothing typed puts you back in your game
  chat.input.addEventListener('keydown', e => { if (e.key === 'Enter' && !chat.input.value.trim()) { e.preventDefault(); app.act('close'); } });
  window.addEventListener('blur', () => qc.classList.toggle('rest', pinned));
  window.addEventListener('focus', () => { qc.classList.remove('rest'); chat.input.focus(); });

  const on = {
    open() { qc.classList.remove('away', 'rest'); chat.toEnd(); chat.input.focus(); },
    close() { chat.close(); qc.classList.add('away'); },
    chat: m => chat.add(m, m.from === 'host'),
    history: l => l.forEach(m => chat.add(m, m.from === 'host')),
    mrx: d => chat.rx(d.id, d.rx), mseen: d => chat.seen(d.ids, d.n, d.f),
    rdefs: l => l.forEach(d => SOC.Reactions.add(d, false)),
    typing: d => chat.setTyping(SOC.cleanName(d.name)),
    state: s => { $('#qcSub').textContent = s.viewers ? `${s.viewers} watching` : ''; },
    poll: p => cards.poll(p), ready: r => cards.ready(r)
  };
  app.onEvent((name, d) => { if (on[name]) on[name](d); });
  app.act('ready');
})();
