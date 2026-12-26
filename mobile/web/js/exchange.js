/**
 * Keeps Progress on the phone and on the computer in step. The computer has the games and their
 * grades and packs what comes out of them; what was trained is sent both ways, so it counts on both.
 */

const KEPT = 'lizzie-progress';
/** How long after training the computer hears of it. */
const PAUSE = 20_000;
/** Between two looks at how the computer is doing. */
const LOOK = 2500;
/** The computer opens its library at the first question, which is quick; reading it goes on after. */
const PATIENCE = 60_000;
/** Answers sent at once. */
const MOST = 2000;

export class Exchange {
  /**
   * @param pc the computer, see Pc
   * @param tools () => the tools' code, or null while it is not loaded
   * @param onSaid (said, fresh) the computer answered; fresh when it sent new figures
   */
  constructor({ pc, tools, onSaid = () => {}, storage = localStorage, pause = PAUSE, look = LOOK, now = Date.now }) {
    Object.assign(this, { pc, tools, onSaid, storage, pause, look, now });
    this.kept = { owner: null, mark: '', sent: 0, from: 0, at: 0 };
    try {
      Object.assign(this.kept, JSON.parse(storage.getItem(KEPT)));
    } catch {
      /* begins anew */
    }
    this.timer = 0;
    this.running = null;
    this.on = false;
  }

  /** When the figures on show were packed, or 0. */
  get at() {
    return this.kept.at;
  }

  keep() {
    try {
      this.storage.setItem(KEPT, JSON.stringify(this.kept));
    } catch {
      /* asks for everything again next time, which does no harm */
    }
  }

  /** Asks the computer for its figures until it has nothing more to do; `update` has it fetch and grade. */
  run(update = false) {
    this.on = true;
    if (this.running) {
      this.more = true;
      this.update ||= update;
      return this.running;
    }
    this.update = update;
    this.running = this.follow().finally(() => {
      this.running = null;
    });
    return this.running;
  }

  stop() {
    this.on = false;
  }

  async follow() {
    let said;
    do {
      this.more = false;
      const { update } = this;
      this.update = false;
      said = await this.once('progress', update);
      if (said.busy && this.on) await new Promise((go) => setTimeout(go, this.look));
    } while (this.on && (said.busy || said.more || this.more));
    return said;
  }

  /** Something was trained; the computer hears of it a little later, all at once. */
  soon() {
    clearTimeout(this.timer);
    this.timer = setTimeout(() => {
      if (this.pc.linked && !this.running) this.once('answers').catch(() => {});
    }, this.pause);
  }

  async once(what, update = false) {
    const { pc } = this;
    const code = this.tools();
    const owner = pc.pairing && pc.pairing.fingerprint;
    if (this.kept.owner !== owner) Object.assign(this.kept, { owner, mark: '', sent: 0, from: 0 });
    const { kept } = this;
    const count = code.progressAnswers();
    if (kept.sent > count) kept.sent = 0;
    const lines = JSON.parse(code.progressSince(kept.sent)).slice(0, MOST);
    const sent = kept.sent + lines.length;
    const said = await pc.ask({
      do: what, have: code.progressReady() ? kept.mark : '', from: kept.from, answers: lines, days: JSON.parse(code.progressDays()), update,
    }, PATIENCE);
    if (this.kept.owner !== (pc.pairing && pc.pairing.fingerprint)) return said;
    const before = code.progressAnswers();
    if (said.answers.length) code.progressTakeAnswers(JSON.stringify(said.answers));
    /* what just came from there need not go back; an answer given meanwhile still has to go */
    kept.sent = sent === before ? code.progressAnswers() : sent;
    kept.from = said.count;
    if (said.packed) {
      code.progressTake(JSON.stringify(said.packed));
      Object.assign(kept, { mark: said.mark, at: this.now() });
    }
    this.keep();
    const more = said.more || sent < count;
    this.onSaid(said, !!said.packed || said.answers.length > 0);
    return { ...said, more };
  }
}
