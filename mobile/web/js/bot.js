import { PASS } from './board.js';
import { brain } from './engine.js';
import { RANKS } from './state.js';

/**
 * The player across the board. The network predicts what a person of a given rank would play here;
 * one look and one draw from that prediction is closest to a real player of the rank. What a net
 * copies badly is reading, so from 3 dan up the drawn move is looked at once more and drawn again
 * when it simply loses something no player of that rank would lose.
 */

/** Pros of a year, for when the ranks run out. */
export const YEARS = [1846, 1933, 1985, 1997, 2016, 2023];
export const JUDGE = { profile: 'rank_9d' };

export const opponents = [...RANKS.map((name) => ({ name, profile: `rank_${name}` })),
  ...YEARS.map((year) => ({ name: String(year), profile: `proyear_${year}` }))];

/** Points a move may lose before a player this strong would see it. Infinity: never checked. */
export function patience(index) {
  const dan = index - 19;
  if (dan < 3) return Infinity;
  if (dan > 9) return 3;
  return 14 - dan * 1.2;
}

function draw(policy, dropped) {
  let top = 0;
  for (const p of policy) top = Math.max(top, p);
  const list = [];
  let sum = 0;
  policy.forEach((p, i) => {
    /* the far tail of the prediction is noise, not a person */
    if (p < 0.006 || p < top / 40 || dropped.has(i)) return;
    list.push([i, p]);
    sum += p;
  });
  if (!list.length) return null;
  let r = Math.random() * sum;
  for (const [i, p] of list) if ((r -= p) <= 0) return i;
  return list[list.length - 1][0];
}

/**
 * Chooses the opponent's move.
 * @returns {move: point or PASS, resign, look: the judge's view before the move, after: and after it}
 */
export async function choose(game, index, me, { look = brain.look } = {}) {
  const area = game.size * game.size;
  const who = opponents[index];
  const sign = me === 1 ? 1 : -1;
  const judged = await look(game, JUDGE);
  const seen = who.profile === JUDGE.profile ? judged : await look(game, { profile: who.profile });
  const latest = game.moves[game.moves.length - 1];
  const dropped = new Set();
  for (let p = 0; p < area; p++) if (game.board.fillsOwnEye(p, me)) dropped.add(p);
  /* You passed, and nothing on the board is worth more than about a point: the game is over. */
  if (latest && latest.point === PASS && (seen.policy[area] > 0.12 || settled(judged, game))) {
    return { move: PASS, look: judged };
  }
  const limit = patience(index);
  let best = null;
  for (let tries = 0; tries < 4; tries++) {
    const pick = draw(seen.policy, dropped);
    if (pick === null || pick === area) return best || { move: PASS, look: judged };
    if (limit === Infinity) return { move: pick, look: judged };
    const next = game.upTo(game.moves.length);
    next.play(pick);
    const after = await look(next, JUDGE);
    const lost = sign * (judged.blackLead - after.blackLead);
    if (!best || lost < best.lost) best = { move: pick, look: judged, after, lost };
    if (lost <= limit) return best;
    dropped.add(pick);
  }
  return best;
}

/** Whether every point already belongs to someone. */
export function settled(look, game) {
  let open = 0;
  for (const v of look.ownership) if (Math.abs(v) < 0.6) open++;
  return open <= game.size / 3;
}

/** Hopeless for three turns running, late enough: a person would stop here. */
export function gives(game, me, history) {
  const sign = me === 1 ? 1 : -1;
  if (game.moves.length < game.size * game.size * 0.25) return false;
  const recent = history.slice(-3);
  return recent.length === 3
    && recent.every((l) => (sign === 1 ? l.win : 1 - l.win) < 0.025 && sign * l.lead < -game.size * 0.6);
}

/** The finished board: dead stones, who owns each point, and Black's margin after komi. */
export function count(look, game) {
  const { board } = game;
  const area = game.size * game.size;
  const owner = new Float32Array(area);
  const dead = [];
  const seen = new Uint8Array(area);
  /* a whole group is alive or dead together */
  for (let p = 0; p < area; p++) {
    const c = board.stones[p];
    if (!c || seen[p]) continue;
    const { stones } = board.group(p);
    let sum = 0;
    for (const q of stones) {
      seen[q] = 1;
      sum += look.ownership[q];
    }
    const mine = c === 1 ? sum : -sum;
    if (mine < 0) dead.push(...stones);
    for (const q of stones) owner[q] = (c === 1) === (mine >= 0) ? 1 : -1;
  }
  let margin = -game.komi;
  for (let p = 0; p < area; p++) {
    if (!board.stones[p]) owner[p] = Math.abs(look.ownership[p]) < 0.35 ? 0 : Math.sign(look.ownership[p]);
    margin += owner[p];
  }
  return { owner, dead, margin };
}
