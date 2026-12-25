/** Your games on their way to the computer; they wait here while it is off. */
import { Lost } from './pc.js';

const KEPT = 'lizzie-outbox';
/** A game that is being played goes over when you pause, not at every move. */
const PAUSE = 4000;

export class Outbox {
  /**
   * @param pc the computer, see Pc
   * @param load (id) => the saved game, or null
   * @param all () => the ids of all saved games, for a computer that is new
   */
  constructor({ pc, load, all, storage = localStorage, pause = PAUSE }) {
    Object.assign(this, { pc, load, all, storage, pause });
    let kept = null;
    try {
      kept = JSON.parse(storage.getItem(KEPT));
    } catch {
      /* begins anew */
    }
    /** For which computer the list is: another one has none of the games. */
    this.owner = kept ? kept.owner : null;
    this.waiting = new Set(kept ? kept.games : []);
    this.timer = 0;
    this.sending = false;
    /** Why the computer does not keep a game, or null. */
    this.trouble = null;
  }

  keep() {
    try {
      this.storage.setItem(KEPT, JSON.stringify({ owner: this.owner, games: [...this.waiting] }));
    } catch {
      /* they go over while the app is open */
    }
  }

  /** A game was saved on the phone. */
  add(id) {
    if (!this.pc.paired) return;
    if (!this.waiting.has(id)) {
      this.waiting.add(id);
      this.keep();
    }
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.send(), this.pause);
  }

  /** Sends what waits, if the computer is there. */
  async send() {
    if (this.sending || !this.pc.linked) return;
    this.sending = true;
    try {
      const owner = this.pc.pairing.fingerprint;
      if (owner !== this.owner) {
        this.owner = owner;
        this.waiting = new Set(await this.all());
        this.keep();
      }
      for (const id of [...this.waiting]) {
        const game = await this.load(id);
        if (game) {
          await this.pc.ask({ do: 'save', game: id, title: game.title, day: begun(id), sgf: game.sgf });
          const now = await this.load(id);
          /* it went on meanwhile, so it goes again */
          if (now && now.changed !== game.changed) continue;
        }
        this.waiting.delete(id);
        this.keep();
      }
      this.trouble = null;
    } catch (error) {
      if (!(error instanceof Lost)) this.trouble = error.message;
    } finally {
      this.sending = false;
    }
  }
}

/** The day a game began, which its name starts with; a game keeps its file name however often it changes. */
export function begun(id) {
  const d = new Date(parseInt(id.slice(0, 8), 36));
  return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map((n) => String(n).padStart(2, '0')).join('-');
}
