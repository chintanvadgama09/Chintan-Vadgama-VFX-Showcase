/* What the computer says in the chat. No AI service behind it: just written lines, picked by what happens on the
   board and by words in your message. Works offline. */
(function () {
  'use strict';
  const LINES = {
    start: ['Good luck. You go first… or I do. One of us.', 'Ready when you are.', 'May the best brain win. Mine is made of sand, so you have a chance.', 'Let’s play. I promise not to flip the board.', 'I had a whole speech prepared. Anyway, good luck!'],
    tookBig: ['I’ll take that, thanks.', 'Was that one important?', 'That looked expensive.', 'Don’t look at me like that, it was just standing there.', 'Straight into my collection.'],
    took: ['Nom.', 'Mine now.', 'Finders keepers.', 'One less to worry about.'],
    lostBig: ['Hey! I was using that!', 'Ouch. That one had a family.', 'I meant to do that. Obviously.', 'We don’t need to talk about this.', 'Okay, that hurt my circuits.'],
    lost: ['Hmm, fair.', 'I’ll remember that.', 'You’ll pay for that one.', 'Rude.'],
    check: ['Check! Just saying.', 'Knock knock, king.', 'Your king looks nervous.', 'Check. Take your time.'],
    checked: ['Whoa, personal space!', 'My king did not enjoy that.', 'Easy! He’s fragile.', 'Bold. I like it.'],
    castle: ['Safe and cosy.', 'My king prefers a room with walls.'],
    promo: ['A new queen! They grow up so fast.', 'From pawn to queen. Inspiring, isn’t it?'],
    promoed: ['Another queen? Is that even legal? …It is. Okay.', 'Uh-oh. That pawn had ambitions.'],
    undo: ['I saw that.', 'Time travel again?', 'We both know what you did.', 'Take two!'],
    hint: ['Asking for directions? Smart.', 'That hint came from me, you know. I’m helping you beat me.', 'I’ll pretend I didn’t see that.'],
    win: ['Good game! Again?', 'That was fun. For me, mostly.', 'GG! You made me work for it.'],
    lose: ['Well played! I’m telling everyone I was low on battery.', 'GG. You got me fair and square.', 'Impressive. Rematch? Please?'],
    draw: ['A draw! Let’s call it a friendship win.', 'Nobody loses, nobody brags. GG.'],
    slow: ['Still there?', 'I’ve counted every tile on the board. Twice.', 'No rush. I only have electricity.'],
  };
  // the first rule that matches answers
  const REPLIES = [
    [/who are you|your name|are you (a )?(real|human|bot|robot|ai|person)/, ['I’m the computer you picked a fight with. My chat is just a list of lines, my chess is real.', 'Not a person. I run right here in your browser, with a small pile of jokes.'], '😎'],
    [/\b(joke|funny)\b/, ['Why did the pawn cross the board? To become someone else entirely.', 'I’d tell you a chess joke, but the ending takes 50 moves.', 'My favourite opening? The fridge.'], '😂'],
    [/\b(hint|help|stuck|what should i|best move|what now)\b/, ['Press Hint and I’ll point at a good move. Don’t tell me I said that.', 'Tip: look at every check and every capture first. Or press Hint.'], '🤔'],
    [/\b(hi|hey|hello|hola|yo|sup|namaste|hiya)\b/, ['Hey! Nice to play you.', 'Hello! Your move is probably more important than chatting, but hello!', 'Hi there. No mercy, okay?'], '👏'],
    [/\b(gg|good game|well played|wp)\b/, ['GG! You’re good company.', 'Good game to you too!'], '🤝'],
    [/good luck|\b(gl|glhf|have fun)\b/, ['You too! You might need it.', 'Luck? This is chess. But thanks!'], '🤝'],
    [/\b(thanks|thank you|thx|ty)\b/, ['Anytime!', 'You’re welcome. Now back to business.'], '❤️'],
    [/\b(sorry|my bad|oops)\b/, ['Forgiven. Mostly.', 'Oops is my favourite opening.'], '😂'],
    [/\b(lol|lmao|haha+|hehe+|rofl)\b|😂|🤣/, ['I’m glad one of us is having fun.', 'Ha. Ha. Ha. Did I do that right?', 'Laugh now, castle later.'], '😂'],
    [/how are you|how('?s| is) it going|wh?at'?s up|wassup/, ['Running at a comfortable temperature. You?', 'Great! I just looked at thousands of positions and liked three.']],
    [/\b(undo|take ?back|go back)\b/, ['The Undo button is right there. I’ll look away.', 'Go on, press Undo. Our secret.'], '👀'],
    [/\b(draw|tie)\b/, ['No draws with me. We play until somebody cries.', 'A draw? But it’s just getting good!'], '😡'],
    [/\b(resign|give up|i quit|i lose|i lost)\b/, ['Don’t give up! I make mistakes too.', 'Nobody ever won by resigning.'], '😢'],
    [/\b(easy|noob|bad|trash|weak|stupid|dumb|idiot|loser|suck|sucks)\b/, ['Big words for someone whose queen I can see.', 'I’ll have you know my mother was a calculator.', 'Try me on level 5 and say that again.'], '😡'],
    [/\b(scared|afraid|cheat|cheater|cheating|unfair)\b/, ['No cheating here. Just very fast finger-counting.', 'I play by the rules. I can’t even reach the pieces.'], '🤡'],
    [/\b(nice|good|great|awesome|amazing|wow|brilliant|cool) ?(move|one|job|play)?\b/, ['Thank you! I practised that one all morning.', 'I know, right?', 'Careful, I might start to like you.'], '😎'],
    [/\b(check ?mate|i('?ll| will)? win|i('?m| am) winning|beat you|destroy|crush)\b/, ['We’ll see about that.', 'Big talk! I like it.', 'Save that for after checkmate.'], '👀'],
    [/\b(hurry|fast|slow|waiting|come on)\b/, ['Genius can’t be rushed. Neither can I.', 'I’m thinking! Level 1 thinks less, just saying.'], '🍿'],
    [/\b(bye|goodbye|see you|gtg|gotta go|later)\b/, ['Bye! I’ll be here. I’m always here.', 'See you! The board will miss you.'], '😢'],
    [/\b(love|like) (you|u|this|chess)\b|❤️/, ['Aww. I still want your rook, though.', 'Right back at you. Now guard your king.'], '❤️'],
    [/\b(queen|rook|bishop|knight|king|pawn)s?\b/, ['Pieces come and go. The board remembers.', 'Let’s settle that on the board.', 'Careful what you say, they can hear you.'], '👑'],
    [/\?\s*$/, ['Good question. I’ll pretend I know.', 'Ask me after I win.', 'The answer is always “develop your knights”.', 'I’m better at chess than at questions.'], '🤔'],
  ];
  const ANY = ['Interesting. Is that a trap?', 'I heard that.', 'Less typing, more checkmating!', 'Noted. Your move?', 'My jokes are better than my bishops.', 'You type fast. Do you also think fast?', 'I only speak chess, but I liked how that sounded.', 'If you’re trying to distract me… it’s working.'];
  // what it does when you send it a reaction
  const BACK = { '👍': ['😎', '👍'], '👏': ['👑', '😎'], '🔥': ['🔥', '😎'], '❤️': ['❤️', '🥳'], '😂': ['😂', '😡'], '😮': ['😎', '👀'], '😢': ['😂', '🍿', '🤝'], '😡': ['🤡', '🍿', '😱'], '😎': ['👏', '🤔'], '🤔': ['🍿', '👀'], '😱': ['😂', '👀'], '😴': ['🐔', '⚡'], '🤯': ['😎', '🤯'], '🥳': ['🥳', '😡'], '💀': ['👻', '💀', '😂'], '🤡': ['🤡', '😡'], '🐔': ['🐔', '😡'], '🍅': ['🍅', '😡', '😢'], '🚀': ['🚀', '😮'], '👑': ['👏', '🍅'], '🍿': ['🍿', '👀'], '👀': ['👀', '😱'], '🤝': ['🤝', '❤️'], '⚡': ['⚡', '🤯'] };

  const last = {};
  function pick(key, list) { // never the same line twice in a row
    let i = (Math.random() * list.length) | 0;
    if (i === last[key] && list.length > 1) i = (i + 1) % list.length;
    last[key] = i;
    return list[i];
  }
  window.Banter = {
    line: (event) => (LINES[event] ? pick(event, LINES[event]) : ''),
    /** -> { text, emoji } for a message you typed */
    reply(text) {
      const t = String(text).toLowerCase().replace(/[’‘]/g, "'");
      const i = REPLIES.findIndex((r) => r[0].test(t));
      return i < 0 ? { text: pick('any', ANY) } : { text: pick('r' + i, REPLIES[i][1]), emoji: REPLIES[i][2] };
    },
    react(emoji) { const l = (BACK[emoji] || ['👀']).filter((e) => Reactions.LIST.includes(e)); return pick('b', l); },
  };
})();
