/** What you have set, kept on this phone. */
const KEY = 'lizzie';

const defaults = {
  theme: 'default', coords: true, numbers: false, candidates: true, label: 'winrate', next: true,
  sound: true, twice: false, power: 2, limit: 100, farLimit: 2000, quick: true, tab: 'graph', game: null,
  fox: '', grillHints: false,
  opponent: { kind: 'human', level: null, style: 'natural', mode: 'LIVE_FEEDBACK', visits: 10, colour: 'black', size: 19, handicap: 0, komi: 7.5, rules: 'Chinese' },
};

function read() {
  try {
    const kept = JSON.parse(localStorage.getItem(KEY)) || {};
    return { ...defaults, ...kept, opponent: { ...defaults.opponent, ...kept.opponent } };
  } catch {
    return { ...defaults };
  }
}

export const settings = read();

export function set(changes) {
  Object.assign(settings, changes);
  try {
    localStorage.setItem(KEY, JSON.stringify(settings));
  } catch {
    /* a private window keeps nothing; the app still works */
  }
}
