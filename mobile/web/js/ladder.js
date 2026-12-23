import { BLACK, WHITE } from './board.js';
import { ease } from './stage.js';
import { RANKS } from './state.js';
import { play, buzz, stoneDown } from './sound.js';

/**
 * The climb, drawn as what Go calls a ladder (征): your stone runs across the board one step per
 * rank while White gives atari at every step. From 20 kyu to 9 dan is 29 ranks, and a ladder from
 * one corner to the other is 29 stones long. In the far corner a black stone is waiting: reach it
 * and the ladder is broken.
 */
export const LAST = 28;
const at = (x, y) => y * 19 + x;

export const runner = (k) => at(2 + Math.ceil(k / 2), 16 - Math.floor(k / 2));
/** White's atari against the step k. */
export const chaser = (k) => {
  const p = runner(k);
  return k % 2 ? p + 1 : p - 19;
};
const START = [at(1, 16), at(2, 17), at(3, 17), at(2, 15)];
export const BREAKER = at(17, 1);

export function ladderStones(k, { broken = false } = {}) {
  const s = new Uint8Array(361);
  if (!broken) for (const p of START) s[p] = WHITE;
  s[BREAKER] = BLACK;
  for (let i = 0; i <= k; i++) {
    s[runner(i)] = BLACK;
    if (i && !broken && chaser(i) !== BREAKER) s[chaser(i)] = WHITE;
  }
  return s;
}

const xy = (p) => ({ x: p % 19, y: Math.floor(p / 19) });

/** Low over the board, looking up the ladder from just behind the current stone. */
export const homeCamera = (k, cy = 0.5) => ({
  ...xy(runner(k)), span: 8.4, tilt: 61, turn: 45, cx: 0.5, cy, lines: 1,
});

/**
 * Extends the ladder from rung `from` to `to` (up or down), the camera following the last stone.
 * Going up fast is a run; the last step is set down slowly.
 */
export async function climb(stage, from, to, { cy = 0.5, slow = false, arrived = () => {} } = {}) {
  if (to > from) {
    for (let k = from + 1; k <= to; k++) {
      const last = k === to;
      const pace = slow || last ? 760 : Math.max(70, 260 - (k - from) * 40);
      stage.look(homeCamera(k, cy), pace * 1.25, last ? ease.inOut : ease.linear);
      if (!stage.at.has(runner(k))) {
        await stage.place(runner(k), BLACK, {
          from: last ? 5 : 1.4, length: last ? 420 : pace * 0.5,
          landed: () => {
            stoneDown(last ? 1 : 0.5);
            if (last) {
              buzz(24);
              arrived();
            }
          },
        });
      }
      if (last) await stage.wait(480);
      if (!stage.at.has(chaser(k))) {
        const p = stage.place(chaser(k), WHITE, {
          from: 1.2, length: Math.min(160, pace * 0.4), landed: () => play('stone', { volume: 0.4 }),
        });
        if (last) await p;
      }
    }
  } else {
    for (let k = from; k > to; k--) {
      stage.look(homeCamera(k - 1, cy), 420);
      buzz(4);
      await stage.capture([runner(k), chaser(k)], runner(k), 1);
    }
    arrived();
  }
}

/**
 * The ladder reaches the waiting stone: Black is out, and White's chasing stones are left cut to
 * pieces. They come off one after another, back down the whole ladder, as the camera pulls away.
 */
export async function breakLadder(stage) {
  await stage.look({ x: 13, y: 5, span: 13, tilt: 52, turn: 45, cy: 0.5 }, 1200);
  await stage.wait(300);
  stage.look({ x: 9, y: 9, span: 26, tilt: 38, turn: 45, cy: 0.5 }, 2600);
  const jobs = [];
  for (let k = LAST; k >= 1; k--) {
    if (!stage.at.has(chaser(k))) continue;
    jobs.push(stage.capture([chaser(k)], chaser(k), k % 2 ? 1 : -1));
    play('take', { volume: 0.35 });
    buzz(6);
    await stage.wait(70);
  }
  jobs.push(stage.capture(START, START[0], 1));
  await Promise.all(jobs);
}

/** A look ahead: up the whole ladder to the stone that waits there, and back. */
export async function glimpse(stage, k, cy, passing) {
  const steps = LAST - k;
  let shown = k;
  const home = homeCamera(k, cy);
  const end = { ...homeCamera(LAST, cy), x: 16.2, y: 1.8, span: 5.2, tilt: 66 };
  await stage.tween(700 + steps * 150, (t) => {
    for (const key of ['x', 'y', 'span', 'tilt']) stage.camera[key] = home[key] + (end[key] - home[key]) * t;
    const now = Math.round(k + steps * t);
    if (now !== shown) {
      shown = now;
      buzz(3);
      passing(now);
    }
  }, { curve: ease.inOut });
  await stage.wait(1100);
  passing(k);
  await stage.look(home, 800);
}

/** The rung whose step is closest to a touched board point. */
export function rungAt(x, y) {
  const k = Math.round(x - 2 + (16 - y));
  return Math.max(0, Math.min(LAST, k));
}

export const rankName = (k) => RANKS[k];
