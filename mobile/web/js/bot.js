import { BLACK } from './board.js';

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
