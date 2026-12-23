/** What the phone remembers. Everything stays on the phone; Settings can export it as one file. */
export const RANKS = [];
for (let k = 20; k >= 1; k--) RANKS.push(k + 'k');
for (let d = 1; d <= 9; d++) RANKS.push(d + 'd');

/** Ratings run 100 points per rank: 20k is 0, 9d is 2800. */
export const rankOf = (rating) =>
  rating >= 2950 ? '9d+' : RANKS[Math.max(0, Math.min(28, Math.round(rating / 100)))];

const KEY = 'zheng';
const FRESH = {
  v: 1,
  rung: null,
  /** Results since arriving on this rung, newest last: 1 won, 0 lost. */
  run: [],
  broken: false,
  /** After the ladder: how many stones you give a 9 dan. 1 means no komi. */
  give: 0,
  read: { r: 0, n: 0 },
  choose: { r: 0, n: 0 },
  count: { off: null, n: 0 },
  seen: {},
  again: {},
  days: {},
  /** Finished games, oldest first; the one being played; positions from your own games. */
  games: [],
  game: null,
  mine: {},
  spent: { ai: 0 },
  set: { theme: 'evening', sound: true, buzz: true, confirm: true, size: 19 },
};

function load() {
  try {
    const saved = JSON.parse(localStorage.getItem(KEY));
    if (saved && saved.v === 1) {
      return { ...structuredClone(FRESH), ...saved, set: { ...FRESH.set, ...saved.set } };
    }
  } catch {
    /* a damaged save starts fresh */
  }
  return structuredClone(FRESH);
}

export const state = load();

let saving = 0;
let replaced = false;
export function save() {
  clearTimeout(saving);
  saving = setTimeout(saveNow, 150);
}
export function saveNow() {
  clearTimeout(saving);
  if (replaced) return;
  try {
    localStorage.setItem(KEY, JSON.stringify(state));
  } catch {
    /* a private window or a full phone: it goes on without saving */
  }
}
addEventListener('pagehide', saveNow);

export function replaceState(next) {
  if (!next || next.v !== 1) throw new Error('This file is not a Zheng backup.');
  localStorage.setItem(KEY, JSON.stringify({ ...structuredClone(FRESH), ...next }));
  /* leaving the page must not write the old state over it */
  replaced = true;
  location.reload();
}

export const today = (at = new Date()) =>
  `${at.getFullYear()}-${String(at.getMonth() + 1).padStart(2, '0')}-${String(at.getDate()).padStart(2, '0')}`;

/** Today's entry; also keeps the end-of-day ratings the graphs are drawn from. */
export function day() {
  const key = today();
  const d = (state.days[key] ||= { done: 0, right: 0, off: [] });
  d.read = Math.round(state.read.r);
  d.choose = Math.round(state.choose.r);
  d.rung = state.rung;
  return d;
}

export function begin(rung) {
  state.rung = rung;
  state.run = [];
  state.read.r = state.choose.r = rung * 100;
  day();
  save();
}

/** Moves a chance along the rating scale: 400 points make even odds ten to one. */
const shifted = (p, points) => 1 / (1 + (1 / p - 1) * Math.pow(10, -points / 400));

/**
 * How likely a player of this rating is to get the question right. Problems have a rating of their
 * own (r). Game positions know what share of each rank plays a good move (s), and that is the
 * chance: in between two ranks it is read off the line between them.
 */
export function chance(item, rating) {
  if (item.r !== undefined) return shifted(0.5, rating - item.r);
  const known = Object.entries(item.s)
    .map(([rank, p]) => [RANKS.indexOf(rank) * 100, Math.max(0.02, Math.min(0.98, p))]);
  const next = known.findIndex(([at]) => at >= rating);
  if (next <= 0) {
    const [at, p] = known.at(next);
    return shifted(p, rating - at);
  }
  const [[low, p], [high, q]] = [known[next - 1], known[next]];
  return p + ((q - p) * (rating - low)) / (high - low);
}

/** Elo with a step that starts large and settles, so the first evening already finds the level. */
export function rate(skill, item, won) {
  const s = state[skill];
  const step = Math.max(22, 130 / (1 + s.n / 7));
  s.r = Math.max(0, Math.min(3300, s.r + step * ((won ? 1 : 0) - chance(item, s.r))));
  s.n++;
  day();
  save();
  return s.r;
}

/* ---- things missed come back: after 1, 3, 7, 16, 35 days, until solved each time ---- */
const GAPS = [1, 3, 7, 16, 35];
export function remember(id, right) {
  state.seen[id] = [today(), right ? 1 : 0];
  const card = state.again[id];
  if (!right) state.again[id] = { box: 0, due: later(1), missed: card ? card.missed + 1 : 1 };
  else if (card) {
    if (card.box + 1 >= GAPS.length) delete state.again[id];
    else {
      card.box++;
      card.due = later(GAPS[card.box]);
    }
  }
  save();
}
const later = (days) => today(new Date(Date.now() + days * 86400000));
export const due = () =>
  Object.entries(state.again)
    .filter(([, c]) => c.due <= today())
    .sort((a, b) => (a[1].due < b[1].due ? -1 : 1))
    .map(([id]) => id);

/* ---- the ladder ---- */
/**
 * Two wins in the last three games climb a rung; three losses in a row step one down. Past the last
 * rung the ladder is broken, and the scale goes on in stones given to the 9 dan.
 * @returns 1 up, -1 down, 0 stay
 */
export function gameOver(won) {
  state.run.push(won ? 1 : 0);
  const lastThree = state.run.slice(-3);
  let move = 0;
  if (won && lastThree.filter(Boolean).length >= 2) move = 1;
  else if (lastThree.length === 3 && !lastThree.some(Boolean)) move = -1;
  if (move) {
    state.run = [];
    if (state.broken) {
      const before = state.give;
      state.give = Math.max(1, Math.min(9, state.give + move));
      move = state.give - before;
    } else if (move === 1 && state.rung === 28) {
      state.broken = true;
      state.give = 1;
    } else {
      const before = state.rung;
      state.rung = Math.max(0, Math.min(28, state.rung + move));
      move = state.rung - before;
    }
  }
  day();
  save();
  return move;
}

/** What the ladder asks for next, in a few words. */
export function giveText(n) {
  return n <= 1 ? 'You give the 9d the first move.' : `You give the 9d ${n} stones.`;
}
