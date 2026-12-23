/** Reads and writes game records, including the analysis LizzieYzy stores in LZ properties. */

function tokens(text) {
  const root = { p: {}, k: [] };
  const stack = [];
  let node = null;
  let i = text.indexOf('(');
  if (i < 0) throw new Error('not a game record');
  while (i < text.length) {
    const c = text[i];
    if (c === '(') stack.push(node);
    else if (c === ')') node = stack.pop() || null;
    else if (c === ';') {
      const next = { p: {}, k: [] };
      (node || root).k.push(next);
      node = next;
    } else if (/[A-Za-z]/.test(c) && node) {
      let j = i;
      while (/[A-Za-z]/.test(text[j])) j++;
      const key = text.slice(i, j).replace(/[a-z]/g, '');
      const values = [];
      for (;;) {
        while (/\s/.test(text[j])) j++;
        if (text[j] !== '[') break;
        let v = '';
        j++;
        while (j < text.length && text[j] !== ']') {
          if (text[j] === '\\') j++;
          v += text[j++];
        }
        j++;
        values.push(v);
      }
      node.p[key] = (node.p[key] || []).concat(values);
      i = j;
      continue;
    }
    i++;
  }
  return root.k[0];
}

const LETTERS = 'ABCDEFGHJKLMNOPQRSTUVWXYZ';

/** The best moves of an LZ property: [point, points lost, share, pv], and Black's lead. */
function analysis(text, size, toMove) {
  const [head, body = ''] = text.split('\n');
  const h = head.trim().split(/\s+/);
  const point = (s) => {
    const x = LETTERS.indexOf(s[0].toUpperCase());
    const y = size - parseInt(s.slice(1), 10);
    return x < 0 || !(y >= 0) ? -1 : y * size + x;
  };
  const sign = toMove === 1 ? 1 : -1;
  const lead = h.length >= 4 ? Number(h[3]) : NaN;
  const win = (100 - Number(h[1])) / 100;
  const list = [];
  for (const part of body.split(/\bmove /).slice(1)) {
    const word = (k) => (new RegExp(`\\b${k} (\\S+)`).exec(part) || [])[1];
    const p = point(part.trim().split(/\s+/)[0]);
    const pv = (/\bpv ([A-Za-z0-9 ]+?)(?= (?:pvVisits|info|ownership)|$)/.exec(part.trim()) || ['', ''])[1];
    if (p < 0 || word('scoreMean') === undefined) continue;
    list.push({
      p, score: Number(word('scoreMean')), visits: Number(word('visits')),
      share: Number(word('prior')) / 10000,
      pv: pv.split(' ').filter((s) => /^[A-Za-z]\d+$/.test(s)).map(point).slice(1, 8),
    });
  }
  const top = list[0];
  return {
    look: Number.isFinite(lead)
      ? [sign === 1 ? win : 1 - win, Math.round(sign * lead * 10) / 10] : null,
    best: top
      ? list.filter((m) => m.visits >= Math.max(5, top.visits / 50))
        .map((m) => [m.p, Math.max(0, Math.round((top.score - m.score) * 10) / 10), m.share, m.pv])
      : null,
  };
}

export function parse(text) {
  const root = tokens(text);
  if (!root) throw new Error('not a game record');
  const first = (k) => (root.p[k] || [''])[0];
  const size = parseInt(first('SZ') || '19', 10);
  if (![9, 13, 19].includes(size)) throw new Error('boards of 9, 13 and 19 only');
  if (root.p.AB || root.p.AW) throw new Error('handicap games are not supported yet');
  const game = {
    size, komi: Number(first('KM')) || 7.5, names: ['', first('PB'), first('PW')],
    date: first('DT').slice(0, 10), result: first('RE'), moves: [], looks: [], best: {},
  };
  const note = (node) => {
    const n = game.moves.length;
    if (!node.p.LZ) return;
    const a = analysis(node.p.LZ[0], size, 1 + (n % 2));
    if (a.look) game.looks[n] = a.look;
    if (a.best && a.best.length) game.best[n] = a.best;
  };
  note(root);
  let node = root;
  while (node.k.length) {
    [node] = node.k;
    const colour = node.p.B ? 1 : node.p.W ? 2 : 0;
    if (!colour) continue;
    if (colour !== 1 + (game.moves.length % 2)) throw new Error('the players do not take turns');
    const v = (node.p.B || node.p.W)[0];
    const x = v.charCodeAt(0) - 97;
    const y = v.charCodeAt(1) - 97;
    game.moves.push(v.length === 2 && x < size && y < size ? y * size + x : -1);
    note(node);
  }
  return game;
}

/** A finished game as a record other programs can open. g.set: the handicap stones. */
export function write(g) {
  const c = (p) => (p < 0 ? '' : String.fromCharCode(97 + (p % g.size), 97 + Math.floor(p / g.size)));
  const names = g.me === 1 ? ['Me', g.opp] : [g.opp, 'Me'];
  const side = (g.won ? g.me : 3 - g.me) === 1 ? 'B' : 'W';
  const result = g.margin === null ? `${side}+R` : `${g.margin > 0 ? 'B' : 'W'}+${Math.abs(g.margin)}`;
  const first = g.give > 1 ? 1 : 0;
  const setup = first ? `HA[${g.give}]AB${g.set.map((p) => `[${c(p)}]`).join('')}` : '';
  return `(;GM[1]FF[4]CA[UTF-8]AP[Zheng]SZ[${g.size}]KM[${g.komi ?? 7.5}]RU[Chinese]${setup}PB[${names[0]}]PW[${names[1]}]`
    + `DT[${g.at}]RE[${result}]${g.moves.map((p, i) => `;${(i + first) % 2 ? 'W' : 'B'}[${c(p)}]`).join('')})`;
}
