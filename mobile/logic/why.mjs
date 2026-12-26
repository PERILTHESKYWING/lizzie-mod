/**
 * Says in a few lines why the phone's code could not be made: which class of the desktop asks for something the phone
 * has not, and how the phone came to that class. why.mjs <what Maven wrote>
 */
import { readFileSync } from 'node:fs';
import { DESKTOP, OWN, reached, where } from './classes.mjs';

/** So many classes, and so many things in each, are enough to see what is wrong. */
const MOST = 5;

const log = readFileSync(process.argv[2], 'utf8');
const errors = new Map();
for (const [, file, line, what] of log.matchAll(/^\[ERROR\] .*?\/target\/sources\/(\S+?)\.java:\[(\d+),\d+\] (.*(?:\n {2}\S.*)*)/gm)) {
  const said = `${line}: ${what.replace(/\s*\n\s*/g, ', ').replace(/, (symbol|location): +/g, ', $1 ')}`;
  /* Maven says each a second time, without the details */
  const at = errors.get(file) || new Set();
  if (![...at].some((s) => s.startsWith(said))) at.add(said);
  errors.set(file, at);
}
if (!errors.size) {
  /* TeaVM names what its library lacks with the way to it */
  console.log(log.split('\n').filter((l) => !/^Picked up|^\[WARN|^\s*$/.test(l)).slice(0, 60).join('\n'));
  process.exit();
}

const from = reached();
const order = [...from.keys()];

const short = (file) => file.slice(file.lastIndexOf('/') + 1);
const way = (file) => {
  const names = [];
  for (let f = file; f; f = from.get(f)) names.unshift(short(f));
  return names.join(' > ');
};
const worst = [...errors.keys()].sort((a, b) => (order.indexOf(a) + 1 || 1e6) - (order.indexOf(b) + 1 || 1e6));
console.log('The phone app is made of the desktop\'s own classes, and these do not work there:\n');
for (const file of worst.slice(0, MOST)) {
  const folder = { [OWN]: 'mobile/logic/src', [DESKTOP]: 'src/main/java' }[where.get(file)] || 'mobile/logic/src';
  console.log(`${folder}/${file}.java   (${way(file)})`);
  const said = [...errors.get(file)];
  for (const s of said.slice(0, MOST)) console.log(`  line ${s}`);
  if (said.length > MOST) console.log(`  and ${said.length - MOST} more`);
}
if (worst.length > MOST) console.log(`and ${worst.length - MOST} classes behind them.`);
console.log(`
Begin with the first one. A tool gets what it needs from StudyDesk or PracticeDesk, never from Lizzie.* or
LizzieFrame; what is missing in page/swing or page/awt is added in mobile/logic/src/page. See "One feature, built once"
in docs/MOD_NOTES.md.`);
