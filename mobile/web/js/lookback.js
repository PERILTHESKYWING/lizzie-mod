import { stage } from './app.js';
import { state, save, remember } from './state.js';
import { el, hide } from './ui.js';
import { brain } from './engine.js';
import { JUDGE } from './bot.js';
import { newGame } from './play.js';
import { Search } from './search.js';
import { boardAfter, choice, runChoose, sayOver } from './train.js';

/**
 * Looking back at a game: the moves that cost most become questions, the costliest first. During the
 * game every position got one look, which now and then calls a good move a mistake. So each move is
 * searched before you see it, and searched further while you think about it. Against KataGo's own
 * analysis of 34 positions the best move it names is within a point of the best 97 times in 100,
 * where one look per move managed 71, and no good move was called a mistake.
 */

/** Looks before a move is called a mistake, and more while you think. */
const FIRST = 24;
const MORE = 36;
/** Moves this close to the best are good answers, in points. */
const FINE = 1.5;
/** After the first looks a move that costs less is let go; a real mistake can still look small then. */
const DOUBT = 1;
const MOST = 3;

const judge = (game) => brain.look(game, JUDGE);

/** The question at move n of a game. */
function question(g, n) {
  const item = {
    id: `m${g.at.replaceAll('-', '')}-${state.games.length}-${n}`,
    size: g.size, k: 7.5, good: FINE, film: 8, r: Math.round(state.choose.r), s: {},
    m: g.moves.slice(0, n), played: g.moves[n],
  };
  if (g.komi) item.k = g.komi;
  if (g.give > 1) item.set = [...newGame(g).board.stones.keys()].filter((p) => newGame(g).board.stones[p]);
  return item;
}

/**
 * The mistakes of a game, one at a time; the first is looked for at once, the next as
 * soon as you have answered the one before.
 * @returns next() => promise of a question, or null when there are no more
 */
export function mistakesOf(g, slips, alive) {
  const left = slips.slice();
  const find = async () => {
    while (left.length && alive()) {
      const { n } = left.shift();
      const item = question(g, n);
      /* a deep analysis from the computer beats anything the phone could work out */
      const deep = g.best && g.best[n];
      const known = deep && deep.find(([p]) => p === item.played);
      if (known) {
        item.good = 0.8;
        if (known[1] <= item.good) continue;
        item.c = keep(item, deep.slice(0, 6));
        return item;
      }
      const search = new Search(boardAfter(item, 0).game, judge, [item.played]);
      await search.more(FIRST, () => !alive());
      const mine = search.costs.find((c) => c.move === item.played);
      if (!alive() || !mine || mine.cost < DOUBT) continue;
      item.search = search;
      return item;
    }
    return null;
  };
  let coming = find().catch(() => null);
  return async () => {
    const item = await coming;
    if (item && item.search) item.c = further(item, alive);
    /* one search at a time, so that your answer is not kept waiting */
    coming = item ? Promise.resolve(item.c).then(() => item.lines).then(find).catch(() => null) : Promise.resolve(null);
    return item;
  };
}

/** Goes on looking until you answer; then the moves, with lines that may still be growing. */
async function further(item, alive) {
  const { search } = item;
  await search.more(MORE, () => !alive() || item.asked);
  const list = search.costs.slice(0, 7);
  const mine = search.costs.find((c) => c.move === item.played);
  if (mine && !list.includes(mine)) list[list.length - 1] = mine;
  const clean = keep(item, list.map((c) => [c.move, c.cost, Math.round(c.prior * 100) / 100, c.line.slice(0, 7)]));
  const lines = new Map();
  let before = Promise.resolve();
  for (const move of new Set([clean[0], clean.find(([p]) => p === item.played)])) {
    before = before.then(() => longer(search.game, move, alive)).catch(() => move[3]);
    lines.set(move, before);
  }
  item.lines = before.then(save);
  return clean.map((move) => (lines.has(move) ? [...move.slice(0, 3), lines.get(move)] : move));
}

/** A line that ended early goes on the way the judge would play. */
async function longer(game, [first, , , line], alive) {
  const g = game.upTo(game.moves.length);
  for (const p of [first, ...line]) g.play(p);
  while (line.length < 5 && alive()) {
    const { policy } = await judge(g);
    const next = policy.indexOf(Math.max(...policy));
    if (next >= g.size * g.size || g.play(next) === null) break;
    line.push(next);
  }
  return line;
}

/** It comes back in training, turned and in the other colour, without the moves leading up to it. */
function keep(item, clean) {
  const { film: _, search: __, c: ___, asked: ____, lines: _____, ...kept } = item;
  state.mine[item.id] = { ...kept, c: clean };
  const ids = Object.keys(state.mine);
  if (ids.length > 400) delete state.mine[ids[0]];
  if (!state.again[item.id]) remember(item.id, false);
  save();
  return clean;
}

/** Asks about the mistakes, one after another. */
export async function lookBack(next, alive) {
  for (let shown = 0; shown < MOST; shown++) {
    let words = null;
    const slow = setTimeout(() => alive() && (words = sayOver(0, el('div.big.ask', 'Looking.'))), 300);
    const item = await next();
    clearTimeout(slow);
    hide(words);
    if (!alive()) return;
    if (!item) {
      if (shown) return;
      stage.marks = [];
      stage.dirty();
      const none = sayOver(1, el('div.big.ask', 'No big mistakes.'));
      await choice([['Done', 1]]);
      hide(none);
      return;
    }
    if (!(await runChoose(item, alive, () => {}))) return;
  }
}
