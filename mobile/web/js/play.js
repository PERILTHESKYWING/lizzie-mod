import { stage, layout } from './app.js';
import { home } from './home.js';
import { state, save, gameOver, giveText, today } from './state.js';
import { divine, mirrored, seigen } from './eggs.js';
import { el, show, hide, clear, slab, backButton, safeBottom } from './ui.js';
import { Table } from './table.js';
import { Game, PASS } from './board.js';
import { aim } from './aim.js';
import { touch } from './input.js';
import { frame, whole as full } from './view.js';
import { territory } from './marks.js';
import { brain } from './engine.js';
import { JUDGE, choose, count, gives, opponents } from './bot.js';
import { buzz, play } from './sound.js';
import { ease } from './stage.js';
import { review, sayOver, slider, scoreText } from './train.js';

const BELOW = 72;
let playing = 0;

/** "4d" becomes "4 dan"; a year stays a year. */
export const longName = (name) =>
  name.endsWith('k') ? `${parseInt(name, 10)} kyu` : name.endsWith('d') ? `${parseInt(name, 10)} dan` : name;

const YEAR_NOTE = {
  1846: 'Shusaku is seventeen.', 1933: 'Go Seigen opens on the 3-3 point.',
  1985: 'Kobayashi against Cho.', 1997: 'Lee Chang-ho wins by half a point.',
  2016: 'AlphaGo has just arrived.', 2023: 'Everyone has learned from machines.',
};

function start() {
  const run = ++playing;
  clear();
  stage.marks = [];
  stage.ghost = null;
  touch(null);
  layout.onchange = null;
  return () => run === playing;
}
function leave(from = null, broke = false) {
  playing++;
  touch(null);
  stage.marks = [];
  stage.ghost = null;
  home({ from, broke });
}

/** The camera rises until it looks straight down on an empty board of this size. */
async function emptyBoard(size, below, alive) {
  if (stage.stones.length) stage.sweep(420);
  await stage.wait(stage.stones.length ? 260 : 0);
  if (!alive()) return;
  const view = frame(full(size), below, size);
  if (stage.size !== size) {
    const k = (size - 1) / (stage.size - 1);
    stage.stones = [];
    stage.at.clear();
    stage.size = size;
    Object.assign(stage.camera, { x: stage.camera.x * k, y: stage.camera.y * k, span: stage.camera.span * k });
  }
  await stage.look(view, 850);
}

/* ---------------------------------------------------------------- before the game */

export async function playGame() {
  const alive = start();
  if (state.game) return resume(alive);
  const me = opponents[state.rung];
  show(el('div.bar', backButton(() => leave())));
  emptyBoard(19, 72 * 3 + 110, alive);
  const words = sayOver(3, el('div.big', longName(me.name)), el('p', ladderWords()));
  const rows = show(slab([
    ['Climb', '19 × 19', () => go({ size: 19, opp: state.rung, ranked: true })],
    ['Quick', '9 × 9', () => go({ size: 9, opp: state.rung })],
    ['Anyone', '', () => {
      hide(words, rows);
      anyone(alive);
    }],
  ]));
  const go = (what) => {
    hide(words, rows);
    begin(what, alive);
  };
}

function ladderWords() {
  if (state.broken) return giveText(state.give);
  const last = state.run[state.run.length - 1];
  if (last) return 'One more win and you climb.';
  return 'Win two of three to climb.';
}

/** Any rank or any year of professional Go, on any board: for practice, not for the ladder. */
function anyone(alive) {
  let k = state.rung;
  let size = 19;
  const name = el('div.big', longName(opponents[k].name));
  const note = el('p', 'Drag for someone else.');
  const words = sayOver(1, name, note);
  const rows = show(slab([
    ...[9, 13, 19].map((s) => [`${s} × ${s}`, '', () => {
      if (!alive()) return;
      size = s;
      hide(words, rows);
      begin({ size, opp: k }, alive);
    }]),
  ], { pair: true }));
  rows.classList.add('sizes');
  let from = null;
  touch({
    down: (e) => (from = { x: e.x, y: e.y, k }),
    move: (e) => {
      if (!from) return;
      const moved = Math.abs(e.x - from.x) > Math.abs(e.y - from.y) ? e.x - from.x : from.y - e.y;
      const next = Math.max(0, Math.min(opponents.length - 1, from.k + Math.round(moved / 20)));
      if (next === k) return;
      k = next;
      buzz(3);
      name.textContent = longName(opponents[k].name);
      note.textContent = YEAR_NOTE[opponents[k].name] || (k === state.rung ? 'Your rank.' : ' ');
    },
    up: () => (from = null),
  });
}

