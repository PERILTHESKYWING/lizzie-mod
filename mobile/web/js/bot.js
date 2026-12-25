import { BLACK, PASS } from './board.js';

/**
 * The human-like opponent. The HumanSL network predicts what a person of a given rank would play;
 * one draw from that prediction is closest to a real player of the rank. What a network copies badly
 * is reading, so from 3 dan up the drawn move is looked at once more and drawn again when it simply
 * loses something no player of that rank would lose.
 */

export const RANKS = [...Array.from({ length: 20 }, (_, i) => `${20 - i}k`),
  ...Array.from({ length: 9 }, (_, i) => `${i + 1}d`)];
const JUDGE = { profile: 'rank_9d' };

/** Points a move may lose before a player this strong would see it. Infinity: never checked. */
export function patience(rank) {
  const dan = rank.endsWith('d') ? parseInt(rank, 10) : 0;
  return dan < 3 ? Infinity : 14 - dan * 1.2;
}

function draw(policy, dropped) {
  const top = Math.max(...policy);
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
 * Chooses the move of a player of this rank.
 * @param look (position, {profile}) => promise of a look with the human network
 * @returns {move, look: a strong player's view before the move}
 */
export async function choose(position, rank, look) {
  const { size, board, toMove, moves } = position;
  const area = size * size;
  const sign = toMove === BLACK ? 1 : -1;
  const profile = `rank_${rank}`;
  const judged = await look(position, JUDGE);
  const seen = profile === JUDGE.profile ? judged : await look(position, { profile });
  const latest = moves[moves.length - 1];
  const dropped = new Set();
  for (let p = 0; p < area; p++) if (board.fillsOwnEye(p, toMove)) dropped.add(p);
  /* You passed, and nothing on the board is worth more than about a point: the game is over. */
  if (latest && latest.point === PASS && (seen.policy[area] > 0.12 || settled(judged, size))) {
    return { move: PASS, look: judged };
  }
  const limit = patience(rank);
  let best = null;
  for (let tries = 0; tries < 4; tries++) {
    const pick = draw(seen.policy, dropped);
    if (pick === null || pick === area) return best || { move: PASS, look: judged };
    if (limit === Infinity) return { move: pick, look: judged };
    const next = position.play(pick);
    if (next) {
      const after = await look(next, JUDGE);
      const lost = sign * (judged.blackLead - after.blackLead);
      if (!best || lost < best.lost) best = { move: pick, look: judged, lost };
      if (lost <= limit) return best;
    }
    dropped.add(pick);
  }
  return best;
}

/** Whether every point already belongs to someone. */
export function settled(look, size) {
  let open = 0;
  for (const v of look.ownership) if (Math.abs(v) < 0.6) open++;
  return open <= size / 3;
}

/** Hopeless for three turns running, late enough: a person would stop here. looks: {win, lead} of Black. */
export function gives(size, played, colour, looks) {
  const sign = colour === BLACK ? 1 : -1;
  if (played < size * size * 0.25) return false;
  const recent = looks.slice(-3);
  return recent.length === 3
    && recent.every((l) => (sign === 1 ? l.win : 1 - l.win) < 0.025 && sign * l.lead < -size * 0.6);
}

/**
 * The finished board: dead stones, who owns each point, and Black's margin after komi, by area or
 * by territory (points plus prisoners).
 */
export function count(ownership, board, komi, territory = false) {
  const area = board.size * board.size;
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
      sum += ownership[q];
    }
    const mine = c === BLACK ? sum : -sum;
    if (mine < 0) dead.push(...stones);
    for (const q of stones) owner[q] = (c === BLACK) === (mine >= 0) ? 1 : -1;
  }
  let margin = -komi;
  for (let p = 0; p < area; p++) {
    const c = board.stones[p];
    if (!c) owner[p] = Math.abs(ownership[p]) < 0.35 ? 0 : Math.sign(ownership[p]);
    /* by territory a dead stone counts twice, for the point and as a prisoner; a live one not at all */
    if (!territory || !c) margin += owner[p];
    else if ((c === BLACK) !== owner[p] > 0) margin += 2 * owner[p];
  }
  if (territory) margin += board.taken[1] - board.taken[2];
  return { owner, dead, margin };
}
