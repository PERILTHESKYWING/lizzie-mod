import { BLACK, PASS } from './board.js';
import { RANKS, loss, problemOf, visitsText } from './colours.js';
import { nameOf } from './sgf.js';
import { el, fill } from './ui.js';

const $ = (id) => document.getElementById(id);
const signed = (v, digits = 1) => `${v < 0 ? '−' : v > 0 ? '+' : ''}${Math.abs(v).toFixed(digits)}`;

/** Writes a text only when it is another one, so nothing is laid out for nothing. */
function put(id, text) {
  const node = $(id);
  if (node.textContent !== text) node.textContent = text;
}

const closeness = (v) => `Accuracy ${v === null ? '–' : v >= 99.95 ? '100' : v.toFixed(1)}`;

/** Names, accuracy up to the move the record goes on with (as on the desktop), captures, komi, whose turn it is and Black's winrate as a bar. */
export function paintInfo(kifu, busy) {
  const { info, current } = kifu;
  const named = (name, rank, or) => (name ? `${name}${rank ? ` ${rank}` : ''}` : or);
  put('black-name', named(info.black, info.blackRank, 'Black'));
  put('white-name', named(info.white, info.whiteRank, 'White'));
  put('black-taken', `Captures ${current.board.taken[1]}`);
  put('white-taken', `Captures ${current.board.taken[2]}`);
  const [black, white] = accuracy([...kifu.path(), current.main].filter(Boolean));
  put('black-close', closeness(black));
  put('white-close', closeness(white));
  put('komi', `Komi ${kifu.komi}`);
  put('number', String(current.number));
  put('turn', current.toMove === BLACK ? 'Black to play' : 'White to play');
  $('turn').classList.toggle('busy', busy);
  const a = current.analysis;
  put('rate-black', a ? `B ${a.winrate.toFixed(1)}%` : 'B');
  put('rate-white', a ? `W ${(100 - a.winrate).toFixed(1)}%` : 'W');
  $('rate').classList.toggle('none', !a);
  $('rate-bar').style.width = `${a ? a.winrate : 50}%`;
}

