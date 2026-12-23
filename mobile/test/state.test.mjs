import './stubs.mjs';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { beforeEach, test } from 'node:test';
import {
  RANKS, begin, chance, due, gameOver, rankOf, rate, remember, state, today,
} from '../web/js/state.js';

beforeEach(() => {
  Object.assign(state, { rung: 20, run: [], broken: false, give: 0, again: {}, seen: {} });
});

test('ranks run 100 points each', () => {
  assert.equal(rankOf(0), '20k');
  assert.equal(rankOf(1900), '1k');
  assert.equal(rankOf(2000), '1d');
  assert.equal(rankOf(2800), '9d');
  assert.equal(rankOf(3100), '9d+');
});

test('two wins of three climb, three losses step down', () => {
  assert.equal(gameOver(true), 0);
  assert.equal(gameOver(false), 0);
  assert.equal(gameOver(true), 1);
  assert.equal(state.rung, 21);
  assert.deepEqual(state.run, []);
  assert.equal(gameOver(false) + gameOver(false), 0);
  assert.equal(gameOver(false), -1);
  assert.equal(state.rung, 20);
});

test('the bottom rung holds', () => {
  state.rung = 0;
  gameOver(false);
  gameOver(false);
  assert.equal(gameOver(false), 0);
  assert.equal(state.rung, 0);
});

test('past the last rung the ladder breaks and stones are given', () => {
  state.rung = 28;
  gameOver(true);
  assert.equal(gameOver(true), 1);
  assert.equal(state.broken, true);
  assert.equal(state.rung, 28);
  assert.equal(state.give, 1);
  gameOver(true);
  gameOver(true);
  assert.equal(state.give, 2);
  gameOver(false);
  gameOver(false);
  gameOver(false);
  gameOver(false);
  gameOver(false);
  gameOver(false);
  assert.equal(state.give, 1, 'never below the first step');
  assert.equal(state.broken, true);
});

test('a rating finds the level and then settles', () => {
  begin(10);
  for (let i = 0; i < 60; i++) rate('read', { r: 1500 }, i % 2 === 0);
  assert.ok(Math.abs(state.read.r - 1500) < 90, `rating ${state.read.r}`);
  const before = state.read.r;
  rate('read', { r: 1500 }, true);
  assert.ok(state.read.r - before < 15);
});

test('the chance of a game position is the share of the rank that finds the move', () => {
  const item = { s: { '5k': 0.2, '1d': 0.3, '5d': 0.7 } };
  assert.equal(chance(item, 2000), 0.3);
  assert.ok(Math.abs(chance(item, 2200) - 0.5) < 1e-9);
  assert.ok(chance(item, 1100) < 0.2);
  assert.ok(chance(item, 2800) > 0.7);
  assert.equal(chance({ r: 1500 }, 1500), 0.5);
});

test('whoever plays like a rank is rated at that rank for choosing moves', () => {
  const items = JSON.parse(readFileSync(new URL('../web/data/choose.json', import.meta.url), 'utf8'));
  let seed = 7;
  const random = () => (seed = (seed * 48271) % 2147483647) / 2147483647;
  for (const rank of ['5k', '1d', '5d', '9d']) {
    const level = RANKS.indexOf(rank) * 100;
    begin(RANKS.indexOf(rank));
    let sum = 0;
    for (let i = 0; i < 1500; i++) {
      const item = items[Math.floor(random() * items.length)];
      const r = rate('choose', item, random() < chance(item, level));
      if (i >= 500) sum += r;
    }
    assert.ok(Math.abs(sum / 1000 - level) < 150, `${rank} is rated ${Math.round(sum / 1000)}`);
  }
});

test('a miss comes back, and five solved returns let it go', () => {
  remember('x', false);
  assert.equal(due().length, 0, 'not today');
  for (let i = 0; i < 5; i++) {
    state.again.x.due = today();
    assert.deepEqual(due(), ['x']);
    remember('x', true);
  }
  assert.equal(state.again.x, undefined);
});
