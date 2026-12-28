import { BLACK, Board, PASS, other } from './board.js';
import { Position } from './position.js';

/** One position of a game record: the move that led to it, its branches and what is known of it. */
export class Node {
  constructor(parent, board, toMove, move = null) {
    this.parent = parent;
    /** Branches; the first one is the main line. */
    this.next = [];
    this.board = board;
    this.toMove = toMove;
    /** {point, colour, captured} or null for the start and for set-up stones. */
    this.move = move;
    this.number = parent ? parent.number + (move ? 1 : 0) : 0;
    this.comment = '';
    /** Labels and shapes: {point: {shape: 'TR'|'SQ'|'CR'|'MA'} or {label: 'A'}}. */
    this.marks = null;
    /** {visits, winrate (Black's, 0..100), score (Black's lead), moves: [...], ownership}. */
    this.analysis = null;
    /** Properties of the record that the app does not use but must not lose. */
    this.extra = null;
  }

  get main() {
    return this.next[0] || null;
  }
}

const HANDICAP = {
  19: [[15, 3], [3, 15], [15, 15], [3, 3], [9, 9], [3, 9], [15, 9], [9, 3], [9, 15]],
  13: [[9, 3], [3, 9], [9, 9], [3, 3], [6, 6], [3, 6], [9, 6], [6, 3], [6, 9]],
  9: [[6, 2], [2, 6], [6, 6], [2, 2], [4, 4], [2, 4], [6, 4], [4, 2], [4, 6]],
};

/** The usual points for a handicap; the centre only for 5, 7 and 9. */
export function handicapPoints(size, stones) {
  const all = HANDICAP[size];
  if (!all || stones < 2) return [];
  const pick = stones <= 4 ? all.slice(0, stones)
    : stones === 5 ? all.slice(0, 5)
      : stones === 6 ? [...all.slice(0, 4), all[5], all[6]]
        : stones === 7 ? [...all.slice(0, 4), all[5], all[6], all[4]]
          : stones === 8 ? [...all.slice(0, 4), ...all.slice(5)]
            : all;
  return pick.map(([x, y]) => y * size + x);
}

/** Whether scoring follows Japanese or Korean rules. */
export const byTerritory = (rules) => /jap|kor|日|韩|韓/i.test(rules);

/** A game record with branches, and the place in it that is shown. */
export class Kifu {
  constructor({ size = 19, komi = 7.5, rules = 'Chinese', info = {}, setup = null, toMove = BLACK } = {}) {
    const board = new Board(size);
    if (setup) board.stones.set(setup);
    this.size = size;
    this.komi = komi;
    this.rules = rules;
    this.info = { black: '', white: '', result: '', date: '', event: '', handicap: 0, ...info };
    this.root = new Node(null, board, toMove);
    this.current = this.root;
    this.undone = [];
  }

  static handicap(size, stones, options = {}) {
    const setup = new Uint8Array(size * size);
    for (const p of handicapPoints(size, stones)) setup[p] = BLACK;
    return new Kifu({
      ...options, size, setup, toMove: stones > 1 ? other(BLACK) : BLACK,
      info: { ...options.info, handicap: stones > 1 ? stones : 0 },
    });
  }

  get territory() {
    return byTerritory(this.rules);
  }

  /** Adds a move after a node, or finds it there. Null when it may not be played. */
  add(node, point, colour = node.toMove) {
    const known = node.next.find((n) => n.move && n.move.point === point && n.move.colour === colour);
    if (known) return known;
    const board = node.board.copy();
    const captured = board.play(point, colour);
    if (captured === null) return null;
    const next = new Node(node, board, other(colour), { point, colour, captured });
    node.next.push(next);
    return next;
  }

  /** The nodes from the start to a node, both included. */
  path(node = this.current) {
    const list = [];
    for (let n = node; n; n = n.parent) list.push(n);
    return list.reverse();
  }

  /** The line shown: from the start through the current node and on along its first branches. */
  line(node = this.current) {
    const list = this.path(node);
    for (let n = node.main; n; n = n.main) list.push(n);
    return list;
  }

  mainLine() {
    return this.line(this.root);
  }

  onMainLine(node = this.current) {
    for (let n = node; n.parent; n = n.parent) if (n.parent.main !== n) return false;
    return true;
  }

  /** Where a node is, as the branch taken at every step; at() finds it again. */
  way(node = this.current) {
    const list = [];
    for (let n = node; n.parent; n = n.parent) list.push(n.parent.next.indexOf(n));
    return list.reverse();
  }

  at(way) {
    let node = this.root;
    for (const i of way || []) {
      if (!node.next[i]) break;
      node = node.next[i];
    }
    return node;
  }

  /** Every node of the record. */
  * all() {
    const stack = [this.root];
    while (stack.length) {
      const n = stack.pop();
      yield n;
      for (let i = n.next.length - 1; i >= 0; i--) stack.push(n.next[i]);
    }
  }

  get empty() {
    return !this.root.next.length && !this.root.board.stones.some(Boolean);
  }

  /** What White gets on top of the komi at a node; see Position. */
  extra(node) {
    return this.territory ? node.board.ahead() : this.given;
  }

