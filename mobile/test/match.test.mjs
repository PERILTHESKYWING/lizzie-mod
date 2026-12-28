import { engine } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, PASS, WHITE } from '../web/js/board.js';
import { Kifu } from '../web/js/kifu.js';
import { Match, inWords, takeBack } from '../web/js/match.js';

/** A coach that plays `point` and thinks nothing of your moves, unless it is told to. */
const coach = (more = {}) => {
  const heard = [];
  const hear = (what) => (node) => heard.push(node ? `${what} ${node.number}` : what);
  return {
    heard, turn: hear('turn'), played: hear('played'), hold: hear('hold'), goOn: hear('goOn'), takenBack: hear('takenBack'), count: hear('count'),
    over: (result) => heard.push(`over ${result}`), keep: () => 'kept', judged: async () => '', reply: async () => ({ point: 40, pause: 0 }), ...more,
  };
};

const against = (kifu, bot, book, colour = WHITE, friend = coach()) => {
  const look = { look: engine(book), lanes: 1 };
  const ends = [];
  const m = new Match({ bot, colour }, {
    coach: async () => friend,
    onMove: (point, node) => {
      const next = kifu.add(node, point);
      if (kifu.current === node) kifu.current = next;
      return next;
    },
    onEnd: (what) => ends.push(what), onState: () => {}, engine: look, pause: 0,
  });
  return { m, ends };
};
const human = { kind: 'human', level: 'KYU_4' };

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

test('your move and the answer are taken back, also after the app was opened again', () => {
  const moves = (k) => k.mainLine().filter((n) => n.move).map((n) => n.move.point);
  const k = new Kifu({ size: 9 });
  [10, 11, 20, 40, 21, 41].forEach((p) => k.play(p));
  const m = new Match({ bot: human, colour: WHITE, from: 2 }, { onState: () => {} });
  /* nothing is remembered of the time before */
  k.undone = [];
  k.play(22);
  k.play(42);
  assert.equal(takeBack(k, m), true);
  assert.deepEqual(moves(k), [10, 11, 20, 40, 21, 41]);
  k.current = k.root;
  assert.equal(takeBack(k, m), true);
  assert.deepEqual(moves(k), [10, 11, 20, 40]);
  /* the AI had not answered yet */
  k.play(30);
  assert.equal(takeBack(k, m), true);
  assert.deepEqual([moves(k), k.current.toMove], [[10, 11, 20, 40], BLACK]);
  assert.equal(takeBack(k, m), true);
  assert.equal(takeBack(k, m), false, 'what was there before the game stays');
  assert.deepEqual(moves(k), [10, 11]);
  assert.equal(takeBack(k), false, 'and without a game only what was done is undone');
});

test('a game that began in the middle of a record never takes the record away', () => {
  const moves = (k) => k.mainLine().filter((n) => n.move).map((n) => n.move.point);
  const k = new Kifu({ size: 9 });
  [10, 11, 20, 40].forEach((p) => k.play(p));
  k.undone = [];
  k.current = k.root.main;
  const m = new Match({ bot: human, colour: BLACK, from: 1, own: 2 }, { onState: () => {} });
  /* you play what the record has, and the AI something else: one step back is both */
  k.play(11, k.current, m.own);
  k.play(30, k.current, m.own);
  assert.deepEqual(moves(k), [10, 11, 30]);
  assert.equal(takeBack(k, m), true);
  assert.deepEqual([k.current, moves(k)], [k.root.main, [10, 11, 20, 40]]);
  assert.equal(takeBack(k, m), false);
  assert.deepEqual([k.current, moves(k)], [k.root.main, [10, 11, 20, 40]]);
  /* also after the app was opened again */
  k.play(12, k.current, m.own);
  k.play(31, k.current, m.own);
  k.undone = [];
  assert.equal(takeBack(k, m), true);
  assert.equal(takeBack(k, m), false);
  assert.deepEqual([[...k.all()].length, moves(k)], [5, [10, 11, 20, 40]]);
});

test('two passes end it with a count', async () => {
  const k = new Kifu({ size: 9 });
  const friend = coach({ reply: async () => ({ point: PASS, pause: 0 }) });
  const { m, ends } = against(k, human, () => [70, { 40: 1 }, 0.98], WHITE, friend);
  k.play(20);
  k.add(k.current, 21);
  k.current = k.current.main;
  k.play(PASS);
  await m.turn(k);
  await new Promise((yes) => setTimeout(yes, 5));
  assert.equal(k.current.move.point, PASS);
  assert.deepEqual(ends.map((e) => e.result), ['B+73.5']);
  assert.equal(ends[0].dead.length, 1);
  assert.deepEqual(friend.heard, ['played 3', 'count 4', 'over B+73.5']);
});

test('an engine that fails says so and can be asked again', async () => {
  const k = new Kifu({ size: 9 });
  let down = true;
  const { m } = against(k, human, null, WHITE, coach({ reply: async () => {
    if (down) throw new Error('No connection.');
    return { point: 40, pause: 0 };
  } }));
  k.play(20);
  await m.turn(k);
  assert.deepEqual([m.error, m.thinking], ['No connection.', false]);
  down = false;
  await m.turn(k);
  assert.deepEqual([m.error, k.current.number], [null, 2]);
});

test('the coach hears of every turn, and gives up when it says so', async () => {
  const k = new Kifu({ size: 9 });
  let resign = false;
  const friend = coach({ reply: async () => ({ point: 40, pause: 0, resign }) });
  const { m, ends } = against(k, human, null, WHITE, friend);
  await m.turn(k);
  k.play(20);
  await m.turn(k);
  assert.deepEqual(friend.heard, ['turn 0', 'played 1', 'turn 2']);
  resign = true;
  k.play(21);
  await m.turn(k);
  assert.deepEqual([ends[0].result, k.current.number], ['B+R', 3]);
});

test('after a blunder the reply waits until you keep the move or take it back', async () => {
  const k = new Kifu({ size: 9 });
  const friend = coach({ judged: async () => 'blunder' });
  const { m } = against(k, human, null, WHITE, friend);
  k.play(20);
  await m.turn(k);
  assert.deepEqual([k.current.number, m.thinking, !!m.held], [1, false, true]);
  await m.goOn(k);
  assert.deepEqual([k.current.number, m.held], [2, null]);
  k.play(21);
  await m.turn(k);
  m.stop();
  k.undo();
  await m.takenBack(k);
  assert.deepEqual([k.current.number, m.held], [2, null]);
  assert.deepEqual(friend.heard.slice(-4), ['played 3', 'hold', 'takenBack 2', 'turn 2']);
});

test('results in words', () => {
  assert.equal(inWords('B+R'), 'Black wins by resignation.');
  assert.equal(inWords('W+0.5'), 'White wins by 0.5 points.');
  assert.equal(inWords('W+1'), 'White wins by 1 point.');
  assert.equal(inWords('B+T'), 'Black wins on time.');
  assert.equal(inWords('0'), 'The game is a draw.');
  assert.equal(inWords('Void'), 'Void');
});
