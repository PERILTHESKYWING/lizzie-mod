import { WORDS } from '../logic/words.js';
import { bosses as pictures } from './logic.js';
import { wake } from './sound.js';
import { el, note } from './ui.js';

/** The desktop's boss fights (mobile/logic) over the whole screen; everything in them draws itself. */
export class Bosses {
  /** @param study the tools' code, see study.js */
  constructor(study) {
    this.study = study;
    this.holder = el('div', { className: 'bosses-room' });
    this.leave = el('button', { type: 'button', className: 'bosses-leave', 'aria-label': 'Close', onclick: () => this.back() });
    this.view = el('section', { id: 'bosses', 'aria-label': WORDS['Boss.title'] }, this.holder, this.leave);
    this.shown = false;
    for (const touch of ['pointerdown', 'pointerup']) this.view.addEventListener(touch, wake, true);
  }

  /** The tools' code opens it, see Study.open; `ready` is kept until the pictures are there. */
  open() {
    this.ready = this.come();
    return this.ready;
  }

  async come() {
    if (this.shown) return;
    this.shown = true;
    wake();
    document.body.append(this.view);
    try {
      await pictures();
    } catch (error) {
      this.close();
      note(error.message);
      return;
    }
    if (!this.shown) return;
    this.resized ||= () => this.fit();
    addEventListener('resize', this.resized);
    this.study.zoom(1);
    this.study.code.bosses(this.holder);
    this.fit();
  }

  fit() {
    this.study.zoom(1);
    this.study.code.bossesFit(this.holder.clientWidth, this.holder.clientHeight);
  }

  /** A film ends, a fight is left, and from the mountain it goes back to the board. */
  back() {
    if (!this.study.code.bossesBack()) this.close();
  }

  close() {
    if (!this.shown) return;
    this.shown = false;
    removeEventListener('resize', this.resized);
    this.view.remove();
    this.study.code.bossesHide();
    this.study.zoom(null);
  }
}
