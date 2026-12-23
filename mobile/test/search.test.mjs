import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Game } from '../web/js/board.js';
import { search, swing } from '../web/js/search.js';

const n = 81;
/** An engine that knows a few positions by the moves that led there: "40,20": [lead, {point: share}, owner]. */
const engine = (book, seen = []) => async (game) => {
  const key = game.moves.map((m) => m.point).join();
  seen.push(key);
  const [lead, shares, owner = 0] = book(key, game);
  const policy = new Float32Array(n + 1);
  for (const [p, v] of Object.entries(shares)) policy[p] = v;
  return {
    policy, blackLead: lead, blackWin: 1 / (1 + Math.exp(-lead / 4)),
    ownership: Float32Array.from({ length: n }, (_, p) => (typeof owner === 'function' ? owner(p) : owner)),
  };
};

/* 40 looks best at first, but White has an answer at 20 */
const trap = (key) => {
  if (key === '') return [0, { 40: 0.7, 60: 0.2, 10: 0.0001 }];
  if (key.startsWith('40,20')) return [-25, { 70: 0.5, 71: 0.5 }];
  if (key.startsWith('40')) return [4, { 20: 0.5, 21: 0.5 }];
  if (key.startsWith('60')) return [1, { 30: 0.5, 31: 0.5 }];
  return [-6, { 50: 0.5, 51: 0.5 }];
};

test('a few looks further the tempting move is not the best any more', async () => {
  const list = await search(new Game(9), 40, { look: engine(trap) });
  assert.equal(list[0].move, 60);
  assert.ok(list[0].lead - list.find((c) => c.move === 40).lead > 5);
});

test('the played move is judged even when nobody would play it', async () => {
  const seen = [];
  const list = await search(new Game(9), 40, { look: engine(trap, seen), must: [10] });
  const mine = list.find((c) => c.move === 10);
  assert.ok(mine.looks >= 5);
  assert.equal(mine.lead, -6);
  assert.deepEqual(mine.line.slice(0, 1).map((p) => [50, 51].includes(p)), [true]);
  assert.ok(seen.length <= 40, 'one look each time, and no more');
});

test('leaving the screen ends it', async () => {
  let left = 5;
  const seen = [];
  await search(new Game(9), 40, { look: engine(trap, seen), alive: () => left-- > 0 });
  assert.equal(seen.length, 6);
});

test('the squares are the points that change hands, for either colour', async () => {
  const corner = (p) => p % 9 < 2 && p < 18;
  const book = (key) => [0, {}, (p) => (corner(p) ? (key.startsWith('60') ? 0.9 : -0.9) : p === 44 ? (key.startsWith('60') ? -1 : 1) : 0.1)];
  const g = new Game(9);
  const change = await swing(g, [[40, 41, 42], [60, 61]], engine(book));
  assert.deepEqual([...change.keys()].filter((p) => change[p] === 1), [0, 1, 9, 10]);
  assert.equal(change[44], 0, 'a single point is noise');
  g.play(72);
  const white = await swing(g, [[40, 41], [60, 61]], engine((key) => book(key.slice(3))));
  assert.equal(white[0], -1);
});

test('no squares when nothing changes', async () => {
  assert.equal(await swing(new Game(9), [[40, 41], [60, 61]], engine(() => [0, {}, 0.3])), null);
});
