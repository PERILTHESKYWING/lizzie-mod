import { here } from './stage.js';
import { state, save } from './state.js';

const NET = new URL('engine/humanv0.lznet', document.baseURI).href;
/** After this long without a question the network leaves memory; it is back in a blink. */
const IDLE = 90_000;

let worker = null;
let asked = 0;
let idle = 0;
const waiting = new Map();

function start() {
  worker = new Worker(new URL('engine/worker.js', document.baseURI), { type: 'module' });
  worker.onmessage = ({ data }) => {
    if (data.share !== undefined) {
      waiting.forEach((w) => w.progress && w.progress(data.share));
      return;
    }
    const w = waiting.get(data.id);
    if (!w) return;
    waiting.delete(data.id);
    if (data.error) w.no(new Error(data.error));
    else {
      if (w.counts) {
        state.spent.ai += data.ms / 1000;
        save();
      }
      w.yes(data.value);
    }
    rest();
  };
  worker.onerror = (e) => {
    const lost = [...waiting.values()];
    waiting.clear();
    stop();
    lost.forEach((w) => w.no(new Error(e.message || 'the engine stopped')));
  };
}

function stop() {
  clearTimeout(idle);
  if (worker) worker.terminate();
  worker = null;
}

function rest() {
  clearTimeout(idle);
  idle = setTimeout(() => !waiting.size && stop(), IDLE);
}

function ask(message, { progress = null, counts = false } = {}) {
  if (!worker) start();
  clearTimeout(idle);
  return new Promise((yes, no) => {
    const id = ++asked;
    waiting.set(id, { yes: here(yes), no: here(no), progress, counts });
    worker.postMessage({ id, ...message });
  });
}

export const brain = {
  /** Whether the network is already on this phone. */
  has: () => ask({ job: 'has', url: NET }),
  /** Fetches the network if needed; progress(0..1). */
  load: (progress) => ask({ job: 'load', url: NET }, { progress }),
  /** One look at a game's current position. */
  look: (game, options = {}) =>
    ask({
      job: 'look',
      url: NET,
      options,
      position: {
        size: game.size, komi: game.komi, toMove: game.first,
        setup: game.boards[0].stones.some(Boolean) ? game.boards[0].stones : null,
        moves: game.moves.map((m) => m.point),
      },
    }, { counts: true }),
  stop,
};
