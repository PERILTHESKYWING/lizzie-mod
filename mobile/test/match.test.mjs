import { engine } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, PASS, WHITE } from '../web/js/board.js';
import { Kifu } from '../web/js/kifu.js';
import { Match, inWords } from '../web/js/match.js';

const against = (kifu, bot, book, colour = WHITE) => {
  const look = { look: engine(book), lanes: 1 };
  const ends = [];
  const m = new Match({ bot, colour }, {
    onMove: (point, node) => {
      const next = kifu.add(node, point);
      if (kifu.current === node) kifu.current = next;
      return next;
    },
    onEnd: (what) => ends.push(what), onState: () => {}, engines: { human: look, kata: look }, pause: 0,
  });
  return { m, ends };
};
const human = { kind: 'human', rank: '5k' };

test('it answers when it is its turn, and only then', async () => {
  const k = new Kifu({ size: 9 });
  const { m } = against(k, human, () => [0, { 40: 1 }]);
  await m.turn(k);
  assert.equal(k.current.number, 0);
  k.play(20);
  await m.turn(k);
  assert.deepEqual([k.current.number, k.current.move.point], [2, 40]);
});

test('KataGo plays its best move, also when it may look only once', async () => {
  for (const visits of [1, 20]) {
    const k = new Kifu({ size: 9 });
    const { m } = against(k, { kind: 'katago', visits }, () => [0, { 40: 0.2, 50: 0.8 }], BLACK);
    await m.turn(k);
    assert.equal(k.current.move.point, 50);
  }
});

test('its move goes where it was asked for, even if you look elsewhere meanwhile', async () => {
  const k = new Kifu({ size: 9 });
  const { m } = against(k, human, () => [0, { 40: 1 }]);
  k.play(20);
  const going = m.turn(k);
  k.current = k.root;
  await going;
  assert.equal(k.current, k.root);
  assert.equal(k.root.main.main.move.point, 40);
});

test('taking back a move stops its thinking', async () => {
  const k = new Kifu({ size: 9 });
  const { m } = against(k, human, () => [0, { 40: 1 }]);
  k.play(20);
  const going = m.turn(k);
  m.stop();
  k.undo();
  await going;
  assert.equal(k.root.next.length, 0);
  assert.equal(m.thinking, false);
});

test('two passes end it with a count', async () => {
  const k = new Kifu({ size: 9 });
  const { m, ends } = against(k, human, () => [70, { 40: 1 }, 0.98]);
  k.play(20);
  k.add(k.current, 21);
  k.current = k.current.main;
  k.play(PASS);
  await m.turn(k);
  await new Promise((yes) => setTimeout(yes, 5));
  assert.equal(k.current.move.point, PASS);
  assert.deepEqual(ends.map((e) => e.result), ['B+73.5']);
  assert.equal(ends[0].dead.length, 1);
});

test('an engine that fails says so and can be asked again', async () => {
  const k = new Kifu({ size: 9 });
  let down = true;
  const { m } = against(k, human, () => {
    if (down) throw new Error('No connection.');
    return [0, { 40: 1 }];
  });
  k.play(20);
  await m.turn(k);
  assert.deepEqual([m.error, m.thinking], ['No connection.', false]);
  down = false;
  await m.turn(k);
  assert.deepEqual([m.error, k.current.number], [null, 2]);
});

test('results in words', () => {
  assert.equal(inWords('B+R'), 'Black wins by resignation.');
  assert.equal(inWords('W+0.5'), 'White wins by 0.5 points.');
  assert.equal(inWords('W+1'), 'White wins by 1 point.');
  assert.equal(inWords('B+T'), 'Black wins on time.');
  assert.equal(inWords('0'), 'The game is a draw.');
  assert.equal(inWords('Void'), 'Void');
});
