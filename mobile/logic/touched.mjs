/** Reads names of changed files, from the root of the repository, and names those that go into the phone app. */
import { readFileSync } from 'node:fs';
import { DESKTOP, reached, where } from './classes.mjs';

const RESOURCES = 'src/main/resources/';
const changed = readFileSync(0, 'utf8').split('\n').filter(Boolean);
const classes = new Set([...reached().keys()].filter((f) => where.get(f) === DESKTOP).map((f) => `src/main/java/${f}.java`));
/* what is read from the jar is found when the code is made; other languages stay on the desktop */
const goes = (file) => (/^(mobile\/|\.github\/workflows\/mobile-app\.yml$)/.test(file) || classes.has(file)
  || file.startsWith(RESOURCES) && (!file.startsWith(`${RESOURCES}l10n/`) || file.endsWith('DisplayStrings_en_US.properties')));
for (const file of changed.filter(goes)) console.log(file);
