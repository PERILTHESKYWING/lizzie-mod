import { PASS } from './board.js';

/**
 * A small search for the moments that deserve one: your own mistakes. One look at a position can miss
 * a reply; a few dozen looks along the lines that matter come close to a proper analysis, and end
 * by themselves, so the phone stays cool.
 */

const EXPLORE = 1.1;
/** Moves a judge would never think of are not worth a look. */
const FAINT = 0.004;

/** How good a look is for Black, -1..1: mostly who wins, a little by how much. */
const worth = (look) => (look.blackWin * 2 - 1) * 0.75 + Math.tanh(look.blackLead / 18) * 0.25;

class Node {
  constructor(game, look) {
    this.game = game;
    this.look = look;
    this.n = 1;
    this.sum = worth(look);
    this.lead = look.blackLead;
    this.kids = new Map();
    this.sign = game.toMove === 1 ? 1 : -1;
    const area = game.size * game.size;
    const list = [];
    look.policy.forEach((p, i) => {
      if (p >= FAINT) list.push([i === area ? PASS : i, p]);
    });
    this.moves = list.sort((a, b) => b[1] - a[1]).slice(0, 24);
  }

  get value() {
    return this.sum / this.n;
  }

  get points() {
    return this.lead / this.n;
  }
}

/** The move of `node` to look at next: the best so far, or one that has hardly been tried. */
function pick(node, dead, forced) {
  let best = null;
  let top = -Infinity;
  let known = 0;
  for (const [m, p] of node.moves) if (node.kids.has(m)) known += p;
  const base = node.sign * node.value - 0.18 * Math.sqrt(known);
  for (const [m, p] of node.moves) {
    if (dead.has(m)) continue;
    const kid = node.kids.get(m);
    const n = kid ? kid.n : 0;
    let u = (kid ? node.sign * kid.value : base) + EXPLORE * p * Math.sqrt(node.n) / (1 + n);
    if (forced && forced.has(m) && n < node.n * forced.get(m)) u += 10;
    if (u > top) {
      top = u;
      best = m;
    }
  }
  return best;
}

/**
 * Looks `looks` times around a position.
 * @param must moves that have to be judged fairly, such as the one that was played
 * @returns moves, best first: {move, looks, lead: Black's, prior, line: how it goes on}
 */
export async function search(game, looks, { look, must = [], alive = () => true } = {}) {
  const root = new Node(game, await look(game));
  const area = game.size * game.size;
  const forced = new Map(must.map((m) => [m, 0.16]));
  for (const m of must) {
    if (!root.moves.some(([q]) => q === m)) root.moves.push([m, Math.max(FAINT, root.look.policy[m === PASS ? area : m])]);
  }
  const never = new Map();
  for (let i = 1; i < looks && alive(); i++) {
    const path = [root];
    let node = root;
    for (;;) {
      const dead = never.get(node) || new Set();
      const m = pick(node, dead, node === root ? forced : null);
      if (m === null) break;
      const kid = node.kids.get(m);
      if (kid) {
        path.push((node = kid));
        if (node.game.over) break;
        continue;
      }
      const g = node.game.upTo(node.game.moves.length);
      if (m === PASS ? (g.pass(), false) : !g.play(m)) {
        never.set(node, dead.add(m));
        continue;
      }
      node.kids.set(m, (node = new Node(g, await look(g))));
      path.push(node);
      break;
    }
    const last = path[path.length - 1];
    const v = worth(last.look);
    path.forEach((q) => {
      if (q === last && q.n === 1 && q.kids.size === 0 && q.sum === v) return;
      q.n++;
      q.sum += v;
      q.lead += last.look.blackLead;
    });
  }
  return [...root.kids.entries()].filter(([m]) => m !== PASS).map(([move, kid]) => ({
    move, looks: kid.n, lead: kid.points, value: root.sign * kid.value,
    prior: root.look.policy[move], line: along(kid),
  })).sort((a, b) => b.looks - a.looks || b.value - a.value);
}

/** The line that was looked at most. */
function along(node) {
  const line = [];
  for (let q = node; q.kids.size;) {
    const [m, kid] = [...q.kids.entries()].sort((a, b) => b[1].n - a[1].n)[0];
    if (m === PASS) break;
    line.push(m);
    q = kid;
  }
  return line;
}

/** How much of a point has to change hands before it gets a square. */
const CHANGED = 0.5;

/**
 * The points that change hands between two lines: both are played to the same length, and the
 * network says who owns what at the end. A single point on its own is only noise between two looks.
 * @param lines the moves of the worse and of the better line, as [first, following...] on the board
 * @returns per point 1 where the better line has it for the player to move and the worse one does
 *   not, -1 the other way round, 0 where nothing changes; null when there is nothing to show
 */
export async function swing(game, lines, look) {
  const { size } = game;
  const sign = game.toMove === 1 ? 1 : -1;
  const length = Math.min(...lines.map((l) => l.length));
  const owners = [];
  for (const line of lines) {
    const g = game.upTo(game.moves.length);
    for (const m of line.slice(0, length)) if (g.play(m) === null) return null;
    owners.push((await look(g)).ownership);
  }
  const all = Array.from(owners[0], (v, p) => {
    const d = sign * (owners[1][p] - v);
    return Math.abs(d) >= CHANGED ? Math.sign(d) : 0;
  });
  const change = all.map((d, p) => {
    const x = p % size;
    const beside = [x && p - 1, x < size - 1 && p + 1, p - size, p + size];
    return d && beside.some((q) => q !== false && q >= 0 && all[q] === d) ? d : 0;
  });
  return change.filter((d) => d).length >= 3 ? change : null;
}
