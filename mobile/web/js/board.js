/** Go rules on any square board. Points are numbered row by row from the top left. */
export const BLACK = 1;
export const WHITE = 2;
export const PASS = -1;
export const other = (colour) => 3 - colour;

const neighbourTables = new Map();
export function neighbours(size) {
  let table = neighbourTables.get(size);
  if (!table) {
    table = [];
    for (let y = 0; y < size; y++) {
      for (let x = 0; x < size; x++) {
        const list = [];
        if (y > 0) list.push((y - 1) * size + x);
        if (x < size - 1) list.push(y * size + x + 1);
        if (y < size - 1) list.push((y + 1) * size + x);
        if (x > 0) list.push(y * size + x - 1);
        table.push(list);
      }
    }
    neighbourTables.set(size, table);
  }
  return table;
}

export class Board {
  constructor(size = 19) {
    this.size = size;
    this.stones = new Uint8Array(size * size);
    this.ko = -1;
    /** Stones taken by black and by white, indexed by colour. */
    this.taken = [0, 0, 0];
  }

  copy() {
    const b = new Board(this.size);
    b.stones.set(this.stones);
    b.ko = this.ko;
    b.taken = this.taken.slice();
    return b;
  }

  at(x, y) {
    return this.stones[y * this.size + x];
  }

  /** The group at a point and its liberties. */
  group(point) {
    const table = neighbours(this.size);
    const colour = this.stones[point];
    const group = [point];
    const seen = new Set(group);
    const liberties = new Set();
    for (let i = 0; i < group.length; i++) {
      for (const q of table[group[i]]) {
        const c = this.stones[q];
        if (c === 0) liberties.add(q);
        else if (c === colour && !seen.has(q)) {
          seen.add(q);
          group.push(q);
        }
      }
    }
    return { stones: group, liberties: [...liberties] };
  }

  /** Plays a stone. Returns the captured points, or null when the move is not allowed. */
  play(point, colour) {
    if (point === PASS) {
      this.ko = -1;
      return [];
    }
    if (this.stones[point] !== 0 || point === this.ko) return null;
    this.stones[point] = colour;
    const captured = [];
    for (const q of neighbours(this.size)[point]) {
      if (this.stones[q] !== other(colour)) continue;
      const g = this.group(q);
      if (g.liberties.length === 0) {
        for (const s of g.stones) {
          this.stones[s] = 0;
          captured.push(s);
        }
      }
    }
    const own = this.group(point);
    if (own.liberties.length === 0) {
      this.stones[point] = 0;
      return null;
    }
    this.ko =
      captured.length === 1 && own.stones.length === 1 && own.liberties.length === 1
        ? captured[0]
        : -1;
    this.taken[colour] += captured.length;
    return captured;
  }

  legal(point, colour) {
    return this.stones[point] === 0 && point !== this.ko && this.copy().play(point, colour) !== null;
  }

  /** Whether filling the point would fill one of the player's own one-point eyes. */
  fillsOwnEye(point, colour) {
    const size = this.size;
    for (const q of neighbours(size)[point]) if (this.stones[q] !== colour) return false;
    const x = point % size;
    const y = (point / size) | 0;
    let bad = 0;
    let edge = 0;
    for (const [dx, dy] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
      const nx = x + dx;
      const ny = y + dy;
      if (nx < 0 || ny < 0 || nx >= size || ny >= size) edge = 1;
      else if (this.stones[ny * size + nx] === other(colour)) bad++;
    }
    return bad + edge < 2;
  }
}

/** A game as a line of moves; keeps every board so stepping is free. */
export class Game {
  constructor(size = 19, { komi = 7.5, setup = null, toMove = BLACK } = {}) {
    const start = new Board(size);
    if (setup) start.stones.set(setup);
    this.size = size;
    this.komi = komi;
    this.first = toMove;
    this.moves = [];
    this.boards = [start];
  }

  get board() {
    return this.boards[this.boards.length - 1];
  }

  get toMove() {
    const n = this.moves.length;
    return n ? other(this.moves[n - 1].colour) : this.first;
  }

  /** Plays for the side to move. Returns the captured points or null. */
  play(point) {
    const next = this.board.copy();
    const colour = this.toMove;
    const captured = next.play(point, colour);
    if (captured === null) return null;
    this.moves.push({ point, colour, captured });
    this.boards.push(next);
    return captured;
  }

  undo() {
    if (!this.moves.length) return false;
    this.moves.pop();
    this.boards.pop();
    return true;
  }

  /** The game as it stood after n moves. */
  upTo(n) {
    const g = new Game(this.size, { komi: this.komi, toMove: this.first });
    g.boards = this.boards.slice(0, n + 1);
    g.moves = this.moves.slice(0, n);
    return g;
  }

  get over() {
    const n = this.moves.length;
    return n >= 2 && this.moves[n - 1].point === PASS && this.moves[n - 2].point === PASS;
  }
}
