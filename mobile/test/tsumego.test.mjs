import assert from 'node:assert/strict';
import { test } from 'node:test';
import { WORDS } from '../web/logic/words.js';

globalThis.lizzieWords = WORDS;
const { solve } = await import('../web/logic/tsumego.js');

/** The top left corner of a board of 9; the rest is empty. */
const board = (...rows) => rows.map((r) => r.padEnd(9, '.')).join('').padEnd(81, '.');

test('a straight three in the corner dies when the middle is taken', () => {
  const found = JSON.parse(solve(9, 9, board('...wb', 'wwwwb', 'bbbbb'), true));
  assert.equal(found.headline, WORDS['TsumegoSolve.result.cleanKill']);
  assert.equal(found.line[0], 1);
  assert.deepEqual(found.details, ['Only B9 works.']);
});

test('and lives when its owner takes it', () => {
  const found = JSON.parse(solve(9, 9, board('...wb', 'wwwwb', 'bbbbb'), false));
  assert.equal(found.headline, WORDS['TsumegoSolve.result.cleanLife']);
  assert.equal(found.line[0], 1);
});

test('a board with stones of one colour is no problem', () => {
  const found = JSON.parse(solve(9, 9, board('', '..b'), true));
  assert.equal(found.refusal, WORDS['TsumegoSolve.noStones']);
});
