import { PASS } from './board.js';
import { areaMargin } from './position.js';

/**
 * KataGo's search on a small scale: the same way of choosing which move to look at next (PUCT with
 * its exploration constants, first-play urgency and score utility) and the same numbers per move.
 * It asks for one look at a position at a time, several in parallel when there are several workers.
 */

const FPU = 0.2;
const ROOT_FPU = 0.1;
/** Lanes that start at once. */
const EARLY = 4;
/** Below this the network has no opinion of a move; looking at it only wastes a visit. */
const FAINT = 0.0005;

const cpuct = (n) => 1 + 0.45 * Math.log((n + 500) / 500);
const bend = (points, width) => (Math.atan(points / width) * 2) / Math.PI;

class Node {
  constructor(position) {
    this.position = position;
    this.sign = position.toMove === 1 ? 1 : -1;
    /* everything below is seen from Black's side */
    this.n = 0;
    this.pending = 0;
    this.utility = 0;
    this.square = 0;
    this.win = 0;
    this.lead = 0;
    /** The moves worth looking at, best first, as {point, prior, node}. Null until looked at. */
    this.moves = null;
    this.look = null;
  }

  add(v) {
    this.n++;
    this.utility += v.utility;
    this.square += v.utility * v.utility;
    this.win += v.win;
    this.lead += v.lead;
  }
}

/** KataGo's utility of a look, from Black's side: the win, and points that count less the more there are. */
export function utility(look, size, centre) {
  const spread = look.scoreDeviation || 0;
  const wide = (scale) => Math.hypot(scale * size, spread);
  return look.blackWin * 2 - 1 + 0.1 * bend(look.blackLead, wide(2)) + 0.3 * bend(look.blackLead - centre, wide(0.75));
}

export class Search {
  /**
   * @param look (position) => promise of {policy, blackWin, blackLead, scoreDeviation, ownership}
   * @param wanted (point): whether a first move is looked at; null for the ones the network sees
   * @param every whether first moves the network has no opinion of are looked at too
   */
  constructor(position, look, { wanted = null, every = false } = {}) {
    this.root = new Node(position);
    this.wanted = wanted;
    this.every = every;
    this.look = look;
    this.centre = null;
    /** Workers with nothing to do until a visit ends. */
    this.waiting = [];
  }

  wake() {
    this.waiting.splice(0).forEach((go) => go());
  }

  get visits() {
    return this.root.n;
  }

  /** The search as it stands for the position after a move, or null when nothing is known of it. */
  after(point) {
    const move = this.root.moves && this.root.moves.find((m) => m.point === point);
    if (!move || !move.node || !move.node.n) return null;
    const next = new Search(move.node.position, this.look);
    next.root = move.node;
    next.centre = this.centre;
    /* a visit still under way here also matters there */
    next.waiting = this.waiting;
    return next;
  }

  value(look, root) {
    return { win: look.blackWin, lead: look.blackLead, utility: utility(look, root.position.size, this.centre || 0) };
  }

  /** Chooses the next position to look at and marks the way there. Null: another worker is at it. */
  descend() {
    const path = [this.root];
    let node = this.root;
    while (node.moves) {
      const move = this.pick(node, node === this.root);
      if (!move) {
        /* nowhere to go from here: the position counts as it looked */
        node.ended = this.value(node.look, this.root);
        break;
      }
      if (!move.node) {
        const next = node.position.play(move.point);
        if (!next) {
          node.moves = node.moves.filter((m) => m !== move);
          continue;
        }
        move.node = new Node(next);
      }
      node = move.node;
      path.push(node);
      if (node.ended) break;
    }
    if (!node.moves && !node.ended && node.pending) return null;
    for (const p of path) p.pending++;
    return path;
  }

  pick(node, isRoot) {
    const { sign } = node;
    const total = node.n + node.pending;
    let known = 0;
    for (const m of node.moves) if (m.node && m.node.n) known += m.prior;
    const own = node.n ? (sign * node.utility) / node.n : 0;
    const fresh = own - (isRoot ? ROOT_FPU : FPU) * Math.sqrt(known);
    const explore = cpuct(total) * Math.sqrt(total + 0.01);
    let best = null;
    let top = -Infinity;
    let untried = false;
    for (const m of node.moves) {
      let q = fresh;
      let n = 0;
      if (m.node && m.node.n + m.node.pending) {
        n = m.node.n + m.node.pending;
        /* a look that is still under way counts as a loss, so workers spread out */
        q = (sign * m.node.utility - m.node.pending) / n;
      } else {
        /* moves are sorted by prior: the first untried one is the best untried one */
        if (untried) continue;
        untried = true;
      }
      const u = q + (explore * m.prior) / (1 + n);
      if (u > top) {
        top = u;
        best = m;
      }
    }
    return best;
  }