/** The two texts under the winrate bar: who leads, and what the last move cost. */
export function standing(node) {
  const a = node.analysis;
  let lead = '';
  if (a && a.score !== null) {
    const s = a.score.toFixed(1);
    lead = Math.abs(a.score) < 0.05 ? 'Even' : `${a.score > 0 ? 'Black' : 'White'} leads by ${s.replace('-', '')}`;
  }
  const l = loss(node);
  let last = '';
  if (l) {
    const order = node.parent.analysis.moves.findIndex((m) => m.point === node.move.point);
    last = `Prev. move${order >= 0 ? `(#${order + 1})` : ''} ${signed(-l.win)}%`
      + (l.points === null ? '' : ` ${signed(-l.points)}pts`);
  }
  return [lead, last];
}

/** Lizzie's table of candidates. */
export class MoveTable {
  constructor(box, { onPick }) {
    this.box = box;
    box.addEventListener('click', (e) => {
      const row = e.target.closest('tr[data-point]');
      if (row) onPick(Number(row.dataset.point));
    });
  }

  show(node, moves, picked, text) {
    if (!moves.length) {
      fill(this.box, el('p', { className: 'empty' }, text));
      return;
    }
    const all = moves.reduce((s, m) => s + m.visits, 0) || 1;
    const next = node.main && node.main.move ? node.main.move.point : null;
    const bar = (part, colour) => el('i', {}, el('u', { style: `width:${Math.max(0, Math.min(100, part))}%;background:${colour}` }));
    const rows = moves.map((m, i) => el('tr', {
      className: [m.point === next && 'actual', m.point === picked && 'picked'].filter(Boolean).join(' '),
      'data-point': String(m.point),
    },
    el('td', {}, el('span', { className: 'order' }, String(i + 1)), nameOf(m.point, node.board.size),
      m.point === next ? el('em', {}, 'actual') : null),
    el('td', {}, m.winrate.toFixed(1), bar(m.winrate, '#5591da')),
    el('td', {}, visitsText(m.visits)),
    el('td', {}, ((100 * m.visits) / all).toFixed(1), bar((100 * m.visits) / all, '#6fae9d')),
    el('td', {}, Number.isFinite(m.score) ? m.score.toFixed(1) : '')));
    fill(this.box, el('table', {},
      el('thead', {}, el('tr', {}, ['Move', 'Win%', 'Visits', 'Share', 'Score'].map((t) => el('th', {}, t)))),
      el('tbody', {}, rows)));
  }
}

/** How often each side played what the engine likes, as Lizzie counts it: null without candidates. */
export function accuracy(line) {
  const sum = [0, 0, 0];
  const n = [0, 0, 0];
  for (const node of line) {
    const before = node.parent && node.parent.analysis;
    if (!node.move || !before || !before.moves.length) continue;
    const at = before.moves.findIndex((m) => m.point === node.move.point);
    const most = Math.max(...before.moves.map((m) => m.visits));
    sum[node.move.colour] += at === 0 ? 1 : at > 0 ? before.moves[at].visits / most : 0;
    n[node.move.colour]++;
  }
  return [1, 2].map((c) => (n[c] ? (100 * sum[c]) / n[c] : null));
}

/** The moves of the main line that lost the most, the worst first. */
export function problems(line, colour = 0) {
  return line.filter((n) => problemOf(n) >= 3 && (!colour || n.move.colour === colour))
    .map((node) => ({ node, rank: problemOf(node), ...loss(node) }))
    .sort((a, b) => (b.points ?? b.win / 2) - (a.points ?? a.win / 2));
}

export class ProblemList {
  constructor(box, { onGo, onAnalyse }) {
    this.box = box;
    this.colour = 0;
    /** The positions the rows lead to. */
    this.places = [];
    box.addEventListener('click', (e) => {
      const { at, colour, act } = (e.target.closest('[data-at], [data-colour], [data-act]') || { dataset: {} }).dataset;
      if (act) onAnalyse();
      else if (colour) {
        this.colour = Number(colour);
        this.show(...this.shown);
      } else if (at) onGo(this.places[at]);
    });
  }

  show(kifu, busy) {
    this.shown = [kifu, busy];
    const line = kifu.mainLine();
    const known = line.filter((n) => n.analysis).length;
    if (known < 2) {
      fill(this.box, el('p', { className: 'empty' }, line.length > 1
        ? 'Auto analysis finds the moves that lost the most.' : 'Open a game to see its problem moves.'),
      ...(line.length > 1 && !busy ? [el('button', { className: 'pill tint', 'data-act': 'analyse' }, 'Auto analysis')] : []));
      return;
    }
    const [black, white] = accuracy(line);
    const say = (v) => (v === null ? '–' : v.toFixed(1));
    const list = problems(line, this.colour);
    this.places = list.map(({ node }) => node.parent);
    const pick = (c, label) => el('button', { className: `pill${this.colour === c ? ' on' : ''}`, 'data-colour': String(c) }, label);
    fill(this.box,
      el('div', { className: 'filter' }, pick(0, 'All'), pick(1, 'Black'), pick(2, 'White'),
        black !== null || white !== null ? el('span', { className: 'second' }, `Accuracy ${say(black)} / ${say(white)}`) : null),
      list.length ? el('ul', {}, list.map(({ node, rank, win, points }, i) => el('li', {
        className: node.parent === kifu.current ? 'here' : '', 'data-at': String(i),
      },
      el('i', { className: node.move.colour === BLACK ? 'black' : 'white' }),
      el('b', {}, String(node.number)),
      el('span', {}, node.move.point === PASS ? 'Pass' : nameOf(node.move.point, kifu.size)),
      el('em', { style: `color:${['', '', '', '#e0ab55', '#ff6b66', '#d977d4'][rank]}` }, RANKS[rank].name),
      el('span', {}, `${signed(-win)}%`),
      el('span', {}, points === null ? '' : `${signed(-points)}pts`))))
        : el('p', { className: 'empty' }, 'No problem moves.'));
  }
}
