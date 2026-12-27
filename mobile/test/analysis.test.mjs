import { engine } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Analysis } from '../web/js/analysis.js';
import { loss, rankOf } from '../web/js/colours.js';
import { Kifu } from '../web/js/kifu.js';
import { accuracy, problems } from '../web/js/panels.js';

const calm = () => [0, { 40: 0.5, 41: 0.3, 42: 0.2 }];
const setUp = (kifu, look, lanes = 1) => {
  const heard = [];
  const a = new Analysis({ shows: () => ({ kifu, node: kifu.current }), onChange: (n) => heard.push(n), onState: () => {}, look, lanes: () => lanes });
  return { a, heard };
};
const game = (...moves) => {
  const k = new Kifu({ size: 9 });
  moves.forEach((m) => k.play(m));
  return k;
};
const idle = async (a) => {
  while (a.running || a.auto) await new Promise((yes) => setTimeout(yes, 1));
};

test('it thinks up to its limit and then costs nothing', async () => {
  const seen = [];
  const k = game(40);
  const { a, heard } = setUp(k, engine(calm, seen));
  a.limit = 12;
  a.toggle(true);
  await idle(a);
  assert.equal(k.current.analysis.visits, 12);
  assert.ok(heard.includes(k.current));
  const asked = seen.length;
  a.follow();
  await idle(a);
  assert.equal(seen.length, asked);
});

test('another position stops the old search and starts its own', async () => {
  const k = game(40, 41);
  const { a } = setUp(k, engine(calm));
  a.limit = 30;
  a.toggle(true);
  k.current = k.root;
  a.follow();
  await idle(a);
  assert.equal(k.root.analysis.visits, 30);
  assert.ok(!k.root.main.main.analysis || k.root.main.main.analysis.visits < 30);
});

test('playing on while it thinks goes on with what is known', async () => {
  const k = game(40);
  const { a } = setUp(k, async (...x) => {
    await new Promise((yes) => setTimeout(yes, 1));
    return engine(calm)(...x);
  }, 2);
  a.limit = 40;
  a.toggle(true);
  while (!k.current.analysis || k.current.analysis.visits < 9) await new Promise((yes) => setTimeout(yes, 1));
  k.play(k.current.analysis.moves[0].point);
  a.follow();
  await idle(a);
  assert.equal(k.current.analysis.visits, 40);
});

test('the whole game: every position once, the finished ones not again', async () => {
  const k = game(40, 41, 42, 43);
  const seen = [];
  const { a } = setUp(k, engine(calm, seen), 2);
  k.root.main.analysis = { visits: 500, winrate: 50, score: 0, moves: [], ownership: null };
  assert.equal(await a.whole(k, 1), true);
  assert.equal(seen.length, 4);
  assert.ok(k.mainLine().every((n) => n.analysis));
  assert.equal(k.root.main.analysis.visits, 500);
  assert.equal(await a.whole(k, 1), true);
  assert.equal(seen.length, 4);
});

test('stopping the whole game leaves what is done', async () => {
  const k = game(40, 41, 42, 43);
  const { a } = setUp(k, async (...x) => {
    a.halt();
    return engine(calm)(...x);
  });
  assert.equal(await a.whole(k, 1), false);
  assert.equal(a.auto, null);
});

test('without a network it says so and switches itself off', async () => {
  const k = game(40);
  const { a } = setUp(k, async () => {
    throw new Error('No connection.');
  });
  a.toggle(true);
  await idle(a);
  assert.deepEqual([a.on, a.error], [false, 'No connection.']);
});

test('a new komi throws the old numbers away', async () => {
  const k = game(40);
  const { a } = setUp(k, engine((key, p) => [-p.fullKomi, { 41: 1 }]));
  a.limit = 5;
  a.toggle(true);
  await idle(a);
  k.komi = 0.5;
  a.reset(k);
  await idle(a);
  assert.equal(k.current.analysis.score, -0.5);
});

test('cleared numbers do not come back with the look that was under way', async () => {
  const k = game(40, 41);
  const slow = async (...x) => {
    await new Promise((yes) => setTimeout(yes, 5));
    return engine(calm)(...x);
  };
  const { a } = setUp(k, slow, 2);
  a.toggle(true);
  while (!k.current.analysis) await new Promise((yes) => setTimeout(yes, 1));
  a.toggle(false);
  a.reset(k);
  await new Promise((yes) => setTimeout(yes, 20));
  assert.deepEqual(k.mainLine().map((n) => n.analysis), [null, null, null]);
  /* nor from a run through the whole game */
  a.whole(k, 3);
  while (!k.root.analysis) await new Promise((yes) => setTimeout(yes, 1));
  a.reset(k);
  await new Promise((yes) => setTimeout(yes, 20));
  assert.deepEqual(k.mainLine().map((n) => n.analysis), [null, null, null]);
});

test('a move is judged by its points, as on the desktop, and by the winrate from a mistake on', () => {
  const k = game(40);
  const cost = (win, points) => {
    k.root.analysis = { visits: 9, winrate: 80, score: points === null ? null : 20, moves: [] };
    k.root.main.analysis = { visits: 9, winrate: 80 - win, score: points === null ? null : 20 - points, moves: [] };
    return [rankOf(k.root.main), problems(k.mainLine()).length];
  };
  assert.deepEqual(cost(8, 1), [1, 1], 'a good move that is listed for the winrate it cost');
  assert.deepEqual(cost(5, 0.2), [0, 0]);
  assert.deepEqual(cost(0.5, 3.5), [3, 1]);
  assert.deepEqual(cost(13, 1), [4, 1]);
  assert.deepEqual(cost(8, null), [3, 1], 'without points the winrate is all there is');
});

test('what a move cost, for either colour', () => {
  const k = game(40, 41, 42);
  const [root, b, w, last] = k.mainLine();
  root.analysis = { visits: 9, winrate: 50, score: 0, moves: [{ point: 40, visits: 8 }] };
  b.analysis = { visits: 9, winrate: 48, score: -0.3, moves: [{ point: 50, visits: 6 }, { point: 41, visits: 3 }] };
  w.analysis = { visits: 9, winrate: 75, score: 6.7, moves: [{ point: 50, visits: 6 }] };
  assert.deepEqual(loss(w), { win: 27, points: 7 });
  assert.equal(loss(last), null);
  assert.equal(rankOf(w), 5);
  assert.equal(rankOf(b), 0, 'less than half a point is nothing, whatever the winrate says');
  assert.deepEqual(problems(k.mainLine()).map((p) => p.node.number), [2]);
  assert.deepEqual(problems(k.mainLine(), 1), []);
  /* Black: 40 was first and 42 no candidate; White: 41 had half the visits of the first */
  assert.deepEqual(accuracy(k.mainLine()), [50, 50]);
});
