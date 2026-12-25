/** Writes the words of the desktop's training tools into a module: words.mjs <properties> <module>. */
import { readFileSync, writeFileSync } from 'node:fs';

/** The tools the phone has; a key begins with one of these. */
const TOOLS = ['GrillMe', 'Study', 'CoachPanel', 'HumanSlTraining', 'HumanSlGame', 'TsumegoSolve'];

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
  'Strength.deeper': 'A grade needs a deeper analysis of the game.',
  'Strength.sure': '±{0} ranks, from {1}',
  'Strength.none': 'Your level appears here once your Fox games are analysed.',
  'Strength.line': 'From {0} to {1}',
};
/** Single words of other parts of the desktop. */
const SINGLE = /^Progress\.level\./;

const [from, to] = process.argv.slice(2);
const words = {};
/* a line that ends in one backslash goes on in the next */
for (const line of readFileSync(from, 'utf8').replace(/\\\r?\n\s*/g, '').split(/\r?\n/)) {
  const m = /^\s*([\w.]+)\s*[=:]\s*(.*)$/.exec(line);
  if (!m || (!TOOLS.includes(m[1].split('.')[0]) && !SINGLE.test(m[1]))) continue;
  /* on a phone nobody clicks */
  words[m[1]] = m[2].replace(/\b(C|c)lick\b/g, (_, c) => (c === 'C' ? 'Tap' : 'tap')).replace(/\\(u([0-9a-fA-F]{4})|.)/g, (_, c, code) => (code
    ? String.fromCharCode(parseInt(code, 16)) : { n: '\n', t: '\t', r: '\r' }[c] ?? c));
}
Object.assign(words, OTHER, OWN);
writeFileSync(to, `export const WORDS = ${JSON.stringify(words, null, 1)};\n`);
