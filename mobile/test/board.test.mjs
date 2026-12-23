import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, Board, Game, PASS, WHITE } from '../web/js/board.js';

const fill = (board, colour, ...points) => points.forEach((p) => (board.stones[p] = colour));

test('a surrounded stone is captured', () => {
  const b = new Board(9);
  fill(b, WHITE, 40);
  fill(b, BLACK, 31, 39, 41);
  assert.deepEqual(b.play(49, BLACK), [40]);
  assert.equal(b.stones[40], 0);
  assert.equal(b.taken[BLACK], 1);
});

test('suicide is refused and leaves the board alone', () => {
  const b = new Board(9);
  fill(b, WHITE, 1, 9);
  assert.equal(b.play(0, BLACK), null);
  assert.equal(b.stones[0], 0);
});

test('a ko cannot be retaken at once, but later', () => {
  const g = new Game(9);
  /* black 1,9,11 around 10; white 2,12,20 around 11 */
  for (const p of [1, 2, 9, 12, 19, 20, 11, 10]) assert.notEqual(g.play(p), null);
  assert.equal(g.board.stones[11], 0, 'white took the stone');
  assert.equal(g.play(11), null, 'taking back is not allowed');
  g.play(60);
  g.play(70);
  assert.deepEqual(g.play(11), [10]);
});

test('undo and earlier positions', () => {
  const g = new Game(9);
  [40, 41, 42].forEach((p) => g.play(p));
  const early = g.upTo(1);
  assert.equal(early.toMove, WHITE);
  assert.equal(early.board.stones[41], 0);
  g.undo();
  assert.equal(g.board.stones[42], 0);
  assert.equal(g.toMove, BLACK);
});

test('own eyes: real, false in the corner, false in the middle', () => {
  const b = new Board(9);
  fill(b, BLACK, 1, 9, 10);
  assert.equal(b.fillsOwnEye(0, BLACK), true);
  fill(b, WHITE, 10);
  assert.equal(b.fillsOwnEye(0, BLACK), false);
  const c = new Board(9);
  fill(c, BLACK, 31, 39, 41, 49);
  assert.equal(c.fillsOwnEye(40, BLACK), true);
  fill(c, WHITE, 30, 50);
  assert.equal(c.fillsOwnEye(40, BLACK), false);
});

test('two passes end the game', () => {
  const g = new Game(9);
  g.play(PASS);
  assert.equal(g.over, false);
  g.play(PASS);
  assert.equal(g.over, true);
});
