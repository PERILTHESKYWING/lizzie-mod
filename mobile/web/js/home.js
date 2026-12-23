import { stage, layout } from './app.js';
import { state, begin, day, rankOf } from './state.js';
import { el, show, hide, slab, clear, slabHeight } from './ui.js';
import {
  LAST, BREAKER, chaser, climb, homeCamera, ladderStones, rankName, runner,
} from './ladder.js';
import { buzz, stoneDown } from './sound.js';
import { ease } from './stage.js';
import { touch } from './input.js';

export const SESSION = 12;

/** The board fills what the slab leaves; the current stone sits a little below its middle. */
const cy = (rows) => (0.62 * (innerHeight - slabHeight(rows))) / innerHeight;

function climbText() {
  const run = state.run.slice(-2);
  const next = state.rung + 1;
  if (state.broken) return 'The ladder is broken.';
  const name = rankName(Math.min(LAST, state.rung));
  if (run.length && run[run.length - 1]) return `Beat the ${name} once more to climb.`;
  return next > LAST ? 'Win two of three to break it.' : `Beat the ${name} twice to climb.`;
}

export async function home({ first = false, from = null } = {}) {
  clear();
  touch(null);
  const start = from ?? state.rung;
  const camera = homeCamera(start, cy(3));
  const rank = el('div.rank', el('div.big', rankName(state.rung)), el('p', climbText()));
  if (first || stage.size !== 19) {
    stage.show(ladderStones(start), 19);
    Object.assign(stage.camera, homeCamera(Math.max(0, start - 3), cy(3)));
    stage.look(camera, first ? 1100 : 700, ease.out);
  } else {
    stage.look(camera, 950);
    await stage.wait(200);
    stage.show(ladderStones(start), 19);
  }
  const { done } = day();
  const { train } = await import('./train.js');
  const { playGame } = await import('./play.js');
  const { you } = await import('./you.js');
  if (from !== null && from !== state.rung) {
    await stage.wait(500);
    await climb(stage, from, state.rung, { cy: cy(3) });
    buzz(20);
  }
  show(rank);
  const rows = slab([
    ['Train', done >= SESSION ? `${done} today` : `${done} of ${SESSION}`, () => train()],
    ['Play', rankName(state.rung), () => playGame()],
    ['You', `reading ${rankOf(state.read.r)}`, () => you()],
  ]);
  show(rows);
  layout.onchange = () => Object.assign(stage.camera, homeCamera(state.rung, cy(3)));
}

/** First start: drag along the ladder to where you are. */
export function welcome() {
  clear();
  let k = 0;
  let shown = 0;
  stage.show(ladderStones(0), 19);
  const view = () => homeCamera(k, cy(1));
  Object.assign(stage.camera, homeCamera(LAST - 4, cy(1)), { span: 12 });
  stage.look(view(), 2200);
  const name = el('div.big', rankName(k));
  const head = show(el('div.rank', name, el('p', 'How strong are you? Drag up.')));
  const go = show(slab([['That’s me', '', () => done()]]));
  let anchor = null;

  const follow = () => {
    if (k === shown) return;
    const up = k > shown;
    shown += up ? 1 : -1;
    const p = up ? runner(shown) : runner(shown + 1);
    const w = up ? chaser(shown) : chaser(shown + 1);
    if (up) {
      stage.place(p, 1, { from: 1.2, length: 90, landed: () => stoneDown(0.6) });
      if (w !== BREAKER) stage.place(w, 2, { from: 1, length: 110 });
    } else {
      for (const q of [p, w]) if (stage.at.has(q)) stage.drop(stage.at.get(q));
      buzz(4);
    }
    name.textContent = rankName(shown);
    stage.look(homeCamera(shown, cy(1)), 260, ease.out);
    setTimeout(follow, Math.max(28, 90 - Math.abs(k - shown) * 12));
  };
  touch({
    down: (e) => (anchor = { y: e.y, k }),
    move: (e) => {
      if (!anchor) return;
      const want = Math.max(0, Math.min(LAST, anchor.k + Math.round((anchor.y - e.y) / 17)));
      if (want === k) return;
      const idle = k === shown;
      k = want;
      if (idle) follow();
    },
    up: () => (anchor = null),
  });
  const done = () => {
    touch(null);
    begin(k);
    hide(head, go);
    home();
  };
}
