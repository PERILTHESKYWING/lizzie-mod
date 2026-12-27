/** Lizzie's own colours and thresholds, copied from its board and graph code. */

/** Java's Color.getHSBColor. */
export function hsb(h, s, b, a = 1) {
  const f = (n) => {
    const k = (n + (h - Math.floor(h)) * 6) % 6;
    return Math.round(255 * (b - b * s * Math.max(0, Math.min(k, 4 - k, 1))));
  };
  return `rgba(${f(5)},${f(3)},${f(1)},${a})`;
}

/** How a move is judged by what its player lost in winrate or in points. */
export const RANKS = [
  { name: 'Best', colour: '#00b400', node: '#00dc00', win: 0, points: 0, dot: 0 },
  { name: 'Good', colour: '#8cca22', node: '#8cca22', win: 1, points: 0.5, dot: 0 },
  { name: 'Fair', colour: '#b4b400', node: '#b4b400', win: 3, points: 1.5, dot: 0 },
  { name: 'Inaccuracy', colour: '#c88c32', node: '#c88c32', win: 6, points: 3, dot: 2.5 },
  { name: 'Mistake', colour: '#d01013', node: '#d01013', win: 12, points: 6, dot: 3.5 },
  { name: 'Blunder', colour: '#9b1996', node: '#9b1996', win: 24, points: 12, dot: 4.5 },
];

/** What a move cost its player: {win: percent, points}, or null without analysis on both sides. */
export function loss(node) {
  const before = node.parent && node.parent.analysis;
  const after = node.analysis;
  if (!node.move || !before || !after) return null;
  const sign = node.move.colour === 1 ? 1 : -1;
  return {
    win: sign * (before.winrate - after.winrate),
    points: before.score === null || after.score === null ? null : sign * (before.score - after.score),
  };
}

/**
 * 0 (best) to 5 (blunder), or -1 without analysis. As on the desktop (MoveRankDefinition, AUTO) the points decide, and
 * the winrate only from a mistake on: in an even game a move worth half a point less can cost some percent.
 */
export function rankOf(node) {
  return rank(node, 4);
}

/** The same, but a move that cost enough winrate counts whatever the points say: for the list of problem moves. */
export function problemOf(node) {
  return rank(node, 1);
}

function rank(node, winFrom) {
  const l = loss(node);
  if (!l) return -1;
  for (let i = RANKS.length - 1; i > 0; i--) {
    if ((i >= winFrom || l.points === null) && l.win >= RANKS[i].win) return i;
    if (l.points !== null && l.points >= RANKS[i].points) return i;
  }
  return 0;
}

/** 1.8k, 12k, 1.2m: visits as Lizzie writes them. */
export function visitsText(n) {
  if (n >= 1e6) return `${(n / 1e6).toFixed(1)}m`;
  if (n >= 1e4) return `${(n / 1e3).toFixed(0)}k`;
  return n >= 1e3 ? `${(n / 1e3).toFixed(1)}k` : String(n);
}