/** The network has to come once. Its arrival is a row of stones across the middle of the board. */
async function arrive(alive) {
  if (await brain.has().catch(() => false)) {
    brain.load().catch(() => {});
    return true;
  }
  const words = sayOver(0, el('div.big.ask', 'Your opponent is on the way.'),
    el('p', '28 MB, once. After that no internet is needed.'));
  const size = stage.size;
  const row = Math.floor(size / 2) * size;
  let laid = 0;
  const lay = (share) => {
    while (laid < Math.floor(share * size) && alive()) {
      stage.place(row + laid, 1 + (laid % 2), { landed: () => play('stone', { volume: 0.3 }) });
      laid++;
    }
  };
  try {
    await brain.load(lay);
  } catch (error) {
    hide(words);
    if (!alive()) return false;
    sayOver(1, el('div.big.ask', 'No connection.'), el('p', 'The opponent could not be fetched.'));
    show(slab([['Try again', '', () => playGame()]]));
    return false;
  }
  if (!alive()) return false;
  lay(1);
  await stage.wait(300);
  hide(words);
  stage.sweep(380);
  await stage.wait(380);
  return alive();
}

/* ---------------------------------------------------------------- the game */

async function begin({ size, opp, ranked = false }, alive) {
  touch(null);
  const give = ranked && state.broken ? state.give : 0;
  const before = state.games[state.games.length - 1];
  const g = {
    size, opp, ranked, me: give || (before && before.me === 1) ? 2 : 1, moves: [], looks: [], at: today(),
  };
  if (give) Object.assign(g, { give, komi: 0.5 });
  await emptyBoard(size, BELOW + 40, alive);
  if (!alive() || !(await arrive(alive))) return;
  state.game = g;
  save();
  const hello = sayOver(0, el('div.big', g.me === 1 ? 'Black' : 'White'),
    el('p', give ? giveText(give) : `against ${longName(opponents[opp].name)}`));
  if (give > 1) await stage.deal(newGame(g).board.stones, { landed: () => play('stone', { volume: 0.5 }) });
  await stage.wait(1300);
  if (!alive()) return;
  hide(hello);
  run(g, alive);
}

async function resume(alive) {
  const g = state.game;
  show(el('div.bar', backButton(() => leave())));
  const table = new Table(replay(g));
  if (stage.stones.length) stage.sweep(300);
  await stage.wait(250);
  if (!alive()) return;
  stage.stones = [];
  stage.at.clear();
  await emptyBoard(g.size, BELOW + 40, alive);
  if (!alive()) return;
  table.show();
  if (!(await brain.has().catch(() => false)) && !(await arrive(alive))) return;
  brain.load().catch(() => {});
  run(g, alive);
}

/** The star points handicap stones go on, in the usual order. */
const STARS = [[15, 3], [3, 15], [15, 15], [3, 3], [3, 9], [15, 9], [9, 3], [9, 15]];
/** An empty game with this one's board, komi and handicap. */
export function newGame(g) {
  const setup = new Uint8Array(g.size * g.size);
  const n = g.give > 1 ? g.give : 0;
  const stars = n > 4 && n % 2 ? [...STARS.slice(0, n - 1), [9, 9]] : STARS.slice(0, n);
  for (const [x, y] of stars) setup[y * 19 + x] = 1;
  return new Game(g.size, { komi: g.komi ?? 7.5, setup: n ? setup : null, toMove: n ? 2 : 1 });
}
export function replay(g) {
  const game = newGame(g);
  g.moves.forEach((m) => game.play(m));
  return game;
}
/** Who played move i of a game. */
const colourOf = (g, i) => (i % 2 === 0) === !(g.give > 1) ? 1 : 2;

