import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, Board, PASS, WHITE } from '../web/js/board.js';
import { Position, areaMargin } from '../web/js/position.js';

const fill = (board, colour, ...points) => points.forEach((p) => (board.stones[p] = colour));
const line = (position, ...points) => points.reduce((p, m) => p.play(m), position);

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
  const ko = line(new Position(new Board(9)), 1, 2, 9, 12, 19, 20, 11, 10);
  assert.equal(ko.board.stones[11], 0, 'white took the stone');
  assert.equal(ko.play(11), null, 'taking back is not allowed');
  assert.equal(line(ko, 60, 70, 11).board.stones[10], 0);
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

test('a position keeps what the network needs, also on its way to a worker', () => {
  const p = line(new Position(new Board(9), { komi: 6.5, territory: true }), 40, 41, 42, PASS, 43, 44);
  assert.equal(p.boards.length, 3);
  assert.deepEqual(p.moves.map((m) => m.point), [41, 42, PASS, 43, 44]);
  const back = Position.unpack(structuredClone(p.pack()));
  assert.deepEqual([back.toMove, back.fullKomi, back.board.ko], [p.toMove, 7.5, p.board.ko]);
  assert.deepEqual(back.board.stones, p.board.stones);
});

test('two passes end the game', () => {
  const p = new Position(new Board(9)).play(PASS);
  assert.equal(p.over, false);
  assert.equal(p.play(PASS).over, true);
});

test('territory scoring takes a point for every stone, area scoring does not', () => {
  const area = line(new Position(new Board(9)), 40, 41, 42);
  assert.equal(area.fullKomi, 7.5);
  const territory = line(new Position(new Board(9), { territory: true }), 40, 41, 42);
  assert.equal(territory.fullKomi, 8.5);
  assert.equal(territory.play(PASS).fullKomi, 8.5);
});

test('the area of an unfinished board', () => {
  const b = new Board(9);
  for (let y = 0; y < 9; y++) fill(b, BLACK, y * 9 + 3);
  for (let y = 0; y < 9; y++) fill(b, WHITE, y * 9 + 5);
  assert.equal(areaMargin(b, 7.5), 36 - 36 - 7.5);
});
