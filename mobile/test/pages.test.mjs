/*
 * Older pages of Progress are laid out twice, in the desktop's Progress...Page and the phone's Phone...Page. Something
 * new that is painted on the desktop's would be missing here without a word, so this says it.
 */
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

const DESKTOP = fileURLToPath(new URL('../../src/main/java/featurecat/lizzie/gui/', import.meta.url));
const PHONE = fileURLToPath(new URL('../logic/src/featurecat/lizzie/gui/', import.meta.url));

/** What the phone's page shows in its own way, under another name or not at all. */
const OTHERWISE = {
  ProgressFeatsPage: ['large'],
  ProgressGraphsPage: ['tile', 'large', 'then', 'legend'],
  ProgressLevelPage: ['hero', 'race', 'results', 'list'],
  ProgressMonthPage: ['best', 'facts'],
  ProgressPlayerPage: ['buttons', 'tiles', 'table', 'tile', 'heading', 'game'],
  ProgressTitlesPage: ['hero', 'way', 'shape', 'nameRoom'],
  ProgressWallPage: ['heading', 'rail', 'said', 'own', 'tag'],
};

/** The methods of a class: name, what it takes and what it does. */
function methods(code) {
  const found = new Map();
  for (const m of code.matchAll(/\n {2}(?:@\w+\s+)*(?:(?:private|protected|public|static|final) )*[\w<>[\].]+ (\w+)\(([^)]*)\)\s*(?:throws \w+ )?\{/g)) {
    const from = m.index + m[0].length;
    let end = from;
    for (let deep = 1; deep; end++) deep += { '{': 1, '}': -1 }[code[end]] || 0;
    const [takes, does] = found.get(m[1]) || ['', ''];
    found.set(m[1], [takes + m[2], does + code.slice(from, end)]);
  }
  return found;
}

/** Everything that is called by way of `begin`. */
function called(all, begin) {
  const seen = new Set(begin.filter((name) => all.has(name)));
  for (const name of seen) for (const [, next] of all.get(name)[1].matchAll(/(?<![\w.])(\w+)\(/g)) if (all.has(next)) seen.add(next);
  return seen;
}

for (const file of readdirSync(PHONE)) {
  const code = readFileSync(PHONE + file, 'utf8');
  const [, page] = /class Phone\w+Page extends (Progress\w+Page)/.exec(code) || [];
  if (!page) continue;
  test(`the phone shows all there is on ${page}`, () => {
    const desktop = methods(readFileSync(`${DESKTOP}${page}.java`, 'utf8'));
    const phone = called(new Map([...desktop, ...methods(code)]), ['paint', 'lay']);
    const painted = [...called(desktop, ['paint'])].filter((name) => /Graphics2D/.test(desktop.get(name)[0]));
    assert.ok(painted.length > 1, `${page}.paint calls nothing`);
    const missing = painted.filter((name) => !phone.has(name) && !OTHERWISE[page].includes(name));
    assert.deepEqual(missing, [], `${page} paints ${missing.join(', ')}, and ${file} does not: call it in its lay()`);
  });
}
