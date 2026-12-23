import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { losses, mistakes } from '../web/js/slips.js';

/** A game where the lead goes through these values, one more than there are moves. */
const game = (leads, more = {}) => ({
  me: 1, moves: leads.slice(1).map((_, i) => i), looks: leads.map((l) => [1 / (1 + Math.exp(-l / 12)), l]), ...more,
});

test('only your own moves count, from either side', () => {
  const g = game([0, -6, 1, 1, 1]);
  assert.deepEqual(losses(g), [6, 0]);
  assert.deepEqual(mistakes(g, 10).map((s) => s.n), [0]);
  assert.deepEqual(mistakes({ ...g, me: 2 }, 10).map((s) => s.n), [1]);
});

test('when you give stones White moves first', () => {
  assert.deepEqual(losses(game([0, 6, 6], { me: 2, give: 3 })), [6]);
});

test('a strong player is shown smaller mistakes', () => {
  const g = game([0, -3, -3, -3]);
  assert.equal(mistakes(g, 5).length, 0);
  assert.equal(mistakes(g, 26).length, 1);
});

test('the three biggest, in the order they were played', () => {
  const g = game([0, -5, -5, -14, -14, -20, -20, -30]);
  assert.deepEqual(mistakes(g, 10).map((s) => s.n), [2, 4, 6]);
});

test('nothing to learn in a game that is long decided', () => {
  assert.deepEqual(mistakes(game([60, 50, 50]), 26), []);
});