/** The game itself: your turn, their turn, until someone stops. */
async function run(g, alive) {
  const table = new Table(replay(g));
  table.show();
  const { game } = table;
  const them = 3 - g.me;
  show(el('div.bar', backButton(() => leave()),
    el('span.tag', el(them === 1 ? 'i.black' : 'i.white'), longName(opponents[g.opp].name))));
  const keep = (move, look) => {
    g.moves.push(move);
    if (look) g.looks[g.moves.length] = [round(look.blackWin, 3), round(look.blackLead, 1)];
    save();
  };

  while (alive()) {
    if (game.over) return passed(g, table, alive);
    if (game.toMove === g.me) {
      /* the position before your move is judged while you think, for the review */
      if (!g.looks[game.moves.length]) {
        const n = game.moves.length;
        brain.look(game, JUDGE).then((l) => {
          g.looks[n] = [round(l.blackWin, 3), round(l.blackLead, 1)];
        }).catch(() => {});
      }
      const move = await yourMove(g, table, alive);
      if (!alive()) return;
      if (move === 'resign') return finished(g, table, { won: false, how: '' }, alive);
      if (move === 'undo') {
        const n = game.toMove === g.me && game.moves.length > 1 ? 2 : 1;
        table.undo(n);
        g.moves.length = game.moves.length;
        g.looks.length = Math.min(g.looks.length, g.moves.length + 1);
        save();
        continue;
      }
      await table.move(move, { hover: true });
      keep(move);
      await notice(g, table, alive);
      if (!alive()) return;
    } else {
      const from = performance.now();
      let answer;
      try {
        answer = await choose(game, g.opp, them);
      } catch {
        await asleep();
        continue;
      }
      if (!alive()) return;
      const n = game.moves.length;
      g.looks[n] = [round(answer.look.blackWin, 3), round(answer.look.blackLead, 1)];
      const was = g.looks[n - 1];
      if (divine(g, n - 1, was ? Math.abs(was[1] - g.looks[n][1]) : null)) {
        const words = sayOver(1, el('div.big.ask', 'Move 78.'));
        setTimeout(() => hide(words), 2600);
      }
      const story = [];
      for (let i = n; i >= 0 && story.length < 3; i -= 2) {
        if (g.looks[i]) story.unshift({ win: g.looks[i][0], lead: g.looks[i][1] });
      }
      if (gives(game, them, story)) {
        return finished(g, table, { won: true, how: `${longName(opponents[g.opp].name)} gives up.` }, alive);
      }
      /* an answer in no time feels like a machine; a person takes a breath */
      const pause = 420 + Math.random() * 700 - (performance.now() - from);
      if (pause > 0) await stage.wait(pause);
      if (!alive()) return;
      await table.move(answer.move);
      keep(answer.move, answer.after);
      if (answer.move === PASS) {
        const words = sayOver(1, el('div.big.ask', 'Pass.'));
        setTimeout(() => hide(words), 1500);
      }
    }
  }
}
const round = (v, n) => Number(v.toFixed(n));

/** The engine stopped, most likely because the phone took its memory back. */
async function asleep() {
  const words = sayOver(1, el('div.big.ask', 'The opponent fell asleep.'));
  await new Promise((ok) => {
    const rows = show(slab([['Wake up', '', () => (hide(words, rows), ok())]]));
  });
}

/** The rare moments worth a word. */
async function notice(g, table, alive) {
  const { game } = table;
  if (seigen(game, g.me)) {
    const words = sayOver(0, el('div.big.ask', 'Go Seigen, 1933.'));
    setTimeout(() => hide(words), 2600);
  } else if (mirrored(game) && !g.turned) {
    g.turned = true;
    await stage.look({ turn: 180 }, 1500);
    await stage.wait(250);
    if (alive()) await stage.look({ turn: 360 }, 1500);
    stage.camera.turn = 0;
    stage.dirty();
  }
}

/** Waits for a point, a pass, giving up, or taking back. */
function yourMove(g, table, alive) {
  return new Promise((done) => {
    let rows = null;
    let words = null;
    let a = null;
    const put = (list, pair) => {
      const old = rows;
      rows = slab(list, { pair });
      if (old) {
        old.replaceWith(rows);
      } else show(rows);
    };
    const end = (value) => {
      if (a) a.stop();
      hide(rows, words);
      done(value);
    };
    const calm = () => put([
      ...(g.ranked || !g.moves.length ? [] : [['Undo', '', () => end('undo')]]),
      ['Pass', '', () => end(PASS)],
      ['Give up', '', () => {
        a.stop();
        words = sayOver(1, el('div.big.ask', 'Give up?'));
        put([['Yes', '', () => end('resign')], ['No', '', () => {
          hide(words);
          listen();
        }]], true);
      }],
    ], true);
    const confirm = g.size > 13 && state.set.confirm;
    const listen = () => {
      calm();
      let up = false;
      a = aim({
        colour: g.me, allowed: table.allowed, confirm, chosen: end,
        hovering: (p) => {
          if (!alive() || !confirm) return;
          if (p !== null && !up) {
            up = true;
            put([['Here', '', () => a.commit()]]);
          } else if (p === null && up) {
            up = false;
            calm();
          }
        },
      });
    };
    listen();
  });
}

/* ---------------------------------------------------------------- the end */

