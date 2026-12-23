import { stage, layout, applyTheme } from './app.js';
import { home } from './home.js';
import { state, save, rankOf, RANKS, replaceState, today } from './state.js';
import { el, show, hide, clear, slab, backButton, svg } from './ui.js';
import { Table } from './table.js';
import { touch } from './input.js';
import { frame, whole } from './view.js';
import { brain } from './engine.js';
import { JUDGE } from './bot.js';
import { buzz } from './sound.js';
import { parse, write } from './sgf.js';
import { sayOver, scoreText, train } from './train.js';
import { longName, newGame, replay } from './play.js';
import { losses, mistakes } from './slips.js';
import { lookBack, mistakesOf } from './lookback.js';

const average = (list) => list.reduce((s, v) => s + v, 0) / list.length;

/** What you did, how you are doing, and the few switches. */
export function you() {
  clear();
  touch(null);
  stage.ghost = null;
  layout.onchange = null;
  const days = Object.entries(state.days).sort().slice(-60);
  const series = (key) => days.filter(([, d]) => d[key] !== undefined).map(([d, v]) => [d, v[key]]);
  const offs = days.filter(([, d]) => (d.off || []).length).map(([d, v]) => [d, average(v.off)]);
  const played = state.games.filter((g) => g.lost !== null && g.size === 19).slice(-30);
  const page = el('div.page');
  page.append(
    skill('Ladder', RANKS[state.rung], series('rung'), { step: 1, say: (v) => RANKS[Math.round(v)] }),
    skill('Reading', rankOf(state.read.r), series('read'), { step: 100, say: rankOf, go: () => train({ only: 'read' }) }),
    skill('Choosing', rankOf(state.choose.r), series('choose'), { step: 100, say: rankOf, go: () => train({ only: 'choose' }) }),
    skill('Counting', state.count.off === null ? '–' : `±${state.count.off.toFixed(1)}`, offs,
      { step: 1, down: true, say: (v) => `±${v.toFixed(1)}`, go: () => train({ only: 'count' }) }),
    skill('Lost per move', played.length ? average(played.slice(-5).map((g) => g.lost)).toFixed(1) : '–',
      played.map((g) => [g.at, g.lost]), { step: 0.5, down: true, say: (v) => v.toFixed(1) }),
    games(), switches(), thanks(),
  );
  show(page);
  show(el('div.bar', backButton(() => home())));
}

/** A name, where you stand, and the way there: drawn on board lines, one line per rank. */
function skill(name, value, points, { step, down = false, say, go = null }) {
  const number = el('div.value', value);
  const label = el('div.name', name);
  const section = el('section', el('div.row', label, number));
  if (points.length > 2) {
    const chart = line(points, { step, down });
    const reset = () => {
      number.textContent = value;
      label.textContent = name;
      chart.pick(points.length - 1);
    };
    chart.node.addEventListener('pointermove', (e) => {
      const box = chart.node.getBoundingClientRect();
      const i = Math.max(0, Math.min(points.length - 1,
        Math.round(((e.clientX - box.left) / box.width) * (points.length - 1))));
      number.textContent = say(points[i][1]);
      label.textContent = new Date(`${points[i][0]}T12:00`).toLocaleDateString('en', { day: 'numeric', month: 'long' });
      chart.pick(i);
    });
    for (const type of ['pointerup', 'pointercancel', 'pointerleave']) chart.node.addEventListener(type, reset);
    section.append(chart.node);
    const days = Math.round((new Date(points[points.length - 1][0]) - new Date(points[0][0])) / 86400000);
    if (days > 1) section.append(el('p', `${days} days ago: ${say(points[0][1])}`));
  }
  if (go) section.append(el('button.go', { onclick: go }, 'Train only this'));
  return section;
}

function line(points, { step, down }) {
  const W = innerWidth - 48;
  const H = 108;
  const v = points.map(([, y]) => y);
  let lo = Math.floor(Math.min(...v) / step) * step;
  let hi = Math.ceil(Math.max(...v) / step) * step;
  while ((hi - lo) / step < 3) {
    hi += step;
    if ((hi - lo) / step < 3 && lo >= step) lo -= step;
  }
  const every = Math.ceil((hi - lo) / step / 6) * step;
  const X = (i) => 10 + (i / (points.length - 1)) * (W - 20);
  const Y = (y) => 10 + ((down ? y - lo : hi - y) / (hi - lo)) * (H - 20);
  const lines = [];
  for (let y = lo; y <= hi + 1e-6; y += every) lines.push(`<path d="M0 ${Y(y)}H${W}"/>`);
  const node = svg(`<svg viewBox="0 0 ${W} ${H}" class="line">
    <g stroke="currentColor" stroke-width="1" opacity=".45">${lines.join('')}</g>
    <path d="M${v.map((y, i) => `${X(i).toFixed(1)} ${Y(y).toFixed(1)}`).join('L')}" fill="none"
      stroke="currentColor" stroke-width="3.5" stroke-linejoin="round" stroke-linecap="round"/>
    <circle r="9" class="end"/></svg>`, 'line');
  const end = node.querySelector('.end');
  const pick = (i) => {
    end.setAttribute('cx', X(i));
    end.setAttribute('cy', Y(v[i]));
  };
  pick(points.length - 1);
  return { node, pick };
}

