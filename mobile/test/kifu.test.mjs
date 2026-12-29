import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, PASS, WHITE } from '../web/js/board.js';
import { Kifu, byTerritory, handicapPoints } from '../web/js/kifu.js';

const game = (...moves) => {
  const k = new Kifu({ size: 9 });
  moves.forEach((m) => k.play(m));
  return k;
};
const points = (nodes) => nodes.filter((n) => n.move).map((n) => n.move.point);

test('another move makes a branch, the same move does not', () => {
  const k = game(40, 41, 42);
  k.current = k.root.main;
  k.play(50);
  assert.equal(k.onMainLine(), false);
  k.current = k.root.main;
  k.play(41);
  assert.equal(k.root.main.next.length, 2);
  assert.equal(k.onMainLine(), true);
  assert.deepEqual(points(k.mainLine()), [40, 41, 42]);
});

test('the line shown goes through where you are', () => {
  const k = game(40, 41, 42);
  k.current = k.root.main;
  k.play(50);
  k.play(51);
  k.current = k.current.parent;
  assert.deepEqual(points(k.line()), [40, 50, 51]);
});

test('undo takes back moves, deletions and a new main line, in that order', () => {
  const k = game(40, 41);
  k.current = k.root.main;
  k.play(50);
  k.promote();
  assert.deepEqual(points(k.mainLine()), [40, 50]);
  k.remove();
  assert.deepEqual(points(k.mainLine()), [40, 41]);
  k.undo();
  assert.deepEqual(points(k.mainLine()), [40, 50]);
  k.undo();
  assert.deepEqual(points(k.mainLine()), [40, 41]);
  k.undo();
  assert.equal(k.root.main.next.length, 1);
  assert.equal(k.undo() && k.undo(), true);
  assert.equal(k.empty, true);
  assert.equal(k.undo(), false);
});

test('undo after a move that is in the record goes back, and the record stays', () => {
  const k = game(40, 41, 42);
  k.undone = [];
  k.current = k.root;
  k.play(40);
  k.play(41);
  k.undo();
  assert.deepEqual(points(k.path()), [40]);
  k.undo();
  assert.deepEqual(points(k.mainLine()), [40, 41, 42]);
  assert.equal(k.current, k.root);
  /* also one that is played elsewhere than where you look */
  k.play(41, k.root.main);
  assert.equal(k.current, k.root);
  k.undo();
  assert.deepEqual(points(k.mainLine()), [40, 41, 42]);
});

test('what was deleted is no longer in the record', () => {
  const k = game(40, 41, 42);
  const gone = k.current;
  assert.equal(k.has(gone), true);
  k.remove(k.root.main.main);
  assert.deepEqual([k.has(gone), k.has(k.root.main), k.has(k.root)], [false, true, true]);
});

test('deleting all branches keeps the main line and can be undone', () => {
  const k = game(40, 41, 42);
  k.current = k.root.main;
  k.play(50);
  k.play(51);
  assert.equal(k.prune(), 1);
  assert.deepEqual(points(k.path()), [40], 'you stand where the branch left the main line');
  k.undo();
  assert.deepEqual(points(k.path()), [40, 50, 51]);
});

test('a place in the record is found again', () => {
  const k = game(40, 41, 42);
  k.current = k.root.main;
  k.play(50);
  assert.equal(k.at(k.way()), k.current);
  assert.equal(k.at([0, 9, 9]), k.root.main, 'as far as it goes');
});

test('handicap: the usual points, White first, and a point for each stone', () => {
  assert.deepEqual(handicapPoints(19, 2), [72, 288]);
  for (const n of [2, 3, 4, 5, 6, 7, 8, 9]) assert.equal(new Set(handicapPoints(19, n)).size, n);
  const k = Kifu.handicap(19, 4, { komi: 0.5 });
  assert.equal(k.root.toMove, WHITE);
  assert.equal(k.position().fullKomi, 4.5);
  k.rules = 'Japanese';
  assert.equal(k.position().fullKomi, 4.5, 'the network counts stones, Japanese rules do not');
});

test('the engine is asked with the last boards and moves', () => {
  const k = game(40, 41, 42, 43, 44, 45, 46);
  const p = k.position();
  assert.equal(p.boards.length, 3);
  assert.deepEqual(p.moves.map((m) => m.point), [42, 43, 44, 45, 46]);
  assert.equal(p.toMove, WHITE);
  assert.equal(p.boards[0].stones[45], 0);
});

test('Korean rules count territory, too', () => {
  assert.deepEqual(['Japanese', 'Korean', '日本', '韩国'].map(byTerritory), [true, true, true, true]);
  assert.deepEqual(['Chinese', 'AGA', '中国', ''].map(byTerritory), [false, false, false, false]);
});

test('two passes end the game, one does not', () => {
  const k = game(40, PASS);
  assert.equal(k.over(), false);
  k.play(PASS);
  assert.equal(k.over(), true);
  assert.equal(k.over(k.root), false);
  assert.equal(k.root.main.move.colour, BLACK);
});
