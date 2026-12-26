import { bring } from './bring.js';
import { write } from './dialogs.js';
import { Exchange } from './exchange.js';
import { pictures } from './logic.js';
import { play } from './sound.js';
import { round } from './tool.js';
import { ask, el, note } from './ui.js';

/**
 * The desktop's Progress (mobile/logic): its own screen, whose pages the desktop's code draws. The
 * computer has the games and their grades; what it packed last stays here, so Progress opens without
 * it, too, and training on the phone counts at once.
 */

/** 16 of the desktop's pixels, its smallest words, are 17 here. */
const SCALE = 17 / 16;
/** On a tablet the pages keep the width of a phone's. */
const WIDEST = 460;

/** The last words of the computer stay for a moment. */
const LINGER = 4000;

/** "today 14:05", "Dec 23" */
function when(at) {
  const day = new Date(at);
  return day.toDateString() === new Date().toDateString()
    ? `today ${day.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })}`
    : day.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}

export class ProgressView {
  /** @param desk the app, see app.js; study: the tools' code and the answers of the drills */
  constructor(desk, study) {
    Object.assign(this, { desk, study });
    this.holder = el('div', { className: 'progress-page' });
    this.pages = el('nav', { 'aria-label': 'Progress' });
    this.title = el('h1', { role: 'status' }, 'Progress');
    this.update = el('button', { type: 'button', className: 'update', onclick: () => this.follow(true) }, 'Update');
    this.from = el('p', { className: 'progress-from' });
    this.empty = el('div', { className: 'progress-empty' });
    this.roll = el('div', { className: 'progress-roll' }, this.empty, this.holder, this.from);
    this.view = el('section', { id: 'progress' },
      el('header', {}, this.title, this.update, round('cross', 'Close', () => this.close())), this.pages, this.roll);
    this.shown = false;
    this.busy = false;
    /* the computer has games, but does not know which are the player's */
    this.nobody = false;
    this.timer = 0;
    this.exchange = new Exchange({
      pc: desk.pc, tools: () => study.code, onSaid: (said, fresh) => this.said(said, fresh),
    });
    study.onAnswers = () => this.exchange.soon();
  }

