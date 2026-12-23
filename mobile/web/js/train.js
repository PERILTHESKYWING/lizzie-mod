import { stage, layout } from './app.js';
import { home, SESSION } from './home.js';
import { state, day, due, rate, remember, save, rankOf, RANKS } from './state.js';
import { el, show, hide, clear, slab, backButton, safeBottom, svg } from './ui.js';
import { Table } from './table.js';
import { aim } from './aim.js';
import { touch } from './input.js';
import { frame, whole, boxOf, turned } from './view.js';
import { cost, label, territory } from './marks.js';
import { buzz, play } from './sound.js';
import { ease } from './stage.js';

const packs = {};
async function pack(name) {
  packs[name] ||= fetch(`data/${name}.json`).then((r) => r.json());
  return packs[name];
}

/* A sitting mixes the three skills so none goes stale: reading, choosing, counting. */
const MIX = ['read', 'choose', 'read', 'count', 'read', 'choose', 'read', 'choose', 'read', 'count',
  'choose', 'read'];

/** Something new near the player's level, a little below it so most tries succeed. */
function pick(items, rating, tag) {
  const aimAt = rating - 60 + (Math.random() - 0.5) * 260;
  let best = null;
  let closest = Infinity;
  for (const item of items) {
    const seen = state.seen[item.id];
    const old = seen ? 500 + 900 / (1 + daysAgo(seen[0]) / 20) : 0;
    const off = Math.abs(item.r - aimAt) + old + Math.random() * 60;
    if (off < closest && !state.again[item.id]) [closest, best] = [off, item];
  }
  return { kind: tag, item: best || items[Math.floor(Math.random() * items.length)] };
}
const daysAgo = (d) => (Date.now() - new Date(d).getTime()) / 86400000;

let playing = 0;

export async function train({ only = null } = {}) {
  const run = ++playing;
  const alive = () => run === playing;
  clear();
  layout.onchange = null;
  const [read, choose, count] = await Promise.all(['read', 'choose', 'count'].map(pack));
  const all = { read, choose, count };
  const back = due().filter((id) => find(all, id));
  const start = day().done % SESSION;
  const results = new Array(start).fill(null).map((_, i) => (day().marks || [])[i] ?? 1);
  const dots = el('div.dots');
  const drawDots = (now) =>
    dots.replaceChildren(...Array.from({ length: SESSION }, (_, i) =>
      el('i' + (i < results.length ? (results[i] ? '.yes' : '.no') : i === now ? '.now' : ''))));
  drawDots(start);
  const leave = () => {
    playing++;
    touch(null);
    stage.marks = [];
    stage.ghost = null;
    home();
  };
  show(el('div.bar', backButton(leave), dots));
  stage.marks = [];
  stage.sweep(360);
  await stage.wait(150);

  for (let i = start; i < SESSION && alive(); i++) {
    const kind = only || MIX[i];
    let next;
    if (back.length && i % 3 === 2) next = find(all, back.shift());
    else if (kind === 'count') next = pick(count, 0, 'count');
    else next = pick(all[kind], state[kind].r, kind);
    drawDots(i);
    const right = await { read: runRead, choose: runChoose, count: runCount }[next.kind](
      next.item, alive, () => {
        /* the dot fills the moment the answer is known */
      }, (ok) => {
        results.push(ok ? 1 : 0);
        const d = day();
        d.done++;
        d.right += ok ? 1 : 0;
        d.marks = results.slice();
        save();
        drawDots(-1);
      });
    if (!alive() || right === undefined) return;
  }
  if (alive()) finish(results, leave, alive);
}

function find(all, id) {
  for (const kind of Object.keys(all)) {
    const item = all[kind].find((x) => x.id === id);
    if (item) return { kind, item };
  }
  return null;
}

const SAY = 178;
/** Words between the board and the slab. */
function say(...parts) {
  const node = el('div.say', ...parts);
  node.style.bottom = `${72 + safeBottom() + 18}px`;
  return show(node);
}

