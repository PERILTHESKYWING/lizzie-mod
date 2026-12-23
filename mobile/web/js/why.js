import { stage } from './app.js';
import { el, hide } from './ui.js';
import { brain } from './engine.js';
import { JUDGE } from './bot.js';
import { frame, whole, boxOf } from './view.js';
import { swing } from './search.js';
import { territory } from './marks.js';
import { ease } from './stage.js';
import { boardAfter, choice, clip, number, points, say } from './train.js';

/**
 * Why a move is good or bad, shown on the board: how it goes on, then who owns the points
 * that depend on it. The answer to your move comes first, then what the best move leads to; the camera
 * stays where it is between the two, so they can be compared.
 */

const judge = (game) => brain.look(game, JUDGE);

/**
 * Plays the lines out one after the other.
 * @param worse the move to explain, or null; @param better the best move: [point, loss, share, following]
 * @returns false when the screen was left
 */
export async function explain({ item, way, swap, t, good, worse, title, better, alive, below }) {
  const size = item.size || 19;
  const lines = [];
  for (const move of [worse, better]) {
    const pv = move ? await Promise.resolve(move[3]) : null;
    lines.push(pv && pv.length ? [move[0], ...pv].map(t) : null);
  }
  const around = boxOf(lines.flatMap((l) => l || []).filter((m) => m >= 0), size);
  const near = { x0: around.x0 - 2, y0: around.y0 - 2, x1: around.x1 + 2, y1: around.y1 + 2 };
  const wide = size > 13 && Math.max(near.x1 - near.x0, near.y1 - near.y0) > 13;
  stage.look(frame(wide ? whole(size) : clip(near, size), below, size), 600);
  const { game } = boardAfter(item, way, swap);
  const mine = game.toMove;
  const changed = lines[0] && lines[1]
    ? brain.has().then((has) => (has ? swing(game, lines, judge) : null)).catch(() => null) : null;

  for (const [i, move] of [worse, better].entries()) {
    if (!lines[i]) continue;
    const scene = boardAfter(item, way, swap);
    scene.markLast = false;
    scene.show();
    const cost = `Costs ${points(move[1]).slice(1)} points`;
    const words = el('p', move[1] <= good ? 'Loses nothing.' : `${cost}.`);
    const head = say(el('div.big.ask', i ? 'The best move' : title), words);
    const marks = [];
    const again = [];
    for (const [n, m] of lines[i].entries()) {
      await stage.wait(n ? 430 : 350);
      if (!alive()) return false;
      if (!(await scene.move(m, { volume: 0.6 }))) break;
      const twice = m >= 0 && number(marks, m, n + 1);
      if (twice) again.push(twice);
      stage.marks = marks.slice();
      stage.dirty();
    }
    if (again.length) words.textContent = `${words.textContent} ${again.join(', ')}.`;
    const change = await changed;
    if (!alive()) return false;
    if (change) {
      /* the same points both times, each with whoever has them in the end */
      const owner = change.map((d, p) =>
        (d && !marks.some((m) => m.at === p) ? d * (i ? 1 : -1) * (mine === 1 ? 1 : -1) : 0));
      let k = 0;
      stage.marks = [...marks, territory(owner, scene.board.stones, () => k)];
      stage.tween(700, (_, q) => (k = q), { curve: ease.linear });
      if (!again.length && !i) words.textContent = `${cost}. The squares change hands.`;
    }
    const go = await choice([[i || !lines[1] ? 'Done' : 'Best move', 1]]);
    hide(head);
    if (!alive() || !go) return false;
  }
  return true;
}