  /** One visit. Resolves to false when another worker is looking at the position it would take. */
  async visit() {
    const path = this.descend();
    if (!path) return false;
    const leaf = path[path.length - 1];
    let v;
    try {
      if (leaf.ended) v = leaf.ended;
      else if (leaf.position.over) {
        const lead = areaMargin(leaf.position.board, leaf.position.fullKomi);
        v = this.value({ blackWin: lead > 0 ? 1 : lead < 0 ? 0 : 0.5, blackLead: lead }, this.root);
        leaf.ended = v;
      } else {
        const look = await this.look(leaf.position);
        if (this.centre === null) this.centre = look.blackLead * 0.8;
        this.open(leaf, look);
        v = this.value(look, this.root);
      }
    } finally {
      for (const p of path) p.pending--;
    }
    for (const p of path) p.add(v);
    this.wake();
    return true;
  }

  open(node, look) {
    const area = node.position.size ** 2;
    const moves = [];
    const first = node === this.root;
    look.policy.forEach((prior, i) => {
      const point = i === area ? PASS : i;
      if (prior < FAINT && !(first && this.every)) return;
      if (!first || !this.wanted || this.wanted(point)) moves.push({ point, prior, node: null });
    });
    node.moves = moves.sort((a, b) => b.prior - a.prior);
    node.look = look;
  }

  /**
   * Visits until the root has `limit` of them or `stop()` says so; `lanes` at the same time, the later
   * ones only once there is enough to go by, or they would all look at poor moves.
   */
  async run(limit, { lanes = 1, stop = () => false, onVisit = () => {} } = {}) {
    let failed = null;
    const lane = async (_, i) => {
      while (!failed && !stop() && this.root.n + this.root.pending < limit) {
        try {
          if ((i >= EARLY && this.root.n < 3 * i) || !(await this.visit())) {
            await new Promise((go) => this.waiting.push(go));
            continue;
          }
        } catch (error) {
          failed = error;
          this.wake();
          return;
        }
        onVisit();
      }
    };
    if (!this.root.moves && this.root.n < limit && !stop()) await this.visit();
    onVisit();
    await Promise.all(Array.from({ length: lanes }, lane));
    if (failed) throw failed;
  }

  /**
   * What Lizzie shows, best move first: {point, visits, winrate, score, prior, pv}. Winrate (0..100)
   * and score are the side to move's, as everywhere in Lizzie.
   */
  get candidates() {
    const { root } = this;
    if (!root.moves) return [];
    const list = root.moves.filter((m) => m.node && m.node.n && m.point !== PASS || (m.point === PASS && m.node && m.node.n > 1))
      .map((m) => ({
        point: m.point,
        visits: m.node.n,
        winrate: 100 * share(root.sign, m.node.win / m.node.n),
        score: (root.sign * m.node.lead) / m.node.n,
        prior: m.prior,
        weight: worth(m, root.sign),
        pv: line(m),
      }));
    let most = 0;
    for (const c of list) most = Math.max(most, c.visits);
    /* like KataGo: a move whose sure value is best goes first once it has been searched enough */
    const sure = list.filter((c) => c.visits >= Math.max(3, most * 0.15));
    const lead = sure.reduce((a, c) => (c.weight > a.weight ? c : a), sure[0] || list[0]);
    list.sort((a, b) => (b === lead) - (a === lead) || b.visits - a.visits || b.prior - a.prior);
    return list;
  }

  /** The position itself: {visits, winrate (Black's, 0..100), score (Black's lead), ownership}. */
  get summary() {
    const { root } = this;
    if (!root.n) return null;
    return {
      visits: root.n,
      winrate: (100 * root.win) / root.n,
      score: root.lead / root.n,
      ownership: root.look && root.look.ownership,
      policy: root.look && root.look.policy,
    };
  }
}

const share = (sign, win) => (sign === 1 ? win : 1 - win);

/** The value a move is almost surely worth to its player: fewer visits, less sure. */
function worth(m, sign) {
  const { n, utility, square } = m.node;
  const mean = utility / n;
  const spread = Math.max(0, square / n - mean * mean) + 0.15 / n;
  return sign * mean - 2 * Math.sqrt(spread / n);
}

/** The moves the search expects, starting with this one. */
function line(first) {
  const pv = [first.point];
  let { node } = first;
  while (node.moves && pv.length < 30) {
    const next = node.moves.reduce((a, m) => (m.node && m.node.n > (a ? a.node.n : 0) ? m : a), null);
    if (!next) break;
    pv.push(next.point);
    node = next.node;
  }
  return pv;
}
