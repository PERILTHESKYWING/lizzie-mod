import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Game } from '../web/js/board.js';
import { Search, swing } from '../web/js/search.js';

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
  const list = await new Search(new Game(9), engine(trap)).more(40);
  assert.equal(list[0].move, 60);
  assert.ok(list[0].lead - list.find((c) => c.move === 40).lead > 5);
});

test('the played move is judged even when nobody would play it', async () => {
  const seen = [];
  const list = await new Search(new Game(9), engine(trap, seen), [10]).more(40);
  const mine = list.find((c) => c.move === 10);
  assert.ok(mine.looks >= 5);
  assert.equal(mine.lead, -6);
  assert.deepEqual(mine.line.slice(0, 1).map((p) => [50, 51].includes(p)), [true]);
  assert.ok(seen.length <= 40, 'one look each time, and no more');
});

test('it stops as soon as that is enough', async () => {
  const seen = [];
  const s = new Search(new Game(9), engine(trap, seen));
  await s.more(40, (n) => n >= 6);
  assert.equal(seen.length, 6);
  await s.more(3);
  assert.equal(seen.length, 9, 'and goes on from there');
});

test('what the moves cost, cheapest first, without the ones hardly looked at', async () => {
  const s = new Search(new Game(9), engine(trap), [10]);
  await s.more(60);
  const { costs } = s;
  assert.equal(costs[0].move, 60);
  assert.equal(costs[0].cost, 0);
  assert.ok(costs.find((c) => c.move === 10).cost > 5);
  assert.ok(costs.every((c, i) => !i || c.cost >= costs[i - 1].cost));
});

test('the end of the game is a place to stop too', async () => {
  const pass = async () => ({
    policy: Float32Array.from({ length: n + 1 }, (_, p) => (p === n ? 0.9 : p === 40 ? 0.1 : 0)),
    blackLead: 1, blackWin: 0.6, ownership: new Float32Array(n),
  });
  const s = new Search(new Game(9), pass);
  await s.more(30);
  assert.equal(s.looks, 30);
  assert.deepEqual(s.moves.map((c) => c.move), [40]);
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
