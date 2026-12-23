import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Game, PASS } from '../web/js/board.js';
import { choose, count, gives, opponents, patience } from '../web/js/bot.js';
import { divine, mirrored, seigen } from '../web/js/eggs.js';

const flat = (n, v = 0) => new Float32Array(n).fill(v);
/** An engine that likes these moves: {point: share}, lead given by the last move played. */
const engine = (shares, leads = {}, owner = 0.2) => async (game) => {
  const n = game.size * game.size;
  const policy = flat(n + 1);
  for (const [p, v] of Object.entries(shares)) policy[Number(p) < 0 ? n : p] = v;
  const last = game.moves[game.moves.length - 1];
  return { policy, blackWin: 0.5, blackLead: last ? leads[last.point] ?? 0 : 0, ownership: flat(n, owner) };
};
const rank = (name) => opponents.findIndex((o) => o.name === name);

test('below 3 dan a move is drawn and played, blunder or not', async () => {
  const look = engine({ 40: 1 }, { 40: -50 });
  const { move, after } = await choose(new Game(9), rank('5k'), 1, { look });
  assert.equal(move, 40);
  assert.equal(after, undefined);
});

test('a strong opponent takes back what loses too much', async () => {
  const look = engine({ 40: 0.95, 20: 0.05 }, { 40: -30, 20: -1 });
  for (let i = 0; i < 20; i++) {
    const { move } = await choose(new Game(9), rank('9d'), 1, { look });
    assert.equal(move, 20);
  }
});

test('when every move loses, the least bad one is played', async () => {
  const look = engine({ 40: 0.5, 20: 0.3, 24: 0.2 }, { 40: -30, 20: -12, 24: -20 });
  const { move } = await choose(new Game(9), rank('9d'), 1, { look });
  assert.equal(move, 20);
});

test('patience shrinks with rank', () => {
  assert.equal(patience(rank('2d')), Infinity);
  assert.ok(patience(rank('4d')) > patience(rank('8d')));
  assert.ok(patience(rank('8d')) > patience(rank('2016')));
});

test('the noise at the end of the prediction is never played', async () => {
  const shares = { 40: 0.9 };
  for (let p = 0; p < 20; p++) shares[p] = 0.005;
  const look = engine(shares);
  for (let i = 0; i < 200; i++) {
    assert.equal((await choose(new Game(9), rank('9k'), 1, { look })).move, 40);
  }
});

test('answers a pass with a pass when everything is settled', async () => {
  const g = new Game(9);
  g.play(40);
  g.play(PASS);
  const look = engine({ 20: 1 }, {}, 0.95);
  assert.equal((await choose(g, rank('1d'), 1, { look })).move, PASS);
});

test('gives up only when it is hopeless, late, and for a while', () => {
  const g = new Game(9);
  for (let p = 0; p < 24; p++) g.moves.push({ point: p, colour: 1 + (p % 2) });
  const lost = { win: 0.99, lead: 30 };
  assert.equal(gives(g, 2, [lost, lost, lost]), true);
  assert.equal(gives(g, 2, [lost, lost]), false);
  assert.equal(gives(g, 2, [lost, { win: 0.9, lead: 30 }, lost]), false);
  assert.equal(gives(g, 1, [lost, lost, lost]), false);
  g.moves.length = 10;
  assert.equal(gives(g, 2, [lost, lost, lost]), false);
});

test('counting takes dead stones off and gives each group one owner', () => {
  const g = new Game(9, { komi: 7.5 });
  const { stones } = g.board;
  for (let y = 0; y < 9; y++) {
    stones[y * 9 + 4] = 1;
    stones[y * 9 + 5] = 2;
  }
  stones[0] = 2;
  const ownership = Float32Array.from({ length: 81 }, (_, p) => (p % 9 <= 4 ? 0.9 : -0.9));
  const { dead, margin } = count({ ownership }, g);
  assert.deepEqual(dead, [0]);
  assert.equal(margin, 45 - 36 - 7.5);
});

test('history is noticed', () => {
  const g = new Game(19);
  for (const [x, y] of [[16, 2], [3, 3], [3, 15], [15, 15], [9, 9]]) g.play(y * 19 + x);
  assert.equal(seigen(g, 1), true);
  assert.equal(seigen(g, 2), false);
  const m = new Game(19);
  for (let i = 0; i < 6; i++) {
    m.play(40 + i * 3);
    assert.equal(mirrored(m), false);
    m.play(360 - 40 - i * 3);
  }
  assert.equal(mirrored(m), true);
  assert.equal(divine({ opp: rank('2016') }, 77, 0.2), true);
  assert.equal(divine({ opp: rank('5d') }, 77, 0.2), false);
});
