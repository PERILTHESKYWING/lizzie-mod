import { PASS } from './board.js';

/**
 * A small search for the moments that deserve one: your own mistakes. One look at a position can miss
 * a reply; a few dozen looks along the lines that matter come close to a proper analysis, and end
 * by themselves, so the phone stays cool.
 */

const EXPLORE = 1.1;
/** Moves a judge would never think of are not worth a look. */
const FAINT = 0.004;
/** The share of the looks that goes to a move that has to be judged, however bad it seems. */
const FAIR = 0.16;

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

  add(value, lead) {
    this.n++;
    this.sum += value;
    this.lead += lead;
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
    if (forced.includes(m) && n < node.n * FAIR) u += 10;
    if (u > top) {
      top = u;
      best = m;
    }
  }
  return best;
}

/** Looks around a position, as long as you ask for more. */
export class Search {
  /**
   * @param look (game) => promise of what the network sees
   * @param must moves that have to be judged fairly, such as the one that was played
   */
  constructor(game, look, must = []) {
    Object.assign(this, { game, look, must, root: null, looks: 0 });
    this.never = new Map();
  }

  /** Up to `looks` more. enough: asked before each one with the number so far; true ends it early. */
  async more(looks, enough = () => false) {
    for (let i = 0; i < looks && !enough(this.looks); i++) {
      if (this.root) await this.step();
      else await this.start();
      this.looks++;
    }
    return this.moves;
  }

  async start() {
    const root = new Node(this.game, await this.look(this.game));
    const area = this.game.size * this.game.size;
    for (const m of this.must) {
      if (!root.moves.some(([q]) => q === m)) {
        root.moves.push([m, Math.max(FAINT, root.look.policy[m === PASS ? area : m])]);
      }
    }
    this.root = root;
  }

  async step() {
    const path = [this.root];
    let node = this.root;
    while (!node.game.over) {
      const dead = this.never.get(node) || new Set();
      const m = pick(node, dead, node === this.root ? this.must : []);
      if (m === null) break;
      const kid = node.kids.get(m);
      if (kid) {
        path.push((node = kid));
        continue;
      }
      const g = node.game.upTo(node.game.moves.length);
      if (g.play(m) === null) {
        this.never.set(node, dead.add(m));
        continue;
      }
      /* a new position counts itself */
      const next = new Node(g, await this.look(g));
      node.kids.set(m, next);
      node = next;
      break;
    }
    const v = worth(node.look);
    for (const q of path) q.add(v, node.look.blackLead);
  }

  /** Best first: {move, looks, lead: Black's, prior, line: how it goes on}. */
  get moves() {
    if (!this.root) return [];
    return [...this.root.kids.entries()].filter(([m]) => m !== PASS).map(([move, kid]) => ({
      move, looks: kid.n, lead: kid.points, prior: this.root.look.policy[move], line: along(kid),
      value: this.root.sign * kid.value,
    })).sort((x, y) => y.looks - x.looks || y.value - x.value);
  }

  /**
   * What each move costs the player to move, cheapest first: the moves above with `cost` in points.
   * A move that only looks better because it was hardly looked at is left out.
   */
  get costs() {
    const { moves } = this;
    if (!moves.length) return [];
    const sign = this.root.sign;
    const often = moves[0].looks / 4;
    const best = Math.max(...moves.filter((c) => c.looks >= often).map((c) => sign * c.lead));
    return moves
      .filter((c) => this.must.includes(c.move) || c.looks >= often || (c.looks >= 3 && sign * c.lead < best))
      .map((c) => ({ ...c, cost: Math.max(0, Math.round((best - sign * c.lead) * 10) / 10) }))
      .sort((x, y) => x.cost - y.cost);
  }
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
