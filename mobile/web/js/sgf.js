import { BLACK, PASS, WHITE } from './board.js';
import { Kifu, Node } from './kifu.js';

/**
 * Game records in both directions, with branches, comments, marks and the analysis Lizzie keeps in
 * LZ properties, so a game analysed on the computer opens analysed on the phone and back.
 */

const LETTERS = 'ABCDEFGHJKLMNOPQRSTUVWXYZ';
/** Read into the record itself; everything else is carried along untouched. */
const KNOWN = new Set(['GM', 'FF', 'CA', 'AP', 'SZ', 'KM', 'RU', 'PB', 'PW', 'BR', 'WR', 'DT', 'RE',
  'EV', 'GN', 'HA', 'PL', 'B', 'W', 'AB', 'AW', 'AE', 'C', 'LZ', 'LZOP', 'TR', 'SQ', 'CR', 'MA', 'LB']);

export const nameOf = (point, size) => (point === PASS ? 'pass'
  : LETTERS[point % size] + (size - Math.floor(point / size)));

export function pointOf(name, size) {
  if (/^pass$/i.test(name)) return PASS;
  const x = LETTERS.indexOf(name[0].toUpperCase());
  const y = size - parseInt(name.slice(1), 10);
  return x < 0 || x >= size || !(y >= 0 && y < size) ? null : y * size + x;
}

/** The text of a file. Chinese programs still write GB18030, and often do not say so; others say what they write. */
export function decode(bytes) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    const [, says] = /CA\s*\[\s*(big5|shift[-_]jis|euc-jp|euc-kr)/i.exec(new TextDecoder('latin1').decode(bytes.slice(0, 2000))) || [];
    return new TextDecoder(says || 'gb18030').decode(bytes);
  }
}