  /** The code, the pictures and the letters, from the first use on. */
  load() {
    this.loading ||= Promise.all([this.study.load().then(() => pictures(() => this.fit()))]).then(() => {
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
    if (this.code.progressReady()) this.show();
    this.follow();
  }

  show() {
    this.empty.hidden = true;
    this.holder.hidden = false;
    this.pages.hidden = !this.code.progressReady();
    this.code.progressShow();
    this.turned();
  }

  /** Asks the computer for what is new; `update` has it fetch your games and grade them, too. */
  async follow(update = false) {
    const { pc } = this.desk;
    if (!pc.paired) {
      this.says('Your games are on your PC. Connect this phone to it once, and your progress is here, too.', ['Use my PC…', () => {
        this.close();
        this.desk.pair();
      }]);
      return;
    }
    if (!pc.linked) {
      this.tell(`Looking for ${pc.name}…`, true);
      this.says(`Looking for ${pc.name}…`);
      if (!(await pc.call())) {
        if (!this.shown) return;
        this.tell(this.code.progressReady() ? `${pc.name} is not there` : null);
        this.says(`${pc.name} did not answer. Turn it on and open Lizzie there.`, ['Try again', () => this.follow(update)]);
        return;
      }
    }
    if (!this.shown) return;
    try {
      await this.exchange.run(update);
    } catch (error) {
      if (!this.shown) return;
      this.tell(null);
      this.busy = false;
      this.update.disabled = false;
      const words = /not know that question/.test(error.message)
        ? `Lizzie on ${pc.name} is older than this app. Press Help → Update mod there.` : error.message;
      if (this.code.progressReady()) note(words);
      else this.says(words, ['Try again', () => this.follow(update)]);
    }
  }

  /** The computer answered: it is still working, or there are new figures. */
  said({ busy, words, missing, waiting }, fresh) {
    if (busy === undefined) return;
    const done = this.busy && !busy;
    this.busy = busy;
    this.code.progressSays(busy, words, done);
    if (!this.shown) return;
    this.update.disabled = busy;
    if (this.code.progressReady()) {
      /* the first figures of all */
      if (this.nobody) this.code.progressGo('OVERVIEW');
      this.nobody = false;
      if (busy || done) this.tell(words, busy);
      if (fresh || !this.empty.hidden) this.show();
    } else if (busy) {
      this.says(words);
    } else if (missing === 'ungraded') {
      this.says(waiting === 1 ? 'One of your games can be graded.' : `${waiting} of your games can be graded.`, ['Grade them', () => this.follow(true)]);
    } else if (missing === 'nobody') {
      this.nobody = true;
      this.says('Your PC does not know yet who you are. Find your name in the list and press “This is me”.', ['Find my name', () => this.show()]);
    }
    this.from.textContent = this.exchange.at ? `From ${this.desk.pc.name}, ${when(this.exchange.at)}` : '';
  }

  /** In place of the title: what the computer is doing. */
  tell(words, stays = false) {
    clearTimeout(this.timer);
    /* without pages the words stand where they would be */
    if (words && !this.code.progressReady()) return;
    this.title.textContent = words || 'Progress';
    this.title.classList.toggle('busy', !!words);
    if (words && !stays) this.timer = setTimeout(() => this.tell(null), LINGER);
  }

  /** In place of the pages while there are none. */
  says(words, act = null) {
    if (this.code.progressReady()) return;
    this.pages.hidden = true;
    this.empty.hidden = false;
    this.holder.hidden = true;
    this.empty.replaceChildren(el('p', {}, words),
      ...(act ? [el('button', { type: 'button', onclick: act[1] }, act[0])] : []));
  }

  fit() {
    if (!this.shown) return;
    this.update.hidden = !this.desk.pc.paired;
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
    this.exchange.stop();
    this.tell(null);
    if (!this.code) return;
    this.code.progressClose();
    this.study.zoom(null);
  }

  async openGame(record) {
    if (this.desk.taken() && !(await ask('Open this game', 'What is on the board now stays in Saved games.', 'Open'))) return;
    if (await this.desk.open(record)) this.close();
  }

  /** Lets you pick kifus and sends them to the computer; true when they are there. */
  async kifus() {
    const { pc } = this.desk;
    if (!pc.linked) throw new Error('Your PC has to be connected to take games in.');
    const files = await new Promise((yes) => {
      const input = el('input', { type: 'file', multiple: true });
      input.addEventListener('change', () => yes([...input.files]));
      input.addEventListener('cancel', () => yes([]));
      input.click();
    });
    if (!files.length) return false;
    try {
      await bring(files, (question) => pc.ask(question, 60_000), (part) => this.tell(`Sending ${Math.round(100 * part)}%`, true));
    } finally {
      this.tell(null);
    }
    return true;
  }

  page() {
    /** Something the player is asked for: nothing when they think better of it. */
    const later = (what, answer) => what.then((got) => answer(got || null, null), (error) => answer(null, error.message || String(error)));
    return {
      kifus: (answer) => later(this.kifus().then((sent) => sent && 'sent'), answer),
      copied: (answer) => later(this.desk.copied('Add'), answer),
      board: () => this.desk.record(),
      write: (title, about, now, day, answer) => later(write(title, about, now, day), answer),
      openGame: (record) => this.openGame(record),
      ask: (question, answer) => this.desk.pc.ask(JSON.parse(question), 60_000).then(
        (said) => answer(JSON.stringify(said), null),
        (error) => answer(null, error.message || String(error)),
      ),
      follow: () => this.exchange.run().catch((error) => note(error.message)),
      problem: (words) => note(words),
      train: () => {
        this.close();
        this.study.open('study.practice').catch((error) => note(error.message));
      },
      knock: () => play('stone'),
      screen: () => this.view,
      turned: () => this.turned(),
    };
  }
}
