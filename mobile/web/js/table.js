import { stage } from './app.js';
import { Game, PASS } from './board.js';
import { last } from './marks.js';
import { play, stoneDown } from './sound.js';

/** A game shown on the stage: every move is played on both, with its sound. */
export class Table {
  constructor(game, { markLast = true } = {}) {
    this.game = game;
    this.markLast = markLast;
  }

  static from(stones, toMove, size = 19, options) {
    return new Table(new Game(size, { setup: stones, toMove }), options);
  }

  get board() {
    return this.game.board;
  }

  get toMove() {
    return this.game.toMove;
  }

  allowed = (point) => this.board.legal(point, this.toMove);

  /** Plays for the side to move. `hover`: the stone starts where the finger held it. */
  async move(point, { hover = false, volume = 0.9 } = {}) {
    const colour = this.toMove;
    const captured = this.game.play(point);
    if (captured === null) return false;
    if (point === PASS) {
      stage.marks = [];
      stage.dirty();
      return true;
    }
    await stage.place(point, colour, {
      from: hover ? 0.55 : 1.7,
      length: hover ? 70 : 130,
      landed: () => stoneDown(volume),
    });
    if (this.markLast) stage.marks = [...stage.marks.filter((m) => !m.last), this.lastMark(point)];
    if (captured.length) {
      play('take', { volume: 0.5 });
      stage.capture(captured, point, colour === 1 ? 1 : -1);
    }
    return true;
  }

  lastMark(point) {
    const mark = last(point);
    mark.last = true;
    return mark;
  }

  /** Jumps to this position without playing it. */
  show(marks = []) {
    stage.show(this.board.stones, this.game.size);
    const { moves } = this.game;
    const latest = moves[moves.length - 1];
    stage.marks =
      this.markLast && latest && latest.point >= 0 ? [this.lastMark(latest.point), ...marks] : marks;
    stage.dirty();
  }

  undo(n = 1) {
    for (let i = 0; i < n; i++) this.game.undo();
    this.show();
  }
}