/** The record as a plain tree of properties. */
function scan(text) {
  const root = { props: {}, next: [] };
  const stack = [];
  let node = null;
  let i = text.indexOf('(;');
  if (i < 0) i = text.search(/\(\s*;/);
  if (i < 0) throw new Error('This is not a game record.');
  while (i < text.length) {
    const c = text[i];
    if (c === '(') stack.push(node);
    else if (c === ')') {
      node = stack.pop() || null;
      if (!stack.length) break;
    } else if (c === ';') {
      const next = { props: {}, next: [] };
      (node || root).next.push(next);
      node = next;
    } else if (/[A-Za-z]/.test(c) && node) {
      let j = i;
      while (j < text.length && /[A-Za-z0-9]/.test(text[j])) j++;
      const key = text.slice(i, j).replace(/[a-z]/g, '');
      const values = [];
      for (;;) {
        let k = j;
        while (/\s/.test(text[k])) k++;
        if (text[k] !== '[') break;
        let v = '';
        for (k++; k < text.length && text[k] !== ']'; k++) {
          if (text[k] === '\\') {
            k++;
            /* a line that only goes on in the next one of the file */
            if (text[k] === '\r' && text[k + 1] === '\n') k++;
            if (text[k] === '\n' || text[k] === '\r') continue;
          }
          v += text[k] ?? '';
        }
        j = k + 1;
        values.push(v);
      }
      if (values.length) node.props[key] = (node.props[key] || []).concat(values);
      i = Math.max(j, i + 1);
      continue;
    }
    i++;
  }
  if (!root.next.length) throw new Error('This is not a game record.');
  return root.next[0];
}

const spot = (v, size) => {
  if (!v) return PASS;
  const x = v.charCodeAt(0) - 97;
  const y = v.charCodeAt(1) - 97;
  return v.length === 2 && x >= 0 && y >= 0 && x < size && y < size ? y * size + x : PASS;
};

/** Points of a set-up or mark property; "aa:cc" is a rectangle. */
function spots(values, size) {
  const list = [];
  for (const v of values || []) {
    const [a, b] = v.split(':');
    const p = spot(a, size);
    if (p === PASS) continue;
    const q = b ? spot(b, size) : p;
    for (let y = Math.floor(p / size); y <= Math.floor(q / size); y++) {
      for (let x = p % size; x <= q % size; x++) list.push(y * size + x);
    }
  }
  return list;
}

/** Reads an LZ property written for a position with this side to move. */
export function readAnalysis(text, size, toMove) {
  const cut = text.indexOf('\n');
  const head = (cut < 0 ? text : text.slice(0, cut)).trim().split(/\s+/);
  let at = 1;
  /* files from before engine names lost their spaces */
  while (at + 1 < head.length && !(isNumber(head[at]) && /^[0-9][0-9.,]*[kKmM]?$/.test(head[at + 1]))) at++;
  /* a result from before the position was changed is as good as none */
  if (at + 1 >= head.length || head.includes('stale=1')) return null;
  const black = toMove === BLACK;
  const win = 100 - Number(head[at]);
  const lead = Number(head[at + 2]);
  const moves = [];
  const body = cut < 0 ? '' : text.slice(cut + 1);
  for (const part of body.split(/\bmove (?=\S)/).slice(1)) {
    const word = (k) => (new RegExp(`(?:^|\\s)${k} (\\S+)`).exec(part) || [])[1];
    const point = pointOf(part.trim().split(/\s+/)[0], size);
    if (point === null) continue;
    const pv = [];
    for (const s of (/\spv ((?:(?:[A-Za-z]\d+|pass)\s*)+)/i.exec(part) || ['', ''])[1].trim().split(/\s+/)) {
      const p = s && pointOf(s, size);
      if (typeof p === 'number') pv.push(p);
    }
    moves.push({
      point,
      visits: Number(word('visits')) || 0,
      winrate: Number(word('winrate')) / 100,
      score: Number(word('scoreMean') ?? word('scoreLead') ?? NaN),
      prior: (Number(word('prior')) || 0) / 10000,
      order: Number(word('order')),
      pv: pv.length ? pv : [point],
    });
  }
  moves.sort((a, b) => a.order - b.order);
  moves.forEach((m) => delete m.order);
  let visits = Number(String(head[at + 1]).replace(/[kKmM,]/g, '')) || 0;
  if (/k$/i.test(head[at + 1])) visits *= 1000;
  if (/m$/i.test(head[at + 1])) visits *= 1e6;
  const own = /\bownership ([-\d.eE\s]+)/.exec(body);
  const ownership = own ? own[1].trim().split(/\s+/).map(Number) : null;
  return {
    visits: Math.round(visits),
    winrate: black ? win : 100 - win,
    score: Number.isFinite(lead) ? (black ? lead : -lead) : null,
    moves,
    ownership: ownership && ownership.length === size * size
      ? ownership.map((v) => (black ? v : -v)) : null,
  };
}

const isNumber = (s) => s !== '' && Number.isFinite(Number(s));

/** The same analysis as Lizzie writes it. */
export function writeAnalysis(a, size, toMove) {
  const black = toMove === BLACK;
  const win = black ? a.winrate : 100 - a.winrate;
  const head = `KataGo ${(100 - win).toFixed(1)} ${a.visits}`
    + (a.score === null ? '' : ` ${(black ? a.score : -a.score).toFixed(2)} 0 0`);
  const body = a.moves.map((m, i) => `move ${nameOf(m.point, size)} visits ${m.visits}`
    + ` winrate ${Math.round(m.winrate * 100)}`
    + (Number.isFinite(m.score) ? ` scoreMean ${m.score.toFixed(2)}` : '')
    + ` prior ${Math.round(m.prior * 10000)} order ${i}`
    + ` pv ${m.pv.map((p) => nameOf(p, size)).join(' ')}`).join(' info ');
  return body ? `${head}\n${body}` : head;
}

/** Reads a record. Throws an Error with a sentence for the player when it cannot. */
export function parse(text) {
  const top = scan(text);
  const fox = (top.props.AP || []).some((v) => /foxwq/i.test(v));
  if (fox) fromFox(top);
  const one = (k) => (top.props[k] || [''])[0].trim();
  const size = parseInt(one('SZ') || '19', 10);
  if (![9, 13, 19].includes(size)) throw new Error('Only 9x9, 13x13 and 19x19 boards work here.');
  let komi = one('KM') === '' ? 7.5 : inPoints(Number(one('KM')), fox, one('RU'));
  if (!Number.isFinite(komi) || Math.abs(komi) > 100) komi = 7.5;
  const kifu = new Kifu({
    size, komi: Math.round(komi * 2) / 2, rules: one('RU') || 'Chinese',
    info: {
      black: one('PB'), white: one('PW'), blackRank: rank(one('BR')), whiteRank: rank(one('WR')),
      result: one('RE'), date: one('DT'), event: one('EV') || one('GN'),
      handicap: parseInt(one('HA') || '0', 10) || 0,
    },
  });
  const jobs = [[top, null]];
  while (jobs.length) {
    const [from, parent] = jobs.pop();
    const node = read(kifu, from, parent);
    for (let i = from.next.length - 1; i >= 0; i--) jobs.push([from.next[i], node]);
  }
  return kifu;
}

/**
 * The komi as the desktop reads it (SGFParser): Fox writes 650 for 6.5 points and 50 for half a point, but under
 * Chinese rules 375 for 3.75 stones, which are 7.5 points; others write 3.75, too.
 */
function inPoints(komi, fox, rules) {
  let k = komi;
  if (Math.abs(k) >= (fox ? 50 : 200)) {
    k /= 100;
    if (Math.abs(k) <= 4 && (!fox || /chi/i.test(rules))) k *= 2;
  }
  return Math.abs(k % 1) === 0.25 || Math.abs(k % 1) === 0.75 ? 2 * k : k;
}

/** 9段 and 3级 as 9d and 3k. */
const rank = (s) => s.replace(/(\d+)\s*[段級级]/, (all, n) => n + (all.endsWith('段') ? 'd' : 'k'));

/**
 * Fox writes handicap stones as moves of Black in a row, and no komi for games under Japanese rules
 * although they are played with 6.5. A handicap of 1 is what it says: Black begins and gives no komi.
 */
function fromFox(top) {
  const stones = [];
  let node = top.next[0];
  while (node && node.props.B && node.props.B[0] && node.next.length < 2) {
    stones.push(node);
    [node] = node.next;
  }
  if (stones.length > 1) {
    const last = stones[stones.length - 1];
    top.props.AB = stones.map((n) => n.props.B[0]);
    top.props.HA = [String(stones.length)];
    top.next = last.next;
  } else if (!Number((top.props.KM || ['0'])[0]) && Number((top.props.HA || ['0'])[0]) !== 1) {
    top.props.KM = [/chi/i.test((top.props.RU || [''])[0]) ? '7.5' : '6.5'];
  }
}

function read(kifu, from, parent) {
  const { size } = kifu;
  const { props } = from;
  let node = parent || kifu.root;
  const setup = props.AB || props.AW || props.AE;
  const colour = props.B ? BLACK : props.W ? WHITE : 0;
  if (setup) {
    const board = node.board.copy();
    for (const p of spots(props.AB, size)) board.stones[p] = BLACK;
    for (const p of spots(props.AW, size)) board.stones[p] = WHITE;
    for (const p of spots(props.AE, size)) board.stones[p] = 0;
    board.ko = -1;
    let { toMove } = node;
    if (props.PL) toMove = /^[wW2]/.test(props.PL[0]) ? WHITE : BLACK;
    else if (!parent && props.AB && !props.AW) toMove = kifu.info.handicap === 0 && props.AB.length < 2 ? BLACK : WHITE;
    if (parent) {
      node = new Node(parent, board, toMove);
      parent.next.push(node);
    } else {
      node.board = board;
      node.toMove = toMove;
    }
  } else if (props.PL && !parent) node.toMove = /^[wW2]/.test(props.PL[0]) ? WHITE : BLACK;
  if (colour) {
    const point = spot((props.B || props.W)[0], size);
    const next = kifu.add(node, point, colour);
    if (next) node = next;
  }
  /* who really plays next is what the record says, not whose turn it would be */
  const [after] = from.next;
  if (after && !props.PL) {
    if (after.props.B) node.toMove = BLACK;
    else if (after.props.W) node.toMove = WHITE;
  }
  if (props.C) node.comment = (node.comment ? `${node.comment}\n` : '') + props.C.join('\n');
  const lz = props.LZ || props.LZOP;
  if (lz) {
    const a = readAnalysis(lz[0], size, node.toMove);
    if (a) node.analysis = a;
  }
  for (const shape of ['TR', 'SQ', 'CR', 'MA']) {
    for (const p of spots(props[shape], size)) (node.marks ||= {})[p] = { shape };
  }
  for (const v of props.LB || []) {
    const [a, ...rest] = v.split(':');
    const p = spot(a, size);
    if (p !== PASS && rest.length) (node.marks ||= {})[p] = { label: rest.join(':') };
  }
  for (const [k, v] of Object.entries(props)) if (!KNOWN.has(k)) (node.extra ||= {})[k] = v;
  /* the record has one name of its own, the other one is carried along */
  if (props.GN && (props.EV || [''])[0].trim() && props.GN[0].trim()) (node.extra ||= {}).GN = props.GN;
  return node;
}

const safe = (s) => String(s).replace(/\\/g, '\\\\').replace(/\]/g, '\\]');

