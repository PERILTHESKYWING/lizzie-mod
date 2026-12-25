import { Board, PASS, neighbours, other } from './board.js';

/**
 * A position as the engine needs it: the board, the two boards before it and the last five moves.
 * Positions never change; playing a move gives a new one.
 */
export class Position {
  constructor(board, { komi = 7.5, toMove = 1, boards = [board], moves = [], territory = false, extra = 0, question = null } = {}) {
    this.board = board;
    this.size = board.size;
    this.komi = komi;
    this.toMove = toMove;
    this.boards = boards;
    this.moves = moves;
    this.territory = territory;
    /**
     * What White gets on top of the komi: a point for every handicap stone under area scoring; under
     * territory scoring a point for every stone Black has played more than White, which turns the
     * area count of the network into territory.
     */
    this.extra = extra;
    /** The same position with its whole history, for the computer; see Kifu.question. */
    this.question = question;
  }

  get fullKomi() {
    return this.komi + this.extra;
  }

  /** The position after the side to move plays at a point (or passes), or null if it may not. */
  play(point) {
    const board = this.board.copy();
    if (board.play(point, this.toMove) === null) return null;
    return new Position(board, {
      komi: this.komi,
      toMove: other(this.toMove),
      boards: [...this.boards.slice(-2), board],
      moves: [...this.moves.slice(-4), { point, colour: this.toMove }],
      territory: this.territory,
      extra: this.extra + (!this.territory || point === PASS ? 0 : this.toMove === 1 ? 1 : -1),
      question: this.question && (() => {
        const q = this.question();
        return { ...q, moves: [...q.moves, this.toMove, point] };
      }),
    });
  }

  /** Two passes in a row end the game. */
  get over() {
    const n = this.moves.length;
    return n >= 2 && this.moves[n - 1].point === PASS && this.moves[n - 2].point === PASS;
  }

  /** What crosses to a worker: plain arrays only. */
  pack() {
    return {
      size: this.size, komi: this.komi, toMove: this.toMove, ko: this.board.ko,
      territory: this.territory, extra: this.extra,
      boards: this.boards.map((b) => b.stones), moves: this.moves.map((m) => m.point),
    };
  }

  static unpack(p) {
    const boards = p.boards.map((stones) => {
      const b = new Board(p.size);
      b.stones.set(stones);
      return b;
    });
    const board = boards[boards.length - 1];
    board.ko = p.ko;
    return new Position(board, {
      komi: p.komi, toMove: p.toMove, boards, moves: p.moves.map((point) => ({ point })),
      territory: p.territory, extra: p.extra,
    });
  }
}

/** Black's margin by area when every stone on the board counts as alive. */
export function areaMargin(board, komi) {
  const { size, stones } = board;
  const table = neighbours(size);
  const seen = new Uint8Array(size * size);
  let margin = -komi;
  for (let p = 0; p < stones.length; p++) {
    if (stones[p]) margin += stones[p] === 1 ? 1 : -1;
    if (stones[p] || seen[p]) continue;
    const empty = [p];
    let touches = 0;
    seen[p] = 1;
    for (let i = 0; i < empty.length; i++) {
      for (const q of table[empty[i]]) {
        if (stones[q]) touches |= stones[q];
        else if (!seen[q]) {
          seen[q] = 1;
          empty.push(q);
        }
      }
    }
    if (touches === 1) margin += empty.length;
    else if (touches === 2) margin -= empty.length;
  }
  return margin;
}
