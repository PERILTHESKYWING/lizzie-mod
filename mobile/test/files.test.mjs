import test from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync, readdirSync } from 'node:fs';
import './stubs.mjs';
import { Game } from '../web/js/board.js';

const web = new URL('../web/', import.meta.url);
const list = [...readFileSync(new URL('sw.js', web), 'utf8').split('const FILES = [')[1].split('];')[0]
  .matchAll(/'([^']+)'/g)].map((m) => m[1]);

test('the offline copy names every file the app loads, and only files that exist', () => {
  for (const file of list) assert.ok(existsSync(new URL(file, web)), `${file} is missing`);
  for (const folder of ['js', 'data', 'sound', 'engine', 'fonts']) {
    for (const file of readdirSync(new URL(folder, web))) {
      if (/\.(lznet|txt)$/.test(file)) continue;
      assert.ok(list.includes(`${folder}/${file}`), `${folder}/${file} would be missing without a network`);
    }
  }
});

test('questions are well formed', () => {
  const read = (name) => JSON.parse(readFileSync(new URL(`data/${name}.json`, web), 'utf8'));
  const ids = new Set();
  const on = (p) => Number.isInteger(p) && p >= 0 && p < 361;
  const solvable = (nodes) => nodes.some(([, ok]) => ok);
  for (const q of read('read')) {
    ids.add(q.id);
    assert.ok(q.r >= 0 && q.r <= 3300, q.id);
    assert.equal(new Set([...q.b, ...q.w]).size, q.b.length + q.w.length, `${q.id}: a point holds two stones`);
    assert.ok(solvable(q.t), `${q.id} has no answer`);
    assert.ok(q.goal === undefined || ['live', 'kill', 'capture', 'save'].includes(q.goal), q.id);
  }
  for (const q of read('choose')) {
    ids.add(q.id);
    assert.ok(q.m.every(on), q.id);
    assert.equal(Math.min(...q.c.map(([, loss]) => loss)), 0, `${q.id}: the best move costs nothing`);
    assert.ok(q.c.every(([p]) => on(p)), q.id);
    assert.deepEqual(Object.keys(q.s), ['12k', '5k', '1d', '3d', '5d', '7d', '9d'], q.id);
  }
  for (const q of read('count')) {
    ids.add(q.id);
    assert.equal(q.o.length, 361, q.id);
    assert.ok(Math.abs(q.v) < 60, q.id);
  }
  assert.equal(ids.size, read('read').length + read('choose').length + read('count').length, 'an id is used twice');
});

test('every move of every question can be played', () => {
  const read = (name) => JSON.parse(readFileSync(new URL(`data/${name}.json`, web), 'utf8'));
  let lines = 0;
  for (const q of read('read')) {
    const setup = new Uint8Array(361);
    q.b.forEach((p) => (setup[p] = 1));
    q.w.forEach((p) => (setup[p] = 2));
    const walk = (nodes, moves) => nodes.forEach(([m, , kids]) => {
      const game = new Game(19, { setup });
      moves.forEach((p) => game.play(p));
      assert.notEqual(game.play(m), null, `${q.id}: ${[...moves, m]}`);
      lines++;
      if (Array.isArray(kids)) walk(kids, [...moves, m]);
    });
    walk(q.t, []);
  }
  assert.ok(lines > 420);
  for (const q of [...read('choose'), ...read('count')]) {
    const game = new Game(19, { komi: q.k });
    q.m.forEach((p, i) => assert.notEqual(game.play(p), null, `${q.id}: move ${i + 1}`));
    for (const [p] of q.c || []) assert.ok(game.board.legal(p, game.toMove), `${q.id}: ${p}`);
  }
});