/** Both passed. You say who won first; then the dead leave the board and the area is counted. */
async function passed(g, table, alive) {
  let look = null;
  while (!look) {
    look = await brain.look(table.game, JUDGE).catch(() => null);
    if (!alive()) return;
    if (!look) await asleep();
  }
  const result = count(look, table.game);
  stage.marks = [];
  stage.look(frame(full(g.size), 72 + 150, g.size), 600);
  let guess = 0;
  await new Promise((done) => {
    const title = el('div.big.ask', 'Who won?');
    const words = sayOver(1, title);
    words.style.bottom = `${72 + safeBottom() + 78}px`;
    let rows = null;
    const line = slider((v) => {
      guess = v;
      title.textContent = scoreText(v);
      rows ||= show(slab([['That’s it', '', () => {
        hide(rows, words, line);
        done();
      }]]));
    });
    line.style.bottom = `${72 + safeBottom() + 6}px`;
    show(line);
  });
  if (!alive()) return;
  if (result.dead.length) {
    play('take', { volume: 0.5 });
    await stage.capture(result.dead, result.dead[0], g.me === 1 ? 1 : -1);
  }
  let t = 0;
  stage.marks = [territory(result.owner, table.board.stones.map((c, p) => (result.dead.includes(p) ? 0 : c)), () => t)];
  await stage.tween(1300, (k, q) => (t = q), { curve: ease.linear });
  if (!alive()) return;
  const off = Math.abs(guess - result.margin);
  const won = result.margin > 0 === (g.me === 1);
  finished(g, table, {
    won, how: off < 0.75 ? 'Your count was exact.' : `Your count was ${String(Math.round(off * 2) / 2)} off.`,
    margin: result.margin, off,
  }, alive);
}

async function finished(g, table, { won, how, margin = null, off = null }, alive) {
  state.game = null;
  const before = state.rung;
  const slips = mistakes(g);
  const mine = losses(g);
  state.games.push({
    size: g.size, opp: opponents[g.opp].name, ranked: g.ranked, me: g.me, won: won ? 1 : 0,
    margin, moves: g.moves, at: g.at, ...(g.give ? { give: g.give, komi: g.komi } : {}),
    lost: mine.length ? round(mine.reduce((s, l) => s + l, 0) / mine.length, 2) : null,
    looks: g.looks.map((l) => (l ? l[1] : null)),
  });
  if (state.games.length > 300) state.games.shift();
  if (off !== null && g.size === 19) {
    const s = state.count;
    s.n++;
    s.off = s.off === null ? off : s.off + (off - s.off) / Math.min(s.n, 12);
  }
  const already = state.broken;
  const step = g.ranked ? gameOver(won) : 0;
  const broke = state.broken && !already;
  save();
  buzz(won ? 25 : 12);
  stage.look(frame(full(g.size), 72 * (slips.length ? 2 : 1) + 106, g.size), 600);
  const words = sayOver(slips.length ? 2 : 1,
    el(margin === null ? 'div.big' : 'div.big.score', margin === null ? (won ? 'You win.' : 'You resigned.') : scoreText(margin)),
    margin === null && !how ? null : el('p', margin === null ? how : `${won ? 'You win.' : 'You lose.'} ${how}`));
  const rows = show(slab([
    ...(slips.length ? [['Look back', `${slips.length} move${slips.length > 1 ? 's' : ''}`, async () => {
      hide(words, rows);
      stage.marks = [];
      await review(g, slips, alive);
      if (alive()) leave(step ? before : null, broke);
    }]] : []),
    [broke ? 'Break the ladder' : step > 0 ? 'Climb' : 'Done', '', () => leave(step ? before : null, broke)],
  ]));
}

/** Points each of your moves lost, by the judge. */
export function losses(g) {
  const sign = g.me === 1 ? 1 : -1;
  const out = [];
  g.moves.forEach((m, i) => {
    if (colourOf(g, i) !== g.me) return;
    const a = g.looks[i];
    const b = g.looks[i + 1];
    if (a && b) out.push(Math.max(0, sign * (a[1] - b[1])));
  });
  return out;
}

/** The up to three moves that cost most, in the order they were played. */
export function mistakes(g) {
  const sign = g.me === 1 ? 1 : -1;
  const list = [];
  g.moves.forEach((m, i) => {
    if (colourOf(g, i) !== g.me || m === PASS) return;
    const a = g.looks[i];
    const b = g.looks[i + 1];
    if (!a || !b) return;
    const loss = sign * (a[1] - b[1]);
    const swing = sign * (a[0] - b[0]);
    if (loss >= 4 && swing > 0.02) list.push({ n: i, loss });
  });
  return list.sort((x, y) => y.loss - x.loss).slice(0, 3).sort((x, y) => x.n - y.n);
}
