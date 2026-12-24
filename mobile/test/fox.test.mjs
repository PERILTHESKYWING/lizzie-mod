import assert from 'node:assert/strict';
import { test } from 'node:test';
import { games, rankOf, read, resultOf, sgf, understand } from '../web/js/fox.js';

test('ranks: kyu, dan and professional', () => {
  assert.deepEqual([0, 17, 18, 26, 100, 108].map(rankOf), ['18k', '1k', '1d', '9d', 'P1d', 'P9d']);
});

test('results: resignation, time, stones turned into points, and no margin', () => {
  assert.equal(resultOf({ winner: 2, point: -1, rule: 0 }), 'W+R');
  assert.equal(resultOf({ winner: 1, point: -2, rule: 1 }), 'B+T');
  assert.equal(resultOf({ winner: 1, point: 225, rule: 1 }), 'B+4.5');
  assert.equal(resultOf({ winner: 2, point: 650, rule: 0 }), 'W+6.5');
  assert.equal(resultOf({ winner: 2 }), 'W+');
  assert.equal(resultOf({ winner: 0 }), '');
});

test('a number, a name with its number, and share links', () => {
  assert.deepEqual(understand(' 123456 '), { uid: '123456' });
  assert.deepEqual(understand('someone (123456)'), { uid: '123456' });
  assert.deepEqual(understand('https://h5.foxwq.com/x?uid=5&chessid=1794450384010001751&a=1'), { game: '1794450384010001751' });
  assert.equal(understand('someone'), null);
});

test('a page of games; games without a number are left out', async () => {
  const asked = [];
  globalThis.fetch = async (url) => {
    asked.push(url);
    return { ok: true, json: async () => ({ chesslist: [{ chessid: '17', blacknick: 'a', whitenick: 'b', blackdan: 20, whitedan: 17, movenum: 174, winner: 1, point: -1, starttime: '2026-11-12 10:26:24' }, {}] }) };
  };
  assert.deepEqual(await games('1 2'), [{ id: '17', date: '2026-11-12 10:26', black: 'a', white: 'b', blackRank: '3d', whiteRank: '1k', moves: 174, result: 'B+R' }]);
  assert.match(asked[0], /dstuid=1%202&type=1&lastcode=0/);
  assert.equal(read({ chessid: 5 }).black, '?');
});

test('no connection and empty answers are said in words', async () => {
  globalThis.fetch = async () => {
    throw new TypeError('Failed to fetch');
  };
  await assert.rejects(games('1'), /could not be reached/);
  globalThis.fetch = async () => ({ ok: false, status: 502 });
  await assert.rejects(games('1'), /502/);
  globalThis.fetch = async () => ({ ok: true, json: async () => ({}) });
  await assert.rejects(sgf('1'), /no moves/);
});