const choice = (rows) =>
  new Promise((done) => {
    const node = show(slab(rows.map(([name, value]) => [name, '', () => {
      hide(node);
      done(value);
    }]), { pair: rows.length > 1 }));
  });

/** "3 in 10": the way people say a share. */
function inTen(share) {
  if (share >= 0.95) return 'Nearly every';
  if (share < 0.05) return 'Hardly any';
  if (share < 0.095) return '1 in 15';
  const n = Math.max(1, Math.round(share * 10));
  if (n === 5) return 'Half of all';
  return `${n} in 10`;
}
const groupName = (rank) => {
  const names = ['', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten'];
  const n = parseInt(rank, 10);
  return `${names[n] || n}-${rank.endsWith('k') ? 'kyus' : 'dans'}`;
};
/** The rank group from the data nearest to the player: [name, share]. */
function near(shares, rating) {
  let best = null;
  for (const [rank, share] of Object.entries(shares)) {
    const off = Math.abs(RANKS.indexOf(rank) * 100 - rating);
    if (!best || off < best[2]) best = [rank, share, off];
  }
  return best;
}
function crowd(shares, rating, verb) {
  const [rank, share] = near(shares, rating);
  const many = inTen(share);
  const who = many === 'Nearly every' || many === 'Hardly any'
    ? groupName(rank).slice(0, -1) : groupName(rank);
  return `${many} ${who} ${verb}.`.replace(/(kyu|dan) (play|see|start)/, '$1 $2s');
}

/* ---------------------------------------------------------------- life and death */

async function runRead(item, alive, _, result) {
  const way = Math.floor(Math.random() * 8);
  const t = (p) => turned(p, way);
  const setup = new Uint8Array(361);
  item.b.forEach((p) => (setup[t(p)] = 1));
  item.w.forEach((p) => (setup[t(p)] = 2));
  const reach = [...item.b, ...item.w];
  const walk = (nodes) => nodes.forEach(([m, , kids]) => {
    if (m >= 0) reach.push(m);
    walk(kids || []);
  });
  walk(item.t);
  const table = Table.from(setup, 1, 19, { markLast: true });
  stage.look(frame(boxOf(reach.map(t)), SAY + 72), 800);
  await stage.wait(420);
  if (!alive()) return undefined;
  stage.size = 19;
  stage.stones = [];
  stage.at.clear();
  let clicks = 0;
  await stage.deal(setup, { landed: (i, n) => i % Math.ceil(n / 6) === 0 && clicks++ < 6 && play('stone', { volume: 0.25 }) });

  let first = true;
  for (;;) {
    let nodes = item.t;
    let words = say(el('div.big.ask', 'Black to play'));
    let ok = null;
    while (ok === null) {
      const p = await new Promise((chosen) => aim({ colour: 1, allowed: table.allowed, chosen }));
      if (!alive()) return undefined;
      const node = nodes.find(([m]) => t(m) === p);
      await table.move(p, { hover: true });
      if (!node) ok = false;
      else {
        const [, good, kids] = node;
        const reply = (kids || []).find(([, g]) => (good ? g : true)) || (kids || [])[0];
        if (!reply) ok = !!good;
        else {
          await stage.wait(300);
          await table.move(t(reply[0]));
          if (!good) {
            /* already lost: the refutation plays itself out */
            let rest = reply[2] || [];
            while (rest.length) {
              await stage.wait(420);
              if (!alive()) return undefined;
              await table.move(t(rest[0][0]));
              rest = rest[0][2] || [];
            }
            ok = false;
          } else if (!(reply[2] || []).length) ok = true;
          else nodes = reply[2];
        }
      }
    }
    if (!alive()) return undefined;
    hide(words);
    if (first) {
      rate('read', item.r, ok);
      remember(item.id, ok);
      result(ok);
    }
    buzz(ok ? 12 : 30);
    await stage.wait(160);
    words = say(
      el('div.big', ok ? 'Yes.' : 'No.'),
      el('p', ok || !first
        ? crowd(item.s, state.read.r, 'see it at first sight')
        : table.game.moves.length > 1 ? 'White has an answer.' : 'That isn’t the point.'));
    const next = await choice(ok ? [['Next', 'next']] : [['Again', 'again'], ['Show me', 'show']]);
    hide(words);
    first = false;
    if (!alive()) return undefined;
    if (next === 'next') break;
    table.undo(table.game.moves.length);
    if (next === 'show') {
      await playLine(item, table, t, alive);
      if (!alive()) return undefined;
      const seen = say(el('div.big', 'So.'), el('p', crowd(item.s, state.read.r, 'see it at first sight')));
      const then = await choice([['Try it', 'again'], ['Next', 'next']]);
      hide(seen);
      if (!alive()) return undefined;
      if (then === 'next') break;
      table.undo(table.game.moves.length);
    }
  }
  stage.marks = [];
  stage.sweep(380);
  await stage.wait(200);
  return true;
}

/** Plays the solution, numbered. */
async function playLine(item, table, t, alive) {
  let nodes = item.t;
  let n = 0;
  const marks = [];
  table.markLast = false;
  while (nodes && nodes.length) {
    const black = table.toMove === 1;
    const node = nodes.find(([, good]) => good) || nodes[0];
    await stage.wait(n ? 520 : 250);
    if (!alive()) return;
    await table.move(t(node[0]));
    marks.push(label(t(node[0]), String(++n)));
    stage.marks = marks.slice();
    stage.dirty();
    nodes = node[2];
    if (black && !(nodes || []).length) break;
  }
  table.markLast = true;
}

/* ---------------------------------------------------------------- where to play next */

function boardAfter(item, way) {
  const table = new Table(new (Table.from(new Uint8Array(361), 1).game.constructor)(19, { komi: item.k }));
  for (const m of item.m) table.game.play(turned(m, way));
  return table;
}
const points = (v) => (Math.abs(v) < 0.25 ? '0' : `−${v < 9.5 ? v.toFixed(1).replace('.0', '') : Math.round(v)}`);

async function runChoose(item, alive, _, result) {
  const way = Math.floor(Math.random() * 8);
  const t = (p) => turned(p, way);
  const table = boardAfter(item, way);
  const me = table.toMove;
  stage.look(frame(whole(19), SAY + 72), 800);
  await stage.wait(420);
  if (!alive()) return undefined;
  await fillBoard(table);
  const words = say(el('div.big.ask', `${me === 1 ? 'Black' : 'White'} to play`));
  let button = null;
  const p = await new Promise((chosen) => {
    const a = aim({
      colour: me, allowed: table.allowed, chosen, confirm: true,
      hovering: (at) => {
        if (at !== null && !button) button = show(slab([['Here', '', () => a.commit()]]));
      },
    });
  });
  if (!alive()) return undefined;
  hide(words, button);
  await table.move(p, { hover: true });
  const known = item.c.find(([m]) => t(m) === p);
  const loss = known ? known[1] : null;
  const ok = loss !== null && loss <= 0.6;
  rate('choose', item.r, ok);
  remember(item.id, ok);
  result(ok);
  buzz(ok ? 12 : 30);
  const d = day();
  d.loss = [...(d.loss || []), loss === null ? 6 : loss];
  await stage.wait(260);
  const best = item.c.filter(([, l]) => l <= 0.6);
  let grown = 0;
  const reveal = () => {
    const list = item.c.slice(0, 5).map(([m, l]) =>
      cost(t(m), points(l), { best: l <= 0.6, mine: t(m) === p, grow: () => grown }));
    if (!known) list.push(cost(p, '?', { mine: true, grow: () => grown }));
    stage.marks = list;
    return stage.tween(260, (k) => (grown = k), { curve: ease.out });
  };
  reveal();
  const share = near(item.s, state.choose.r);
  const trap = item.c.find(([, l, h]) => l > 0.6 && h >= 0.2);
  let line;
  if (ok) line = crowd(item.s, state.choose.r, 'find it');
  else if (known && known[2] >= 0.15) line = `${inTen(known[2])} ${groupName(share[0])} play there too.`;
  else line = crowd(item.s, state.choose.r, 'find the best move');
  let words2 = say(
    el('div.big', ok ? (loss < 0.25 ? 'Best.' : 'Good.') : known ? `${points(loss)} points` : 'No.'),
    el('p', line));
  for (;;) {
    const next = await choice([['Why', 'why'], ['Next', 'next']]);
    if (!alive()) return undefined;
    if (next === 'next') break;
    hide(words2);
    /* the answer to your move first, then what the best move leads to */
    const mine = known && !ok ? known : trap;
    for (const [move, title] of [[mine, mine === known ? 'After yours' : 'The tempting move'], [best[0], 'The best move']]) {
      if (!move || !move[3] || !move[3].length) continue;
      const scene = boardAfter(item, way);
      scene.markLast = false;
      scene.show();
      const head = say(el('div.big.ask', title),
        el('p', move[1] <= 0.6 ? 'Keeps everything.' : `Costs ${points(move[1]).slice(1)} points.`));
      const marks = [];
      for (const [i, m] of [move[0], ...move[3]].entries()) {
        await stage.wait(i ? 430 : 350);
        if (!alive()) return undefined;
        if (!(await scene.move(t(m), { volume: 0.6 }))) break;
        marks.push(label(t(m), String(i + 1)));
        stage.marks = marks.slice();
        stage.dirty();
      }
      const go = await choice([['Go on', 1]]);
      hide(head);
      if (!alive() || !go) return undefined;
    }
    table.show();
    reveal();
    words2 = say(el('div.big', ok ? 'Best.' : known ? `${points(loss)} points` : 'No.'), el('p', line));
  }
  hide(words2);
  stage.marks = [];
  stage.sweep(380);
  await stage.wait(200);
  return true;
}

/** A whole game position appears in the order it was played, sped up to under a second. */
async function fillBoard(table) {
  stage.size = 19;
  stage.stones = [];
  stage.at.clear();
  const n = table.game.moves.length;
  const now = table.board.stones;
  const order = new Map();
  table.game.moves.forEach((m, i) => m.point >= 0 && now[m.point] && order.set(m.point, i));
  const list = [...order.entries()].sort((a, b) => a[1] - b[1]).map(([p]) => p);
  const jobs = list.map((p, i) => {
    const stone = stage.make(p, now[p], { z: 1, alpha: 0 });
    stage.at.set(p, stone);
    stage.stones.push(stone);
    return stage.tween(120, (k, q) => {
      stone.z = 1 - k;
      stone.alpha = Math.min(1, q * 3);
    }, { curve: ease.in, delay: (i / list.length) * 620 });
  });
  for (let i = 0; i < 5; i++) setTimeout(() => play('stone', { volume: 0.18 }), i * 130 + 60);
  await Promise.all(jobs);
  const latest = table.game.moves[n - 1];
  if (latest) stage.marks = [table.lastMark(latest.point)];
  stage.dirty();
}

/* ---------------------------------------------------------------- who is ahead */

const scoreText = (v) =>
  Math.abs(v) < 0.25 ? 'Even' : `${v > 0 ? 'Black' : 'White'} +${Math.abs(v).toFixed(1).replace('.0', '')}`;

async function runCount(item, alive, _, result) {
  const way = Math.floor(Math.random() * 8);
  const table = boardAfter(item, way);
  stage.look(frame(whole(19), SAY + 72), 800);
  await stage.wait(420);
  if (!alive()) return undefined;
  await fillBoard(table);
  touch(null);
  let guess = 0;
  const title = el('div.big.ask', 'Who is ahead?');
  const words = say(title);
  words.style.bottom = `${72 + safeBottom() + 96}px`;
  const slide = slider((v) => {
    guess = v;
    title.textContent = scoreText(v);
    if (!button) button = show(slab([['That’s it', '', () => settle()]]));
  });
  slide.style.bottom = `${72 + safeBottom() + 6}px`;
  show(slide);
  let button = null;
  let settle;
  await new Promise((done) => (settle = done));
  if (!alive()) return undefined;
  hide(button, slide, words);
  const off = Math.abs(item.v - guess);
  const ok = off <= 4.5 && (Math.sign(item.v) === Math.sign(guess) || Math.abs(item.v - guess) <= 2.5);
  const s = state.count;
  s.n++;
  s.off = s.off === null ? off : s.off + (off - s.off) / Math.min(s.n, 12);
  const d = day();
  d.off = [...(d.off || []), Math.round(off * 10) / 10];
  remember(item.id, ok);
  result(ok);
  buzz(ok ? 12 : 30);
  const owner = new Float32Array(361);
  item.o.forEach((v, p) => (owner[turned(p, way)] = v / 9));
  let t = 0;
  stage.marks = [territory(owner, table.board.stones, () => t)];
  stage.tween(1100, (k, q) => (t = q), { curve: ease.linear });
  await stage.wait(500);
  const after = say(
    el('div.big', scoreText(item.v)),
    el('p', off < 0.75 ? 'You said exactly that.' : `You were ${off.toFixed(1).replace('.0', '')} off. Usually ${s.off.toFixed(1)}.`));
  await choice([['Next', 1]]);
  if (!alive()) return undefined;
  hide(after);
  stage.marks = [];
  stage.sweep(380);
  await stage.wait(200);
  return true;
}

/** A stone on a line, from White +40 to Black +40; finer near the middle. */
function slider(changed) {
  const W = innerWidth;
  const middle = W / 2;
  const reach = W / 2 - 44;
  const toX = (v) => middle - Math.sign(v) * Math.sqrt(Math.abs(v) / 40) * reach;
  const toV = (x) => {
    const u = Math.max(-1, Math.min(1, (middle - x) / reach));
    const v = Math.sign(u) * u * u * 40;
    return Math.abs(v) < 10 ? Math.round(v * 2) / 2 : Math.round(v);
  };
  const ticks = [-40, -20, -10, -5, 0, 5, 10, 20, 40];
  const node = el('div.slide', svg(`<svg viewBox="0 0 ${W} 84">
    <g stroke="currentColor" stroke-width="2.5">
      <path d="M${middle - reach} 42H${middle + reach}"/>
      ${ticks.map((v) => `<path d="M${toX(v)} ${v ? 34 : 26}V${v ? 50 : 58}"/>`).join('')}
    </g>
    <circle class="stone" cx="${middle}" cy="42" r="21" fill="#b9b2a2"/>
  </svg>`));
  const stone = node.querySelector('.stone');
  let value = 0;
  const move = (e) => {
    const v = toV(e.clientX);
    if (v !== value || e.type === 'pointerdown') {
      if (v !== value) buzz(3);
      value = v;
      stone.setAttribute('cx', toX(v));
      stone.setAttribute('fill', v > 0 ? '#15120d' : v < 0 ? '#f8f2e4' : '#b9b2a2');
      changed(v);
    }
  };
  node.addEventListener('pointerdown', (e) => {
    node.setPointerCapture(e.pointerId);
    move(e);
  });
  node.addEventListener('pointermove', (e) => node.hasPointerCapture(e.pointerId) && move(e));
  return node;
}

/* ---------------------------------------------------------------- the end of a sitting */

async function finish(results, leave, alive) {
  const right = results.filter(Boolean).length;
  const days = Object.entries(state.days).sort();
  const before = days.length > 1 ? days[Math.max(0, days.length - 8)][1] : null;
  const change = before ? Math.round((state.read.r - before.read) / 10) / 10 : 0;
  stage.look({ x: 9, y: 9, span: 14, tilt: 48, turn: 45, cy: 0.42 }, 900);
  await stage.wait(300);
  if (!alive()) return;
  const words = say(
    el('div.big', `${right} of ${results.length}`),
    el('p', change > 0.15
      ? `Reading: ${rankOf(state.read.r)}, up ${change.toFixed(1)} ranks this week.`
      : `Reading: ${rankOf(state.read.r)}.`));
  const next = await choice([['More', 'more'], ['Done', 'done']]);
  hide(words);
  if (!alive()) return;
  if (next === 'more') {
    day().marks = [];
    train();
  } else leave();
}
