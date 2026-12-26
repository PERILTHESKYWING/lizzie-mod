import { WORDS } from '../logic/words.js';
import { LARGEST } from './study.js';
import { round } from './tool.js';
import { el } from './ui.js';

/**
 * The desktop's practice window: a board of its own in the place of the app's, and its drills below.
 * Both are the desktop's own (mobile/logic).
 */

/** What a drill needs of height, in pixels of the desktop, to stand below the board as a whole. */
const HEIGHT = 322;
/** The same for the list of the drills. */
const LIST = 690;

export class Practice {
  /** @param study the tools' code and the size they have on this phone, see study.js */
  constructor(desk, study) {
    Object.assign(this, { desk, study, look: 'study practice', fitted: '' });
    this.board = el('div', { className: 'practice-board', 'aria-label': WORDS['Study.practice'] });
    this.panel = el('div', { className: 'column' });
  }

  /** Its place on the screen; the tools' code opens it, see Study.open. */
  open() {
    document.getElementById('stage').append(this.board);
    this.study.code.practice(this.board, this.panel);
    this.desk.place.open(this);
  }

  fit() {
    const holder = this.panel.parentElement;
    const { scale } = this.study;
    const room = this.study.room(holder);
    /* the list of the drills has the room of the board too */
    const side = this.board.clientWidth || holder.clientWidth;
    const fitted = [scale, side, ...room].join();
    if (fitted === this.fitted) return;
    this.fitted = fitted;
    this.study.code.practiceFit(Math.floor(side / scale), ...room);
  }

  /* ---- the place of the tool, see ToolPlace ---- */

  key() {
    return this.study.code.practiceTitle();
  }

  head() {
    const { code } = this.study;
    return [
      code.practiceDrill() ? round('back', WORDS['Study.practice'], () => code.practiceHome()) : null,
      el('h1', {}, code.practiceTitle()),
      round('cross', 'Close', () => this.desk.closeTool()),
    ].filter(Boolean);
  }

  body() {
    return [this.panel];
  }

  live() {
    /* smaller words before a button that has to be scrolled to */
    const needed = this.study.code.practiceDrill() ? HEIGHT : LIST;
    this.study.size(Math.max(1, Math.min(LARGEST, this.panel.parentElement.clientHeight / needed)));
    this.fit();
  }

  close() {
    this.study.code.practiceHide();
    this.board.remove();
  }
}
