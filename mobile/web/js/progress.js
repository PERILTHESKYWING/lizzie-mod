import { play } from './sound.js';
import { round } from './tool.js';
import { el, note } from './ui.js';

/**
 * The desktop's Progress (mobile/logic): its own screen, whose pages the desktop's code draws. The
 * computer has the games and their grades; what it packed last stays here, so Progress opens without
 * it, too, and training on the phone counts at once.
 */

/** 16 of the desktop's pixels, its smallest words, are 17 here. */
const SCALE = 17 / 16;
/** On a tablet the pages keep the width of a phone's. */
const WIDEST = 460;
const PICTURES = ['autumn.jpg', 'cranes.jpg', 'hills.jpg', 'lake.jpg', 'path.jpg', 'pins.jpg', 'pins-mask.png', 'plates.jpg', 'spring.jpg', 'summer.jpg', 'valley.jpg', 'winter.jpg', 'plaster.jpg'];

async function picture(name) {
  const image = new Image();
  image.src = `logic/progress/${name}`;
  await image.decode();
  (window.lizziePictures ||= {})[`/assets/progress/${name}`] = image;
}

async function letters() {
  const face = new FontFace('Lizzie Plates', 'url(logic/YujiSyuku-Plates.ttf)');
  document.fonts.add(await face.load());
}

export class ProgressView {
  /** @param desk the app, see app.js; study: the tools' code and the answers of the drills */
  constructor(desk, study) {
    Object.assign(this, { desk, study });
    this.holder = el('div', { className: 'progress-page' });
    this.pages = el('nav', { 'aria-label': 'Progress' });
    this.title = el('h1', {}, 'Progress');
    this.roll = el('div', { className: 'progress-roll' }, this.holder);
    this.view = el('section', { id: 'progress' },
      el('header', {}, this.title, round('cross', 'Close', () => this.close())), this.pages, this.roll);
    this.shown = false;
  }

  /** The code, the pictures and the letters, from the first use on. */
  load() {
    this.loading ||= Promise.all([this.study.load(), letters(), ...PICTURES.map(picture)]).then(() => {
      this.code = this.study.code;
      this.code.progress(this.page(), this.holder);
      addEventListener('resize', () => this.fit());
    }).catch((error) => {
      this.loading = null;
      throw error;
    });
    return this.loading;
  }

  async open() {
    if (this.shown) return;
    this.shown = true;
    document.body.append(this.view);
    try {
      await this.load();
    } catch (error) {
      this.close();
      note(error.message);
      return;
    }
    this.fit();
    this.show();
  }

  show() {
    this.code.progressShow();
    this.turned();
  }

  fit() {
    if (!this.shown) return;
    const width = Math.min(WIDEST, this.roll.clientWidth);
    this.holder.style.width = `${width}px`;
    this.study.zoom(SCALE);
    this.code.progressFit(Math.floor(width / SCALE));
  }

  /** The strip with the names of the pages. */
  turned() {
    this.pages.replaceChildren(...JSON.parse(this.code.progressPlaces()).map(([key, name, on]) => el('button', {
      type: 'button', className: on ? 'on' : '', 'aria-current': on ? 'page' : null, onclick: () => this.code.progressGo(key),
    }, name)));
    const on = this.pages.querySelector('.on');
    if (on) on.scrollIntoView({ inline: 'center', block: 'nearest' });
    this.roll.scrollTop = 0;
  }

  close() {
    if (!this.shown) return;
    this.shown = false;
    this.view.remove();
    if (!this.code) return;
    this.code.progressClose();
    this.study.zoom(null);
  }

  page() {
    return {
      openGame: (id) => note(`game ${id}`),
      moves: (id, answer) => answer(null, null),
      train: () => {
        this.close();
        this.study.open('practice').catch((error) => note(error.message));
      },
      knock: () => play('stone'),
      screen: () => this.view,
      turned: () => this.turned(),
      player: () => {},
    };
  }
}