/** The record as text. */
export function write(kifu) {
  const { size, info, root } = kifu;
  const c = (p) => (p === PASS ? '' : String.fromCharCode(97 + (p % size), 97 + Math.floor(p / size)));
  const list = (key, points) => (points.length ? key + points.map((p) => `[${c(p)}]`).join('') : '');
  const stones = (board, colour) => [...board.stones.keys()].filter((p) => board.stones[p] === colour);
  const out = ['(;GM[1]FF[4]CA[UTF-8]AP[Lizzie]', `SZ[${size}]KM[${kifu.komi}]RU[${safe(kifu.rules)}]`];
  for (const [k, v] of [['PB', info.black], ['PW', info.white], ['BR', info.blackRank],
    ['WR', info.whiteRank], ['EV', info.event], ['DT', info.date], ['RE', info.result]]) {
    if (v) out.push(`${k}[${safe(v)}]`);
  }
  if (info.handicap > 1) out.push(`HA[${info.handicap}]`);
  if (root.board.stones.some(Boolean)) {
    out.push(list('AB', stones(root.board, BLACK)), list('AW', stones(root.board, WHITE)));
  }
  /* black stones alone look like a handicap, after which White plays */
  if (root.toMove === WHITE) out.push('PL[W]');
  else if (root.board.stones.some(Boolean)) out.push('PL[B]');
  const body = (node) => {
    let s = '';
    if (node.move) s += `;${node.move.colour === BLACK ? 'B' : 'W'}[${c(node.move.point)}]`;
    else if (node.parent) {
      const was = node.parent.board.stones;
      const now = node.board.stones;
      const changed = (colour) => [...now.keys()].filter((p) => now[p] === colour && was[p] !== colour);
      s += `;${list('AB', changed(BLACK))}${list('AW', changed(WHITE))}${list('AE', changed(0))}`
        + `PL[${node.toMove === BLACK ? 'B' : 'W'}]`;
    }
    if (node.comment) s += `C[${safe(node.comment)}]`;
    if (node.marks) {
      for (const shape of ['TR', 'SQ', 'CR', 'MA']) {
        s += list(shape, Object.keys(node.marks).filter((p) => node.marks[p].shape === shape).map(Number));
      }
      const labels = Object.keys(node.marks).filter((p) => node.marks[p].label);
      if (labels.length) s += `LB${labels.map((p) => `[${c(Number(p))}:${safe(node.marks[p].label)}]`).join('')}`;
    }
    if (node.analysis) s += `LZ[${safe(writeAnalysis(node.analysis, size, node.toMove))}]`;
    if (node.extra) {
      for (const [k, v] of Object.entries(node.extra)) s += k + v.map((x) => `[${safe(x)}]`).join('');
    }
    return s;
  };
  const jobs = [root];
  while (jobs.length) {
    const job = jobs.pop();
    if (typeof job === 'string') {
      out.push(job);
      continue;
    }
    out.push(body(job));
    if (job.next.length === 1) jobs.push(job.next[0]);
    else for (let i = job.next.length - 1; i >= 0; i--) jobs.push(')', job.next[i], '(');
  }
  return `${out.join('')})`;
}
