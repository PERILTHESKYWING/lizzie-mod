import assert from 'node:assert/strict';
import { existsSync, readFileSync, readdirSync } from 'node:fs';
import { test } from 'node:test';
import { THEMES } from '../web/js/themes.js';
import '../web/logic/files.js';

const web = new URL('../web/', import.meta.url);
/* the list as the phone's browser builds it */
const [list, letters] = new Function('self', 'importScripts', `${readFileSync(new URL('sw.js', web), 'utf8')}; return [FILES, LETTERS];`)({ addEventListener() {} }, () => {});

test('the offline copy names every file the app loads, and only files that exist', () => {
  for (const file of [...list, letters]) assert.ok(existsSync(new URL(file, web)), `${file} is missing`);
  for (const folder of ['js', 'logic', 'sound', 'engine', 'fonts', ...Object.keys(THEMES).map((t) => `themes/${t}`)]) {
    for (const { name: file } of readdirSync(new URL(folder, web), { withFileTypes: true }).filter((f) => f.isFile())) {
      if (/\.lznet$|^OFL|LICEN[SC]E/.test(file) || `${folder}/${file}` === letters) continue;
      assert.ok(list.includes(`${folder}/${file}`), `${folder}/${file} would be missing without a connection`);
    }
  }
});

test("what the desktop's code reads comes along", () => {
  const { lizzieBrought: brought } = globalThis;
  for (const file of ['/practice/puzzles.jsonl', '/models/strength/xgboost20tun_booster.json', '/fonts/BarlowSemiCondensed-Bold.ttf',
    '/assets/progress/valley.jpg', '/assets/grill-me/misty-pines.jpg', '/explorer/traditional-simplified.txt']) {
    assert.ok(brought.includes(file), file);
  }
  /* and not all of Lizzie's 30 MB */
  assert.ok(brought.length < 100, `${brought.length} files`);
});

test('every theme has all its pictures', () => {
  for (const [key, t] of Object.entries(THEMES)) {
    for (const [colour, n] of [['black', t.black], ['white', t.white]]) {
      for (let i = 0; i < n; i++) assert.ok(existsSync(new URL(`themes/${key}/${colour}${i}.webp`, web)), `${key} ${colour}${i}`);
    }
  }
});
