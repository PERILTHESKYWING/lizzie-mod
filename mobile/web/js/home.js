import { stage, layout } from './app.js';
import { state, begin, day, giveText, rankOf } from './state.js';
import { el, show, hide, slab, clear, slabHeight, safeTop } from './ui.js';
import {
  LAST, BREAKER, breakLadder, chaser, climb, glimpse, homeCamera, ladderStones, rankName, runner,
} from './ladder.js';
import { last } from './marks.js';
import { buzz, stoneDown } from './sound.js';
import { ease } from './stage.js';
import { touch } from './input.js';

export const SESSION = 12;

/** The board fills what the slab leaves; the current stone sits a little below its middle. */
const cy = (rows) => (0.62 * (innerHeight - slabHeight(rows))) / innerHeight;

/** The home view of a rung, tilted just enough that the far stone stays clear of the words. */
function view(k, rows) {
  const camera = homeCamera(k, cy(rows));
  const clear = safeTop() + (innerHeight < 720 ? 150 : 184);
  for (; camera.tilt < 74; camera.tilt += 0.5) {
    const far = stage.project(BREAKER % 19, Math.floor(BREAKER / 19), 0, stage.matrices(camera));
    if (far.y > clear) break;
  }
  return camera;
}

function climbText() {
  if (state.broken) return giveText(state.give);
  const last = state.run[state.run.length - 1];
  return last ? 'One more win and you climb.' : 'Two wins and you climb.';
}

/** @param from the rung before the last game, when it moved you; broke: that game broke the ladder. */
export async function home({ first = false, from = null, broke = false } = {}) {
  clear();
  touch(null);
  layout.onchange = null;
  stage.marks = [];
  stage.ghost = null;
  const start = from ?? state.rung;
  const moved = from !== null && from !== state.rung;
  const camera = view(start, 3);
  const words = el('p', climbText());
  const name = el('div.big', rankName(start));
  const rank = el('div.rank', name, words);
  const stones = ladderStones(start, { broken: state.broken && !broke });
  if (first || stage.size !== 19) {
    stage.show(stones, 19);
    Object.assign(stage.camera, view(Math.max(0, start - 3), 3));
    stage.look(camera, first ? 1100 : 700, ease.out);
  } else {
    stage.look(camera, 950);
    await stage.wait(200);
    stage.show(stones, 19);
  }
  const { done } = day();
  const [{ train }, { playGame }, { you }] = await Promise.all([
    import('./train.js'), import('./play.js'), import('./you.js'),
  ]);
  if (broke) {
    await stage.wait(700);
    await breakLadder(stage);
    const end = show(el('div.rank', el('div.big.ask', 'The ladder is broken.')));
    await stage.wait(2600);
    hide(end);
    show(rank);
    await stage.look(camera, 1400);
  } else if (moved) {
    /* the old rank stands until the new stone lands */
    words.style.visibility = 'hidden';
    show(rank);
    await stage.wait(900);
    await climb(stage, from, state.rung, {
      camera: (k) => view(k, 3),
      arrived: () => {
        name.textContent = rankName(state.rung);
        name.classList.remove('stamp');
        void name.offsetWidth;
        name.classList.add('stamp');
      },
    });
    words.style.visibility = '';
  } else show(rank);
  stage.marks = [last(runner(state.rung))];
  stage.dirty();
  show(slab([
    ['Train', done >= SESSION ? `${done} today` : `${done} of ${SESSION}`, () => train()],
    ['Play', state.game ? 'go on' : rankName(state.rung), () => playGame()],
    ['You', `reading ${rankOf(state.read.r)}`, () => you()],
  ]));
  layout.onchange = () => {
    Object.assign(stage.camera, view(state.rung, 3));
    stage.dirty();
  };
  let looking = false;
  touch({
    down: async (e) => {
      const far = stage.project(BREAKER % 19, Math.floor(BREAKER / 19));
      if (looking || Math.hypot(e.x - far.x, e.y - far.y) > 34) return;
      looking = true;
      await glimpse(stage, state.rung, view(state.rung, 3), (k) => (name.textContent = rankName(k)));
      looking = false;
    },
  });
}

/** First start: drag along the ladder to where you are. */
export function welcome() {
  clear();
  let k = 0;
  let shown = 0;
  stage.show(ladderStones(0), 19);
  Object.assign(stage.camera, view(LAST - 4, 1), { span: 12 });
  stage.look(view(k, 1), 2200);
  const name = el('div.big', rankName(k));
  const head = show(el('div.rank', name, el('p', 'How strong are you? Drag up.')));
  const go = show(slab([['That’s me', '', () => done()]]));
  let anchor = null;

  let gone = false;
  const follow = () => {
    if (gone || k === shown) return;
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
    stage.look(view(shown, 1), 260, ease.out);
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
    gone = true;
    touch(null);
    begin(k);
    hide(head, go);
    home();
  };
}
