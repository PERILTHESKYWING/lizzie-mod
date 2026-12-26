/**
 * The classes of the phone's code: what the page calls (phoneapp), and whatever that names. A file in src takes the
 * place of the desktop's. It reads the sources only, so it knows without compiling them.
 */
import { readFileSync, readdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

export const OWN = fileURLToPath(new URL('src', import.meta.url));
export const DESKTOP = fileURLToPath(new URL('../../src/main/java', import.meta.url));
const ROOTS = ['featurecat/lizzie/phoneapp/Logic', 'featurecat/lizzie/phoneapp/Tsumego'];

function* javas(root, at) {
  for (const e of readdirSync(`${root}/${at}`, { withFileTypes: true })) {
    if (e.isDirectory()) yield* javas(root, `${at}/${e.name}`);
    else if (e.name.endsWith('.java')) yield `${at}/${e.name.slice(0, -5)}`;
  }
}

/** Where the source of each class is; it is called by its path, as "featurecat/lizzie/gui/StudyHome". */
export const where = new Map([DESKTOP, OWN].flatMap((root) => [...javas(root, 'featurecat')].map((file) => [file, root])));

const called = new Map();
for (const file of where.keys()) {
  const name = file.slice(file.lastIndexOf('/') + 1);
  called.set(name, [...(called.get(name) || []), file]);
}

/** The classes a class names: those it imports, and those beside it. */
function uses(file) {
  const code = readFileSync(`${where.get(file)}/${file}.java`, 'utf8').replace(/\/\*[\s\S]*?\*\/|\/\/.*|"(?:[^"\\\n]|\\.)*"/g, ' ');
  const folder = file.slice(0, file.lastIndexOf('/'));
  const names = new Set(code.replace(/^import .*$/gm, '').match(/\b[A-Z]\w*/g) || []);
  /* also one written out with its package, and one inside another that is imported */
  const full = new Set([...code.matchAll(/\bfeaturecat(?:\.[a-z]\w*)+\.[A-Z]\w*/g)].map((m) => m[0].replace(/\./g, '/')));
  return [...full, ...[...names].map((name) => `${folder}/${name}`)].filter((f) => where.has(f) && f !== file);
}

/** Every class that goes to the phone, with the one that brought it; the nearest to the page first. */
export function reached() {
  const from = new Map(ROOTS.map((root) => [root, null]));
  for (const file of from.keys()) for (const next of uses(file)) if (!from.has(next)) from.set(next, file);
  return from;
}