  /** Handicap stones on the board at the start. */
  get given() {
    const { stones } = this.root.board;
    let black = 0;
    for (const c of stones) {
      if (c === 1) black++;
      else if (c) return 0;
    }
    return black > 1 ? black : 0;
  }

  /** What the engine needs to know of a node. */
  position(node = this.current) {
    const boards = [];
    const moves = [];
    for (let n = node; n && moves.length < 5; n = n.parent) {
      if (boards.length < 3) boards.unshift(n.board);
      if (!n.move) break;
      moves.unshift({ point: n.move.point, colour: n.move.colour });
    }
    return new Position(node.board, {
      komi: this.komi, toMove: node.toMove, boards, moves, territory: this.territory, extra: this.extra(node),
      question: () => this.question(node),
    });
  }

  /**
   * The same for a KataGo that knows the rules itself: the stones it starts with and every move
   * since, as [colour, point, colour, point, ...].
   */
  question(node = this.current) {
    const moves = [];
    let from = node;
    /* set-up stones, or a player who moves twice, begin anew */
    while (from.move && from.toMove === other(from.move.colour)) {
      moves.unshift(from.move.colour, from.move.point);
      from = from.parent;
    }
    const stones = (colour) => [...from.board.stones.keys()].filter((p) => from.board.stones[p] === colour);
    const { taken } = from.board;
    return {
      size: this.size, territory: this.territory, black: stones(BLACK), white: stones(other(BLACK)),
      komi: this.territory ? this.komi - taken[1] + taken[2] : this.komi + this.given,
      first: moves.length ? moves[0] : from.toMove, moves,
    };
  }

  /** Whether a node ends the game with two passes. */
  over(node = this.current) {
    const passed = (n) => !!n.move && n.move.point === PASS;
    return passed(node) && passed(node.parent);
  }

  /* ---- editing; each step can be taken back ---- */

  /**
   * Plays on the board shown, or after another node; the step can be taken back. A move that is in the record
   * already stays there then. From the move `own` on, the line played goes first among the branches.
   */
  play(point, from = this.current, own = Infinity) {
    const known = from.next.length;
    const next = this.add(from, point);
    if (!next) return null;
    const added = from.next.length > known;
    const back = this.lead(next, own);
    this.remember(() => {
      if (back) back();
      if (added) from.next = from.next.filter((n) => n !== next);
      this.current = from;
    });
    if (this.current === from) this.current = next;
    return next;
  }

  remember(back) {
    this.undone.push(back);
    if (this.undone.length > 100) this.undone.shift();
  }

  undo() {
    const back = this.undone.pop();
    if (back) back();
    return !!back;
  }

  /**
   * Takes the last move of the line away for good, unless it is among the first `from`: for steps made before the
   * app was opened again, which undo does not know of. A line that was there first when the game began in the middle
   * of a record, before the move `own`, stays too.
   */
  takeBack(from = 0, own = from) {
    let last = this.current;
    while (last.main) last = last.main;
    if (!last.move || last.number <= from) return false;
    if (own > from && this.path(last).some((n) => n.number === own && n.parent.main === n)) return false;
    this.current = last.parent;
    this.current.next = this.current.next.filter((n) => n !== last);
    return true;
  }

  /** Removes a move with everything after it. */
  remove(node = this.current) {
    const { parent } = node;
    if (!parent) return false;
    const at = parent.next.indexOf(node);
    parent.next.splice(at, 1);
    const was = this.current;
    this.current = parent;
    this.remember(() => {
      parent.next.splice(at, 0, node);
      this.current = was;
    });
    return true;
  }

  /** Makes the line of a node the main line. */
  promote(node = this.current) {
    const back = this.lead(node, 0);
    if (back) this.remember(back);
    return !!back;
  }

  /** Puts the line of a node first, from this move number on. Returns what puts the lines back, or null. */
  lead(node, from) {
    const steps = [];
    for (let n = node; n.parent && n.parent.number >= from; n = n.parent) {
      const list = n.parent.next;
      if (list[0] === n) continue;
      steps.push([n.parent, list.slice()]);
      n.parent.next = [n, ...list.filter((x) => x !== n)];
    }
    if (!steps.length) return null;
    return () => steps.forEach(([p, list]) => {
      p.next = list;
    });
  }

  /** Whether a node is in the record, and not among what was deleted. */
  has(node) {
    let n = node;
    while (n.parent && n.parent.next.includes(n)) n = n.parent;
    return n === this.root;
  }

  /** Leaves only the main line. */
  prune() {
    const cut = [];
    for (let n = this.root; n; n = n.main) {
      if (n.next.length > 1) {
        cut.push([n, n.next]);
        n.next = [n.next[0]];
      }
    }
    if (!cut.length) return 0;
    const was = this.current;
    while (!this.onMainLine(this.current)) this.current = this.current.parent;
    this.remember(() => {
      cut.forEach(([n, list]) => {
        n.next = list;
      });
      this.current = was;
    });
    return cut.reduce((s, [, list]) => s + list.length - 1, 0);
  }
}
