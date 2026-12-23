import { PASS } from './board.js';
import { state } from './state.js';

/** What the judge's looks at a finished game say about your moves. A look is [Black wins, Black's lead]. */

/** Who played move i of a game. */
const colourOf = (g, i) => (i % 2 === 0) === !(g.give > 1) ? 1 : 2;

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

/**
 * From how many points on a loss is worth going back to: 4.5 at 10 kyu, 2.5 from 5 dan. Of the moves
 * that one look puts at 3 points or more, five in six really lose that much; at 2 points it is
 * three in five, so only a strong player, who has few big ones, gets to see those.
 */
export const worthALook = (rung) => 4.5 - Math.min(1, Math.max(0, (rung - 10) / 14)) * 2;

/** The moves that seem to have cost most, the costliest first. Some more than are asked about, since one look can err. */
export function mistakes(g, rung = state.rung) {
  const sign = g.me === 1 ? 1 : -1;
  const list = [];
  g.moves.forEach((m, i) => {
    if (colourOf(g, i) !== g.me || m === PASS) return;
    const a = g.looks[i];
    const b = g.looks[i + 1];
    if (!a || !b) return;
    const loss = sign * (a[1] - b[1]);
    const swing = sign * (a[0] - b[0]);
    if (loss >= worthALook(rung) && swing > 0.02) list.push({ n: i, loss });
  });
  return list.sort((x, y) => y.loss - x.loss).slice(0, 6);
}
