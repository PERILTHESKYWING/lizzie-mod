import { flat } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Board } from '../web/js/board.js';
import { count, gives } from '../web/js/bot.js';

test('gives up only when it is hopeless, late, and for a while', () => {
  const lost = { win: 0.99, lead: 30 };
  assert.equal(gives(9, 24, 2, [lost, lost, lost]), true);
  assert.equal(gives(9, 24, 2, [lost, lost]), false);
  assert.equal(gives(9, 24, 2, [lost, { win: 0.9, lead: 30 }, lost]), false);
  assert.equal(gives(9, 24, 1, [lost, lost, lost]), false);
  assert.equal(gives(9, 10, 2, [lost, lost, lost]), false);
});

test('counting takes dead stones off and gives each group one owner', () => {
  const b = new Board(9);
  for (let y = 0; y < 9; y++) {
    b.stones[y * 9 + 4] = 1;
    b.stones[y * 9 + 5] = 2;
  }
  b.stones[0] = 2;
  b.taken = [0, 3, 1];
  const ownership = Float32Array.from({ length: 81 }, (_, p) => (p % 9 <= 4 ? 0.9 : -0.9));
  const area = count(ownership, b, 7.5);
  assert.deepEqual(area.dead, [0]);
  assert.equal(area.margin, 45 - 36 - 7.5);
  /* territory: 35 empty points, one dead stone counted twice, 3 prisoners against 27 points and 1 */
  assert.equal(count(ownership, b, 6.5, true).margin, 35 + 2 + 3 - 27 - 1 - 6.5);
});

test('points nobody owns count for nobody', () => {
  assert.equal(count(flat(81, 0.1), new Board(9), 0).margin, 0);
});
