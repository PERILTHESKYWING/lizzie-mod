/** A made-up game with its analysis, and made-up answers of KataGo, for open.mjs. */

const SIZE = 19;
const letters = 'abcdefghijklmnopqrs';
const at = (point) => letters[point % SIZE] + letters[Math.floor(point / SIZE)];
const name = (point) => 'ABCDEFGHJKLMNOPQRST'[point % SIZE] + (SIZE - Math.floor(point / SIZE));

/** The points of a game, corners first; no stone is ever captured. */
const POINTS = [60, 288, 300, 72, 97, 263, 41, 319, 55, 301, 285, 79, 116, 244, 23, 337, 181, 175, 185, 28, 332, 66, 294, 47, 313, 98, 262, 129, 231, 91,
  269, 135, 225, 163, 197, 104, 256, 150, 210, 141, 219, 33, 327, 85, 275, 110, 250, 157, 203, 122, 238, 189, 171];

/** A record whose every move KataGo has looked at; each seventh is a mistake. */
export function record() {
  let lead = 0;
  const look = (i) => {
    const best = POINTS[i] ?? 200;
    const others = [best + 1, best + 3, best - 2].filter((p) => !POINTS.slice(0, i).includes(p));
    const own = i % 2 ? -lead : lead;
    const rate = (score) => Math.round(10000 / (1 + Math.exp(-score / 6)));
    const move = (p, n, less, visits) => `move ${name(p)} visits ${visits} winrate ${rate(own - less)} scoreMean ${(own - less).toFixed(2)} prior ${Math.round(4000 / (n + 1))} order ${n} pv ${name(p)} ${name(p + 19 > 360 ? p - 19 : p + 19)}`;
    const bad = i % 7 === 6;
    const all = [bad ? 200 + (i % 11) : best, ...(bad ? [best] : []), ...others];
    const text = all.map((p, n) => move(p, n, n * (bad ? 4 : 0.8), Math.round(900 / (n + 1)))).join(' info ');
    if (bad) lead -= (i % 2 ? -1 : 1) * 4;
    return `LZ[KataGo ${(100 - rate(own) / 100).toFixed(1)} 1500 ${own.toFixed(2)} 8.0 0.0\n${text}]`;
  };
  return `(;GM[1]FF[4]SZ[19]KM[7.5]RU[Chinese]PB[Lin]BR[3d]PW[Moonrabbit]WR[2d]RE[B+R]${look(0)}${
    POINTS.map((p, i) => `;${i % 2 ? 'W' : 'B'}[${at(p)}]${look(i + 1)}`).join('')})`;
}

/** An answer to any question, in KataGo's words. It runs in the page, so it stands for itself. */
export async function answer(query) {
  const size = query.boardXSize;
  const taken = new Set([...(query.initialStones || []), ...(query.moves || [])].map(([, move]) => move));
  const names = [];
  for (let y = size; y > 0; y--) for (let x = 0; x < size; x++) names.push('ABCDEFGHJKLMNOPQRST'[x] + y);
  const free = names.filter((n) => !taken.has(n));
  const start = (taken.size * 37) % Math.max(1, free.length - 40);
  const only = query.allowMoves && query.allowMoves[0].moves.filter((n) => n !== 'pass' && !taken.has(n));
  const without = query.avoidMoves ? query.avoidMoves[0].moves : [];
  const moves = (only && only.length ? only : [0, 9, 17, 30].map((i) => free[start + i])).filter((n) => n && !without.includes(n));
  const policy = names.map((n) => (taken.has(n) ? -1 : moves.includes(n) ? 0.3 / (1 + moves.indexOf(n)) : 0.001)).concat(0.0001);
  return {
    rootInfo: { visits: query.maxVisits || 1, winrate: 0.55, scoreLead: 1.5 },
    moveInfos: moves.map((move, i) => ({
      move, visits: Math.round(400 / (i + 1)), winrate: 0.55 - i * 0.09, scoreLead: 1.5 - i * 2.4, prior: 0.3 / (i + 1), order: i,
      pv: [move, free[start + 50 + i], free[start + 70 + i]].filter(Boolean),
    })),
    ownership: names.map((_, i) => (i % size < size / 2 ? 0.8 : -0.8)),
    policy, humanPolicy: policy,
  };
}