/* ---------------------------------------------------------------- games */

function games() {
  const list = el('div.list');
  const more = (n) => {
    list.replaceChildren(...state.games.slice(-n).reverse().map((g) =>
      el('button', { onclick: () => showGame(g) },
        el('span', el(g.won ? 'i.won' : 'i.lost'), longName(g.opp)),
        el('span', g.margin === null ? (g.won ? 'Won' : 'Lost') : `${g.won ? 'Won' : 'Lost'} by ${Math.abs(g.margin)}`))));
    if (state.games.length > n) list.append(el('button', { onclick: () => more(n + 30) }, 'Older'));
  };
  more(6);
  const file = el('input', { type: 'file', hidden: true });
  file.onchange = () => file.files[0] && file.files[0].text().then(add, () => {});
  return el('section', el('div.name', 'Games'), list, file,
    el('button.go', { onclick: () => file.click() }, 'Add a game from a file'));
}

/** Any position of a finished game: drag sideways to walk through it. */
function showGame(g) {
  clear();
  touch(null);
  stage.marks = [];
  const table = new Table(replay(g));
  const all = table.game;
  let n = g.moves.length;
  const title = el('div.big.ask', '');
  const note = el('p', '');
  const at = (k) => {
    n = Math.max(0, Math.min(g.moves.length, k));
    table.game = all.upTo(n);
    table.show();
    const lead = g.looks && g.looks[n];
    title.textContent = n ? `Move ${n}` : 'Start';
    note.textContent = lead === null || lead === undefined ? '' : scoreText(Math.round(lead));
  };
  show(el('div.bar', backButton(() => {
    touch(null);
    stage.marks = [];
    you();
  }), el('span.tag', longName(g.opp))));
  stage.look(frame(whole(g.size), 72 + 110, g.size), 700);
  sayOver(1, title, note);
  at(n);
  const slips = g.looks ? mistakes({ ...g, looks: g.looks.map((l) => (l === null ? null : [chance(l), l])) }) : [];
  show(slab([
    ...(slips.length ? [['Look back', '', async () => {
      const mine = {};
      if (g.best) Object.assign(mine, g.best);
      clear();
      show(el('div.bar', backButton(() => (over = true, touch(null), stage.marks = [], you()))));
      let over = false;
      await lookBack(mistakesOf({ ...g, best: mine }, slips, () => !over), () => !over);
      if (!over) showGame(g);
    }]] : []),
    ['Share', '', () => share(`${g.at}-${g.opp}.sgf`, write({ ...g, set: stonesOf(newGame(g)) }), 'application/x-go-sgf')],
  ], { pair: slips.length > 0 }));
  let from = null;
  touch({
    down: (e) => (from = { x: e.x, n }),
    move: (e) => {
      if (!from) return;
      const k = from.n + Math.round((e.x - from.x) / 9);
      if (k !== n) {
        at(k);
        buzz(2);
      }
    },
    up: () => (from = null),
  });
}

/** Roughly how often a lead of so many points wins; games keep only the lead. */
const chance = (lead) => 1 / (1 + Math.exp(-lead / 8));
const stonesOf = (game) => [...game.board.stones.keys()].filter((p) => game.board.stones[p]);

async function share(name, text, type) {
  const file = new File([text], name, { type });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try {
      await navigator.share({ files: [file] });
    } catch {
      /* closed without sharing */
    }
    return;
  }
  const a = el('a', { href: URL.createObjectURL(file), download: name });
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 5000);
}

/**
 * A game from elsewhere. With analysis from the computer inside, that is used; otherwise the
 * opponent's network judges each position once, while the game plays itself out on the board.
 */
