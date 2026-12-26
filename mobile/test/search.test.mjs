import { engine } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Board, PASS } from '../web/js/board.js';
import { Search } from '../web/js/mcts.js';
import { Position } from '../web/js/position.js';

const empty = (options) => new Position(new Board(9), options);
/* 40 looks best at first, but White has an answer at 20 */
const trap = (key) => {
  if (key === '') return [0, { 40: 0.7, 60: 0.2, 10: 0.0001 }];
  if (key.startsWith('40,20')) return [-25, { 70: 0.5, 71: 0.5 }];
  if (key.startsWith('40')) return [4, { 20: 0.5, 21: 0.5 }];
  if (key.startsWith('60')) return [1, { 30: 0.5, 31: 0.5 }];
  return [-6, { 50: 0.5, 51: 0.5 }];
};

test('a few visits further the tempting move is not the best any more', async () => {
  const s = new Search(empty(), engine(trap));
  await s.run(60);
  const [first, second] = s.candidates;
  assert.equal(first.point, 60);
  assert.ok(first.visits > 1 && first.winrate > second.winrate && first.score > second.score);
  assert.deepEqual(first.pv.slice(0, 1), [60]);
  assert.ok([30, 31].includes(first.pv[1]));
});

test('it makes exactly the visits it was asked for, also with several workers', async () => {
  for (const lanes of [1, 4]) {
    const seen = [];
    const s = new Search(empty(), engine(trap, seen));
    await s.run(25, { lanes });
    assert.equal(s.visits, 25);
    await s.run(40, { lanes });
    assert.equal(s.visits, 40, 'and goes on from there');
    assert.equal(s.candidates.reduce((n, c) => n + c.visits, 0), 39);
  }
});

test('the later of many workers wait until there is something to go by', async () => {
  const look = engine(() => [0, Object.fromEntries(Array.from({ length: 81 }, (_, i) => [i, 1 / 81]))]);
  let now = 0;
  const most = [];
  const s = new Search(empty(), async (...x) => {
    most[s.visits] = Math.max(most[s.visits] || 0, ++now);
    await new Promise((go) => setImmediate(go));
    now--;
    return look(...x);
  });
  await s.run(100, { lanes: 8 });
  assert.equal(s.visits, 100);
  assert.ok(Math.max(...most.slice(0, 12).filter(Boolean)) <= 4, String(most));
  assert.equal(Math.max(...most.slice(24).filter(Boolean)), 8, String(most));
});

test('it stops when told to', async () => {
  const s = new Search(empty(), engine(trap));
  await s.run(1000, { stop: () => s.visits >= 7 });
  assert.equal(s.visits, 7);
});

test('numbers are those of the side to move', async () => {
  const s = new Search(empty({ toMove: 2 }), engine(() => [6, { 40: 0.6, 41: 0.4 }]));
  await s.run(10);
  assert.ok(s.summary.winrate > 50 && s.summary.score === 6);
  assert.ok(s.candidates[0].winrate < 50 && s.candidates[0].score === -6);
});

test('what was read stays when a move is played', async () => {
  const s = new Search(empty(), engine(trap));
  await s.run(60);
  const [best] = s.candidates;
  const next = s.after(best.point);
  assert.equal(next.visits, best.visits);
  await next.run(best.visits + 5);
  assert.equal(next.visits, best.visits + 5);
  assert.equal(s.after(77), null);
});

test('a finished game is counted, not guessed', async () => {
  const pass = engine((key) => [30, key === '-1' ? { [PASS]: 1 } : { [PASS]: 0.9, 40: 0.1 }]);
  const s = new Search(empty().play(PASS), pass);
  await s.run(20);
  assert.equal(s.visits, 20);
  /* White passes too: nobody has a point, so White wins by the komi, whatever the network thinks */
  const over = s.candidates.find((c) => c.point === PASS);
  assert.equal(over.score, 7.5);
});

test('an error of the engine reaches whoever asked', async () => {
  const s = new Search(empty(), async () => {
    throw new Error('gone');
  });
  await assert.rejects(s.run(5, { lanes: 2 }), /gone/);
});
