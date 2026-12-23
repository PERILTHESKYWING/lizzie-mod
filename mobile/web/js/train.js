import { stage, layout } from './app.js';
import { home, SESSION } from './home.js';
import { state, day, due, rate, remember, save, RANKS } from './state.js';
import { el, show, hide, clear, slab, backButton, safeBottom, svg } from './ui.js';
import { Table } from './table.js';
import { Game } from './board.js';
import { brain } from './engine.js';
import { JUDGE } from './bot.js';
import { newGame } from './play.js';
import { aim } from './aim.js';
import { touch } from './input.js';
import { frame, whole, boxOf, turned } from './view.js';
import { label, ring, territory } from './marks.js';
import { buzz, play, stoneDown } from './sound.js';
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
    const off = Math.abs((item.r ?? aimAt) - aimAt) + old + Math.random() * 60;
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
      el('i' + (i < results.length ? (results[i] ? '.yes' : results[i] === null ? '' : '.no') : i === now ? '.now' : ''))));
  drawDots(start);
  const leave = () => {
    playing++;
    touch(null);
    stage.marks = [];
    stage.ghost = null;
    home();
  };
  show(el('div.bar', backButton(leave), dots));
  /* the network that judges moves comes in quietly; until it is here, unlisted moves stay unjudged */
  brain.has().then((here) => here || brain.load()).catch(() => {});
  stage.marks = [];
  stage.sweep(360);
  await stage.wait(150);

  for (let i = start; i < SESSION && alive(); i++) {
    const kind = only || MIX[i];
    let next;
    if (back.length && !only && (i % 3 === 2 || back.length > (SESSION - i) / 2)) next = find(all, back.shift());
    else if (kind === 'count') next = pick(count, 0, 'count');
    else next = pick(all[kind], state[kind].r, kind);
    drawDots(i);
    const right = await { read: runRead, choose: runChoose, count: runCount }[next.kind](
      next.item, alive, (ok) => {
        /* the dot fills the moment the answer is known */
        results.push(ok === null ? null : ok ? 1 : 0);
        const d = day();
        d.done++;
        d.right += ok ? 1 : 0;
        d.marks = results.slice();
        save();
        drawDots(-1);
      }, { way: Math.floor(Math.random() * 8), swap: Math.random() < 0.5 });
    if (!alive() || right === undefined) return;
  }
  if (alive()) finish(results, leave, alive);
}

function find(all, id) {
  if (state.mine[id]) return { kind: 'choose', item: state.mine[id] };
  for (const kind of Object.keys(all)) {
    const item = all[kind].find((x) => x.id === id);
    if (item) return { kind, item };
  }
  return null;
}

const SAY = 178;
/** Words between the board and a slab of so many rows. */
export function sayOver(rows, ...parts) {
  const node = el('div.say', ...parts);
  node.style.bottom = `${72 * rows + safeBottom()}px`;
  return show(node);
}
const say = (...parts) => sayOver(1, ...parts);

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
  if (n === 5) return 'Half of the';
  return `${n} in 10`;
}
const groupName = (rank) => `${parseInt(rank, 10)} ${rank.endsWith('k') ? 'kyu' : 'dan'}`;
/** The rank group from the data nearest to the player: [name, share]. */
function near(shares, rating) {
  let best = null;
  for (const [rank, share] of Object.entries(shares)) {
    const off = Math.abs(RANKS.indexOf(rank) * 100 - rating);
    if (!best || off < best[2]) best = [rank, share, off];
  }
  return best;
}
/** "4 in 10 players at 3 dan find it." */
function crowd(shares, rating, verb) {
  const [rank, share] = near(shares, rating);
  const many = inTen(share);
  const one = many === 'Nearly every' || many === 'Hardly any';
  return one ? `${many} player at ${groupName(rank)} ${verb.replace(/^(\w+)/, '$1s')}.`
    : `${many} players at ${groupName(rank)} ${verb}.`;
}

/* ---------------------------------------------------------------- life and death */

