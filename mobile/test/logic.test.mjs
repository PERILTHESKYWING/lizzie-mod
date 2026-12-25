import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { test } from 'node:test';
import { WORDS } from '../web/logic/words.js';
import { words } from '../web/js/words.js';

/* what mobile/logic/build.sh made of the desktop's code */

const js = new URL('../web/js/', import.meta.url);
const sources = readdirSync(js).filter((f) => f.endsWith('.js')).map((f) => [f, readFileSync(new URL(f, js), 'utf8')]);

test('the training code has every function the app calls', async () => {
  const code = await import('../web/logic/logic.js');
  let calls = 0;
  for (const [file, text] of sources) {
    for (const [, name] of text.matchAll(/\bcode\.([a-zA-Z]+)\(/g)) {
      calls++;
      assert.equal(typeof code[name], 'function', `${file} calls ${name}`);
    }
  }
  assert.ok(calls > 30);
});

test('every word the app takes from the desktop is there', () => {
  let keys = 0;
  for (const [file, text] of sources) {
    for (const [, key] of text.matchAll(/(?:\bwords\(|\bWORDS\[)'([A-Za-z][\w.]*)'/g)) {
      keys++;
      assert.ok(key in WORDS, `${file} asks for ${key}`);
    }
  }
  assert.ok(keys > 20);
});

test('words fill in their values', () => {
  assert.equal(words('Progress.level.dan', '3.2'), '3.2 dan');
  assert.throws(() => words('No.such.word'));
});
