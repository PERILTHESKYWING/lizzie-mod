import { engine, flat } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Board, PASS } from '../web/js/board.js';
import { RANKS, choose, count, gives, patience } from '../web/js/bot.js';
import { Position } from '../web/js/position.js';

const empty = () => new Position(new Board(9));
/** Likes these moves; Black's lead is given by the last move played. */
const likes = (shares, leads = {}, owner = 0.2) => engine((key, p) => {
  const last = p.moves[p.moves.length - 1];
  return [last ? leads[last.point] ?? 0 : 0, shares, owner];
});

test('levels run from 20 kyu to 9 dan', () => {
  assert.deepEqual([RANKS[0], RANKS[19], RANKS[20], RANKS[28], RANKS.length], ['20k', '1k', '1d', '9d', 29]);
});

test('below 3 dan a move is drawn and played, blunder or not', async () => {
  assert.equal((await choose(empty(), '5k', likes({ 40: 1 }, { 40: -50 }))).move, 40);
});

test('the prediction is asked for the rank that plays', async () => {
  const asked = [];
  await choose(empty(), '7k', engine((key, p, options) => {
    asked.push(options.profile);
    return [0, { 40: 1 }];
  }));
  assert.ok(asked.includes('rank_7k'));
});

test('a strong opponent takes back what loses too much', async () => {
  const look = likes({ 40: 0.95, 20: 0.05 }, { 40: -30, 20: -1 });
  for (let i = 0; i < 20; i++) assert.equal((await choose(empty(), '9d', look)).move, 20);
});

test('when every move loses, the least bad one is played', async () => {
  const look = likes({ 40: 0.5, 20: 0.3, 24: 0.2 }, { 40: -30, 20: -12, 24: -20 });
  assert.equal((await choose(empty(), '9d', look)).move, 20);
});

test('patience shrinks with rank', () => {
  assert.equal(patience('2d'), Infinity);
  assert.ok(patience('4d') > patience('8d'));
});

test('the noise at the end of the prediction is never played', async () => {
  const shares = { 40: 0.9 };
  for (let p = 0; p < 20; p++) shares[p] = 0.005;
  for (let i = 0; i < 200; i++) assert.equal((await choose(empty(), '9k', likes(shares))).move, 40);
});

test('answers a pass with a pass when everything is settled', async () => {
  const p = empty().play(40).play(PASS);
  assert.equal((await choose(p, '1d', likes({ 20: 1 }, {}, 0.95))).move, PASS);
  assert.equal((await choose(p, '1d', likes({ 20: 1 }, {}, 0.1))).move, 20);
});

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