async function runRead(item, alive, result) {
  const way = Math.floor(Math.random() * 8);
  const me = 1 + Math.floor(Math.random() * 2);
  const t = (p) => turned(p, way);
  const setup = new Uint8Array(361);
  item.b.forEach((p) => (setup[t(p)] = me));
  item.w.forEach((p) => (setup[t(p)] = 3 - me));
  const reach = [...item.b, ...item.w];
  const walk = (nodes) => nodes.forEach(([m, , kids]) => {
    if (m >= 0) reach.push(m);
    walk(kids || []);
  });
  walk(item.t);
  const table = Table.from(setup, me, 19, { markLast: true });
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
    let words = say(el('div.big.ask', `${NAME[me]} to ${item.goal || 'play'}`));
    let ok = null;
    let note = null;
    while (ok === null) {
      const p = await new Promise((chosen) => aim({ colour: me, allowed: table.allowed, chosen }));
      if (!alive()) return undefined;
      const node = nodes.find(([m]) => t(m) === p);
      await table.move(p, { hover: true });
      if (!node) ok = false;
      else {
        const [, good] = node;
        const kids = Array.isArray(node[2]) ? node[2] : [];
        const reply = answer(kids, good);
        note = noteOf(node) || note;
        if (!reply) ok = !!good;
        else {
          await stage.wait(300);
          await table.move(t(reply[0]));
          if (!good) {
            /* already lost: the refutation plays itself out */
            let last = reply;
            while (Array.isArray(last[2]) && last[2].length) {
              [last] = last[2];
              await stage.wait(420);
              if (!alive()) return undefined;
              await table.move(t(last[0]));
            }
            note = noteOf(last) || note;
            ok = false;
          } else if (!Array.isArray(reply[2]) || !reply[2].length) ok = true;
          else [, , nodes] = reply;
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
        : note ? inColours(note, me)
          : table.game.moves.length > 1 ? `${NAME[3 - me]} has an answer.` : 'Not the vital point.'));
    const next = await choice(ok ? [['Next', 'next']] : [['Again', 'again'], ['Show me', 'show']]);
    hide(words);
    first = false;
    if (!alive()) return undefined;
    if (next === 'next') break;
    table.undo(table.game.moves.length);
    if (next === 'show') {
      const again = await playLine(item, table, t, alive);
      if (!alive()) return undefined;
      const seen = say(el('div.big', 'Like this.'),
        el('p', again.length ? `${again.join(', ')}.` : crowd(item.s, state.read.r, 'see it at first sight')));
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

const NAME = ['', 'Black', 'White'];
const noteOf = (node) => (typeof node[node.length - 1] === 'string' ? node[node.length - 1] : null);
/** The problems are written for Black; the player may have White. */
const inColours = (text, me) =>
  me === 1 ? text : text.replace(/Black|White/g, (c) => (c === 'Black' ? 'White' : 'Black'));

/** The other side's reply: any of the good defences, the longer ones more often. */
function answer(kids, good) {
  const list = good ? kids.filter(([, g]) => g) : kids;
  if (!list.length) return kids[0];
  const weight = (n) => 1 + 2 * size(n[2]);
  let r = Math.random() * list.reduce((s, n) => s + weight(n), 0);
  return list.find((n) => (r -= weight(n)) <= 0) || list[0];
}
const size = (kids) => (Array.isArray(kids) ? kids.reduce((s, n) => s + 1 + size(n[2]), 0) : 0);

/**
 * Numbers a move. A move where an earlier one stood keeps the first number while it lasts, like in a
 * book, and comes back as words: "7 at 3".
 */
function number(marks, p, n) {
  const old = marks.find((m) => m.at === p);
  if (old) return `${n} at ${old.n}`;
  const mark = label(p, String(n), { live: true });
  Object.assign(mark, { at: p, n });
  marks.push(mark);
  return null;
}

/** Plays the solution, numbered. @returns the moves played where another one stood: "7 at 3" */
async function playLine(item, table, t, alive) {
  let nodes = item.t;
  let n = 0;
  const marks = [];
  const again = [];
  table.markLast = false;
  while (nodes && nodes.length) {
    const mine = table.toMove === table.game.first;
    /* the longest defence shows the most */
    const good = nodes.filter(([, g]) => g);
    const node = (good.length ? good : nodes).reduce((a, b) => (size(b[2]) > size(a[2]) ? b : a));
    await stage.wait(n ? 520 : 250);
    if (!alive()) return again;
    await table.move(t(node[0]));
    const twice = number(marks, t(node[0]), ++n);
    if (twice) again.push(twice);
    stage.marks = marks.slice();
    stage.dirty();
    nodes = Array.isArray(node[2]) ? node[2] : [];
    if (mine && !nodes.length) break;
  }
  table.markLast = true;
  return again;
}

/* ---------------------------------------------------------------- where to play next */

/** The position of an item, turned by `way`, colours exchanged when `swap`. */
function boardAfter(item, way, swap = false, until = item.m.length) {
  const size = item.size || 19;
  const setup = item.set ? new Uint8Array(size * size) : null;
  if (setup) item.set.forEach((p) => (setup[turned(p, way, size)] = swap ? 2 : 1));
  /* handicap: White begins; exchanged colours: the other one begins */
  const first = !!item.set !== swap ? 2 : 1;
  const game = new Game(size, { komi: swap ? -item.k : item.k, setup, toMove: first });
  for (const m of item.m.slice(0, until)) game.play(turned(m, way, size));
  return new Table(game);
}
const points = (v) => (Math.abs(v) < 0.25 ? '0' : `−${v < 9.5 ? v.toFixed(1).replace('.0', '') : Math.round(v)}`);

/**
 * What a move is worth when the item does not know it: the opponent's network looks at it and at
 * the best move. Only when the network is already on the phone.
 */
async function worth(item, game, p, best) {
  try {
    if (!(await brain.has())) return null;
    const lead = async (m) => {
      const g = game.upTo(game.moves.length);
      g.play(m);
      return (await brain.look(g, JUDGE)).blackLead;
    };
    const sign = game.toMove === 1 ? 1 : -1;
    const top = await lead(best);
    return Math.max(0, sign * (top - (await lead(p))));
  } catch {
    return null;
  }
}

/**
 * A whole-board position: where would you play?
 * item.film: how many moves are played out before it stops for you (your own games).
 */
async function runChoose(item, alive, result, { way = 0, swap = false } = {}) {
  const size = item.size || 19;
  const good = item.good || 1;
  const t = (p) => turned(p, way, size);
  const table = boardAfter(item, way, swap);
  const me = table.toMove;
  stage.look(frame(whole(size), SAY + 72, size), 800);
  await stage.wait(420);
  if (!alive()) return undefined;
  if (item.film) await film(item, table, way, swap, alive);
  else await fillBoard(table);
  if (!alive()) return undefined;
  const words = say(el('div.big.ask', `${NAME[me]} to play`), item.g ? el('p', players(item.g, swap)) : null);
  let button = null;
  const ready = Promise.resolve(item.c);
  const p = await new Promise((chosen) => {
    const a = aim({
      colour: me, allowed: table.allowed, chosen, confirm: size > 13,
      hovering: (at) => {
        if (at !== null && !button && size > 13) button = show(slab([['Here', '', () => a.commit()]]));
      },
    });
  });
  if (!alive()) return undefined;
  hide(words, button);
  await table.move(p, { hover: true });
  const list = await ready;
  if (!alive()) return undefined;
  const known = list.find(([m]) => t(m) === p);
  const before = table.game.upTo(table.game.moves.length - 1);
  const loss = known ? known[1] : !list.length ? null : await worth(item, before, p, t(list[0][0]));
  if (!alive()) return undefined;
  const ok = loss !== null && loss <= good;
  if (loss === null) result(null);
  else {
    if (!item.film) rate('choose', item.r, ok);
    if (!item.film || !ok) remember(item.id, ok);
    result(ok);
    const d = day();
    d.loss = [...(d.loss || []), Math.round(loss * 10) / 10];
  }
  buzz(ok ? 12 : 30);
  await stage.wait(260);
  /* Your stone stays; if it was not good it gets the red ring. The good moves are A, B, C. */
  const best = list.filter(([, l]) => l <= good);
  const letters = best.filter(([m]) => t(m) !== p).slice(0, 3);
  const reveal = () => {
    stage.marks = [
      ...(ok || loss === null ? [table.lastMark(p)] : [ring(p, { radius: 0.5 })]),
      ...letters.map(([m], i) => label(t(m), 'ABC'[i])),
    ];
    stage.dirty();
    /* come closer when everything that matters is in one part of the board */
    const box = boxOf([p, ...letters.map(([m]) => t(m))], size);
    const near = { x0: box.x0 - 3, y0: box.y0 - 3, x1: box.x1 + 3, y1: box.y1 + 3 };
    const close = size > 13 && Math.max(near.x1 - near.x0, near.y1 - near.y0) < 13;
    stage.look(frame(close ? clip(near, size) : whole(size), SAY + 72, size), 700);
  };
  reveal();
  const trap = list.find(([, l, h]) => l > good && h >= 0.2);
  let line;
  if (!list.length) line = 'Nobody could look at this one.';
  else if (loss === null) line = 'It is not in the list, so it does not count.';
  else if (item.played !== undefined) {
    const then = list.find(([m]) => m === item.played);
    if (t(item.played) === p) line = 'The same move as in the game.';
    else line = then ? `In the game you lost ${points(then[1]).slice(1)} here.` : '';
  } else if (ok) line = crowd(item.s, state.choose.r, 'find it');
  else if (known && known[2] >= 0.15) {
    line = `${inTen(known[2])} players choose that too.`;
  } else line = crowd(item.s, state.choose.r, 'find the best move');
  if (!ok && letters.length) line = `A is best. ${line}`;
  const verdict = ok ? (loss < 0.25 ? 'Best.' : 'Good.') : loss === null ? 'Unusual.' : `${points(loss)} points`;
  let after = say(el('div.big.score', verdict), el('p', line));
  for (;;) {
    const next = await choice(best.length ? [['Why', 'why'], ['Next', 'next']] : [['Next', 'next']]);
    if (!alive()) return undefined;
    if (next === 'next') break;
    hide(after);
    /* the answer to your move first, then what the best move leads to */
    const mine = known && !ok ? known : item.played !== undefined ? null : trap;
    for (const [move, title] of [
      [mine, mine === known ? 'After yours' : 'The tempting move'], [best[0], 'The best move'],
    ]) {
      const pv = move && (await Promise.resolve(move[3]));
      if (!pv || !pv.length) continue;
      const scene = boardAfter(item, way, swap);
      scene.markLast = false;
      scene.show();
      const around = boxOf([move[0], ...pv].filter((m) => m >= 0).map(t), size);
      stage.look(frame(clip({ x0: around.x0 - 2, y0: around.y0 - 2, x1: around.x1 + 2, y1: around.y1 + 2 }, size), SAY + 72, size), 600);
      const head = say(el('div.big.ask', title),
        el('p', move[1] <= good ? 'Keeps everything.' : `Costs ${points(move[1]).slice(1)} points.`));
      const marks = [];
      const again = [];
      for (const [i, m] of [move[0], ...pv].entries()) {
        await stage.wait(i ? 430 : 350);
        if (!alive()) return undefined;
        if (!(await scene.move(t(m), { volume: 0.6 }))) break;
        const twice = m >= 0 && number(marks, t(m), i + 1);
        if (twice) again.push(twice);
        stage.marks = marks.slice();
        stage.dirty();
      }
      if (again.length) head.lastChild.textContent = `${again.join(', ')}.`;
      const go = await choice([['Go on', 1]]);
      hide(head);
      if (!alive() || !go) return undefined;
    }
    table.show();
    reveal();
    after = say(el('div.big.score', verdict), el('p', line));
  }
  hide(after);
  stage.marks = [];
  stage.sweep(380);
  await stage.wait(200);
  return true;
}

/** A box kept on the board, and never so small that the stones around it are lost. */
function clip(box, size) {
  const grow = (a, b) => {
    const more = Math.max(0, 11 - (b - a)) / 2;
    let lo = a - more;
    let hi = b + more;
    if (lo < 0) [lo, hi] = [0, Math.min(size - 1, hi - lo)];
    if (hi > size - 1) [lo, hi] = [Math.max(0, lo - (hi - size + 1)), size - 1];
    return [lo, hi];
  };
  const [x0, x1] = grow(box.x0, box.x1);
  const [y0, y1] = grow(box.y0, box.y1);
  return { x0, y0, x1, y1 };
}

/** "Black – White, 2025": who sat here; the other way round when the colours are exchanged. */
const players = (g, swap) => (swap ? g.replace(/^(.*) – (.*), (\d+)$/, '$2 – $1, $3') : g);

/** The moves before the moment, at the pace of a hand, slowing down until it is your turn. */
async function film(item, table, way, swap, alive) {
  const n = item.m.length;
  const from = Math.max(0, n - item.film);
  const scene = boardAfter(item, way, swap, from);
  stage.size = item.size || 19;
  scene.show();
  for (let i = from; i < n; i++) {
    const left = n - i;
    await stage.wait(left > 4 ? 170 : 170 + (5 - left) * 130);
    if (!alive()) return;
    await scene.move(turned(item.m[i], way, stage.size), { volume: 0.5 + 0.5 * (1 - left / item.film) });
  }
  table.show();
}

/* ---------------------------------------------------------------- your own games */

/** Turns the moves that cost most into questions, one after another, right after the game. */
export async function review(g, slips, alive) {
  const items = slips.map(({ n }) => {
    const item = {
      id: `m${g.at.replaceAll('-', '')}-${state.games.length}-${n}`,
      size: g.size, k: 7.5, good: 1.5, film: 8, r: Math.round(state.choose.r), s: {},
      m: g.moves.slice(0, n), played: g.moves[n],
    };
    if (g.komi) item.k = g.komi;
    if (g.give > 1) item.set = [...newGame(g).board.stones.keys()].filter((p) => newGame(g).board.stones[p]);
    /* a deep analysis from the computer beats anything the phone could work out */
    const deep = g.best && g.best[n];
    if (deep && deep.some(([p]) => p === item.played)) item.deep = deep;
    return item;
  });
  /* the network prepares the answers while you think about the first question */
  let queue = Promise.resolve();
  for (const item of items) {
    queue = queue.then(() => alive() && prepare(item)).catch(() => []);
    item.c = queue.then((list) => list || []);
  }
  for (const item of items) {
    const done = await runChoose(item, alive, () => {});
    if (!alive() || !done) return;
  }
}

/** The best few moves here with what each costs, and how the best and the played one go on. */
async function prepare(item) {
  if (item.deep) return keepItem({ ...item, good: 0.8 }, item.deep.slice(0, 6));
  const { game } = boardAfter(item, 0);
  const sign = game.toMove === 1 ? 1 : -1;
  const here = await brain.look(game, JUDGE);
  const top = [...here.policy.entries()]
    .filter(([p, v]) => p < item.size * item.size && v > 0.02)
    .sort((a, b) => b[1] - a[1]).slice(0, 5).map(([p]) => p);
  if (!top.includes(item.played)) top.push(item.played);
  const list = [];
  for (const p of top) {
    const g = game.upTo(game.moves.length);
    if (!g.play(p)) continue;
    const look = await brain.look(g, JUDGE);
    list.push([p, sign * look.blackLead, here.policy[p], [], g, look]);
  }
  const best = Math.max(...list.map((c) => c[1]));
  list.forEach((c) => (c[1] = Math.round((best - c[1]) * 10) / 10));
  list.sort((a, b) => a[1] - b[1]);
  for (const c of new Set([list[0], list.find(([p]) => p === item.played)])) {
    let [, , , pv, g, look] = c;
    for (let i = 0; i < 5; i++) {
      let next = 0;
      look.policy.forEach((v, p) => v > look.policy[next] && (next = p));
      if (next >= item.size * item.size || !g.play(next)) break;
      pv.push(next);
      if (i < 4) look = await brain.look(g, JUDGE);
    }
  }
  return keepItem(item, list.map(([p, l, h, pv]) => [p, l, Math.round(h * 100) / 100, pv]));
}

/** It comes back in training, turned and in the other colour, without the moves leading up to it. */
function keepItem(item, clean) {
  const { film: _, deep: __, c: ___, ...kept } = item;
  state.mine[item.id] = { ...kept, c: clean };
  const ids = Object.keys(state.mine);
  if (ids.length > 400) delete state.mine[ids[0]];
  if (!state.again[item.id]) remember(item.id, false);
  save();
  return clean;
}

/** A whole game position appears in the order it was played, sped up to under a second. */
async function fillBoard(table) {
  stage.size = table.game.size;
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

export const scoreText = (v) =>
  Math.abs(v) < 0.25 ? 'Even' : `${v > 0 ? 'Black' : 'White'} +${Math.abs(v).toFixed(1).replace('.0', '')}`;

async function runCount(item, alive, result) {
  const way = Math.floor(Math.random() * 8);
  const lead = item.v;
  const table = boardAfter(item, way);
  stage.look(frame(whole(19), SAY + 72), 800);
  await stage.wait(420);
  if (!alive()) return undefined;
  await fillBoard(table);
  touch(null);
  let guess = 0;
  const title = el('div.big.ask', 'Who is ahead?');
  const words = say(title, el('p', `${NAME[table.toMove]} to play, komi ${item.k}.`));
  words.style.bottom = `${72 + safeBottom() + 78}px`;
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
  const off = Math.abs(lead - guess);
  const ok = off <= 4.5 && (Math.sign(lead) === Math.sign(guess) || off <= 2.5);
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
    el('div.big.score', scoreText(lead)),
    el('p', off < 0.75 ? 'You said exactly that.' : `You were ${off.toFixed(1).replace('.0', '')} off. Usually ${s.off.toFixed(1)}.`),
    item.g ? el('p', item.g) : null);
  await choice([['Next', 1]]);
  if (!alive()) return undefined;
  hide(after);
  stage.marks = [];
  stage.sweep(380);
  await stage.wait(200);
  return true;
}

/** A stone on a line, from White +40 to Black +40; finer near the middle. */
export function slider(changed) {
  const W = innerWidth;
  const middle = W / 2;
  const reach = W / 2 - 58;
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
    <circle cx="${middle - reach - 20}" cy="42" r="10" fill="#15120d" stroke="currentColor" stroke-width="2"/>
    <circle cx="${middle + reach + 20}" cy="42" r="10" fill="#f8f2e4"/>
    <circle class="stone" cx="${middle}" cy="42" r="21" fill="#b9b2a2" stroke="currentColor" stroke-width="2.5"/>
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

/** Twelve answers, twelve stones up the middle of the board: black where you saw it. */
async function finish(results, leave, alive) {
  const right = results.filter(Boolean).length;
  const missed = results.filter((ok) => ok === 0).length;
  const days = Object.entries(state.days).sort();
  const before = days.length > 1 ? days[Math.max(0, days.length - 8)][1] : null;
  const change = before ? (state.read.r - before.read) / 100 : 0;
  stage.stones = [];
  stage.at.clear();
  await stage.look({ x: 7.6, y: 10.4, span: 8.6, tilt: 60, turn: 45, cx: 0.5, cy: 0.5 }, 900);
  if (!alive()) return;
  for (const [i, ok] of results.slice(-SESSION).map((v) => v !== 0).entries()) {
    stage.place((15 - i) * 19 + 3 + i, ok ? 1 : 2, {
      from: 2.4, length: 170, landed: () => stoneDown(ok ? 0.8 : 0.35),
    });
    await stage.wait(105);
  }
  await stage.wait(320);
  if (!alive()) return;
  const words = show(el('div.rank.sum', el('div.big', `${right} of ${results.length}`),
    el('p', missed ? `${missed === 1 ? 'One comes' : `${missed} come`} back tomorrow.` : 'Nothing left over.'),
    change >= 0.2 ? el('p', `Reading is up ${change.toFixed(1)} ranks this week.`) : null));
  const next = await choice([['More', 'more'], ['Done', 'done']]);
  hide(words);
  if (!alive()) return;
  if (next === 'more') {
    day().marks = [];
    train();
  } else leave();
}