async function add(text) {
  let game;
  clear();
  const bar = show(el('div.bar', backButton(() => (over = true, you()))));
  let over = false;
  try {
    game = parse(text);
  } catch (error) {
    sayOver(1, el('div.big.ask', 'That did not open.'), el('p', `This file: ${error.message}.`));
    show(slab([['Back', '', () => you()]]));
    return;
  }
  stage.marks = [];
  const table = new Table(newGame(game));
  stage.show(new Uint8Array(game.size * game.size), game.size);
  stage.look(frame(whole(game.size), 144 + 110, game.size), 700);
  game.moves.forEach((m) => table.game.play(m));
  table.show();
  const me = await new Promise((done) => {
    const words = sayOver(2, el('div.big.ask', 'Who were you?'));
    const rows = show(slab([1, 2].map((c) => [c === 1 ? 'Black' : 'White', (game.names[c] || '').slice(0, 14), () => {
      hide(words, rows);
      done(c);
    }])));
  });
  if (over) return;
  const known = game.looks.filter(Boolean).length > game.moves.length * 0.7;
  if (!known) {
    if (!(await brain.has().catch(() => false))) {
      sayOver(1, el('div.big.ask', 'Play one game first.'), el('p', 'Then the opponent is here to look at it.'));
      show(slab([['Back', '', () => you()]]));
      return;
    }
    const words = sayOver(0, el('div.big.ask', 'Looking.'));
    const all = table.game;
    for (let n = 0; n <= game.moves.length; n++) {
      table.game = all.upTo(n);
      const l = await brain.look(table.game, JUDGE);
      if (over) return;
      game.looks[n] = [Math.round(l.blackWin * 1000) / 1000, Math.round(l.blackLead * 10) / 10];
      table.show();
    }
    hide(words);
  }
  const won = /^([BW])\+/.exec(game.result);
  const g = {
    size: game.size, komi: game.komi, opp: game.names[3 - me] || 'Unknown', ranked: false, me,
    won: won ? Number((won[1] === 'B') === (me === 1)) : 0,
    margin: won && /\d/.test(game.result) ? (won[1] === 'B' ? 1 : -1) * parseFloat(game.result.slice(2)) : null,
    moves: game.moves, at: /^\d{4}-\d\d-\d\d$/.test(game.date) ? game.date : today(), lost: null, looks: [],
  };
  g.looks = Array.from({ length: game.moves.length + 1 }, (_, n) => (game.looks[n] ? game.looks[n][1] : null));
  const mine = losses({ ...g, looks: g.looks.map((l) => (l === null ? null : [0, l])) });
  g.lost = mine.length ? Math.round(average(mine) * 100) / 100 : null;
  const slips = mistakes({ ...g, looks: Array.from(g.looks, (_, n) => game.looks[n] || null) });
  state.games.push(g);
  save();
  if (slips.length) await lookBack(mistakesOf({ ...g, best: game.best }, slips, () => !over), () => !over);
  if (!over) showGame(g);
  bar.remove();
}

/* ---------------------------------------------------------------- switches */

function switches() {
  const list = el('div.list');
  const row = (name, options, get, set) => {
    const value = el('span', options[get()]);
    list.append(el('button', {
      onclick: () => {
        const keys = Object.keys(options);
        set(keys[(keys.indexOf(String(get())) + 1) % keys.length]);
        value.textContent = options[get()];
        save();
      },
    }, el('span', name), value));
  };
  const flag = (key) => [() => String(state.set[key]), (v) => (state.set[key] = v === 'true')];
  row('Light', { evening: 'Evening', day: 'Day' }, () => (state.set.theme === 'day' ? 'day' : 'evening'), (v) => {
    state.set.theme = v;
    applyTheme();
  });
  row('Sound', { true: 'On', false: 'Off' }, ...flag('sound'));
  row('Vibration', { true: 'On', false: 'Off' }, ...flag('buzz'));
  row('On 19 × 19', { true: 'Place, then confirm', false: 'One touch' }, ...flag('confirm'));
  const file = el('input', { type: 'file', hidden: true });
  file.onchange = () => file.files[0] && file.files[0].text().then((t) => replaceState(JSON.parse(t))).catch(() => {
    file.value = '';
  });
  list.append(
    el('button', { onclick: () => share(`zheng-${today()}.json`, JSON.stringify(state), 'application/json') }, 'Save a backup'),
    el('button', { onclick: () => file.click() }, 'Load a backup'), file,
  );
  return el('section', list);
}

function thanks() {
  const minutes = Math.round(state.spent.ai / 60);
  return el('section',
    el('p', minutes < 1 ? 'Your opponent has not had to think yet.'
      : `Your opponent has thought for ${minutes < 90 ? `${minutes} minutes` : `${Math.round(minutes / 60)} hours`} in all.`),
    el('p', 'Problems by David Ormerod and An Younggil of Go Game Guru, CC BY-NC-SA. Networks from KataGo.'));
}
