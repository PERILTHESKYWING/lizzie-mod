/**
 * What the desktop's code needs besides itself (build.sh): its words, and the pictures, fonts
 * and texts it reads from Lizzie's jar. Both are found in the code, so a new tool of the desktop brings its own.
 */
import { copyFileSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { basename, dirname, join } from 'node:path';
import { reached, where } from './classes.mjs';

const RESOURCES = '../../src/main/resources';
const WEB = '../web';
const OUT = `${WEB}/logic`;
/** Folders with much the phone does not use: only the files named one by one come along. */
const BY_NAME = ['/fonts/'];

/** What a phone does in another way than a window. */
const OTHER = {
  'Study.fox.about': 'Write your Fox name or number once. Every game you finish there is then analysed for you.',
  'Study.reel.copy': 'Share film', 'Study.reel.copied': 'The film is ready.',
  'Study.ghost.nobody': 'Nobody else has a ghost here.',
  'CoachPanel.showBest': 'AI move', 'CoachPanel.continue': 'Play on',
  'CoachPanel.hint.area': 'Look at the {0}', 'CoachPanel.stat.takeBacks': '{0} taken back', 'CoachPanel.why.mistake': 'Your win chance fell from {1} to {2}.',
};

/** Words the phone has besides those of the desktop. */
const OWN = {
  'Strength.title': 'Player strength',
  'Strength.game': 'This game',
  'Strength.you': 'You, from your Fox games',
  'Strength.moves': '{0}% AI moves, {1} points lost a move',
  'Strength.once': 'How they played here, ±{0} ranks',
  'Strength.few': 'Too few moves to judge.',
  'Strength.short': 'A game needs {0} moves for a grade.',
  'Strength.even': 'Only games on a 19×19 board without handicap get a grade.',
  'Strength.deeper': 'A grade needs a deeper analysis of the game.',
  'Strength.sure': '±{0} ranks, from {1}',
  'Strength.none': 'Your level appears here once your Fox games are analysed.',
  'Strength.line': 'From {0} to {1}',
};
/** All files below a folder, as "/a/b.txt". */
function files(folder, at = '') {
  return readdirSync(join(folder, at), { withFileTypes: true })
    .flatMap((e) => (e.isDirectory() ? files(folder, `${at}/${e.name}`) : [`${at}/${e.name}`]));
}

const literals = (code) => [...code.replace(/\/\*[\s\S]*?\*\/|^\s*\/\/.*$/gm, '').matchAll(/"((?:[^"\\\n]|\\.)*)"/g)].map((m) => m[1]);

/** What the classes that go to the phone say between quotes. */
const code = [...reached().keys()].filter((f) => !f.includes('/phoneapp/')).map((f) => literals(readFileSync(`${where.get(f)}/${f}.java`, 'utf8')));
/* the app's own pages may name a file of the desktop, or its words, too */
const app = ['style.css', ...readdirSync(`${WEB}/js`).map((f) => `js/${f}`)].map((f) => readFileSync(`${WEB}/${f}`, 'utf8'));

function resources() {
  const all = files(RESOURCES);
  const wanted = new Set();
  for (const said of code) {
    for (const word of said) {
      if (all.includes(word)) wanted.add(word);
      if (!/^\/.*\/$/.test(word)) continue;
      const inside = all.filter((f) => f.startsWith(word));
      for (const f of inside) if (!BY_NAME.includes(word) || said.includes(basename(f))) wanted.add(f);
    }
    for (const word of said) {
      const font = `/fonts/${word}`;
      if (word.endsWith('.ttf') && all.includes(font)) wanted.add(font);
    }
  }
  for (const text of app) for (const [, f] of text.matchAll(/\blogic(\/[\w./-]+\.\w+)/g)) if (all.includes(f)) wanted.add(f);
  return [...wanted].sort();
}

function words() {
  const all = readFileSync(`${RESOURCES}/l10n/DisplayStrings_en_US.properties`, 'utf8');
  const begins = new Set([...code.flat(), ...app.flatMap((text) => [...text.matchAll(/'([A-Z]\w+\.[\w.]*)'/g)].map((m) => m[1]))]
    .map((word) => (/^([A-Z]\w+)\./.exec(word) || [])[1]).filter(Boolean));
  const found = {};
  /* a line that ends in one backslash goes on in the next */
  for (const line of all.replace(/\\\r?\n\s*/g, '').split(/\r?\n/)) {
    const m = /^\s*([\w.]+)\s*[=:]\s*(.*)$/.exec(line);
    if (!m || !begins.has(m[1].split('.')[0])) continue;
    /* on a phone nobody clicks */
    found[m[1]] = m[2].replace(/\b(C|c)lick\b/g, (_, c) => (c === 'C' ? 'Tap' : 'tap')).replace(/\\(u([0-9a-fA-F]{4})|.)/g, (_, c, letter) => (letter
      ? String.fromCharCode(parseInt(letter, 16)) : { n: '\n', t: '\t', r: '\r' }[c] ?? c));
  }
  return Object.assign(found, OTHER, OWN);
}

const brought = resources();
for (const folder of new Set(files(OUT).map((f) => f.split('/')[1]).filter((f) => !/\.js$/.test(f)))) rmSync(`${OUT}/${folder}`, { recursive: true });
for (const f of brought) {
  mkdirSync(dirname(OUT + f), { recursive: true });
  copyFileSync(RESOURCES + f, OUT + f);
}
/* for the service worker, too, which is no module */
writeFileSync(`${OUT}/files.js`, `globalThis.lizzieBrought = ${JSON.stringify(brought, null, 1)};\n`);
writeFileSync(`${OUT}/words.js`, `export const WORDS = ${JSON.stringify(words(), null, 1)};\n`);
/* the Train menu, which is on the screen before the code is */
const { studyItems } = await import(`${OUT}/logic.js`);
writeFileSync(`${OUT}/items.js`, `export const ITEMS = ${studyItems()};\n`);
console.log(`${code.length} classes, ${brought.length} files`);
