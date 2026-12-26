import { BLACK, PASS } from './board.js';
import { dialog, el } from './ui.js';
import { words } from './words.js';
import { WORDS } from '../logic/words.js';

/** How often the seconds are counted. */
const TICK = 500;

/**
 * Solves the problem on the board. Resolves with the points of the main line (PASS for a pass) when
 * it shall be shown on the board, else null.
 */
export function solve(node, size) {
  const stones = [...node.board.stones].map((c) => (c ? (c === BLACK ? 'b' : 'w') : '.')).join('');
  const worker = new Worker(new URL('tsumego-worker.js', import.meta.url), { type: 'module' });
  const head = el('p', { className: 'result', hidden: true });
  const text = el('p', { className: 'found' });
  const start = Date.now();
  const count = () => {
    text.textContent = words('TsumegoSolve.solving', Math.floor((Date.now() - start) / 1000));
  };
  count();
  const counting = setInterval(count, TICK);
  const stop = () => {
    clearInterval(counting);
    worker.terminate();
  };
  return dialog(WORDS['TsumegoSolve.title'], (close) => {
    const show = el('button', { type: 'button', className: 'main wide', hidden: true }, WORDS['TsumegoSolve.showLine']);
    const failed = () => {
      stop();
      /* there is no log on a phone */
      text.textContent = WORDS['TsumegoSolve.failed'].replace(/ \([^)]*\)/, '');
    };
    worker.onerror = failed;
    worker.onmessage = ({ data: found }) => {
      if (found.error) {
        failed();
        return;
      }
      stop();
      if (found.refusal) {
        text.textContent = found.refusal;
        return;
      }
      head.textContent = found.headline;
      head.hidden = false;
      text.textContent = found.details.join('\n');
      show.hidden = !found.line.length;
      show.addEventListener('click', () => close(found.line.map((p) => (p < 0 ? PASS : p))));
    };
    worker.postMessage({ size, stones, black: node.toMove === BLACK });
    return [head, text, show];
  }).finally(stop);
}
