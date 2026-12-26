/**
 * What is known of this phone's graphics chip, kept on the phone: whether it may run a network, and
 * how fast it does. A page that takes too much memory is closed by the phone without a word, so each
 * try is written down before it begins; after two that did not come to an end the chip is left alone.
 */
const TRIES = 2;
/** Raised when gpu.js learns something, so that every phone tries again. */
const RUNNER = 1;

const here = {
  getItem: (key) => localStorage.getItem(key),
  setItem: (key, value) => localStorage.setItem(key, value),
};

export class Chip {
  constructor(id, { store = here, runner = RUNNER } = {}) {
    Object.assign(this, { key: `lizzie-chip-${id}`, store });
    this.known = { runner, tries: 0, speed: 0, why: null };
    try {
      const kept = JSON.parse(store.getItem(this.key));
      if (kept && kept.runner === runner) Object.assign(this.known, kept);
    } catch {
      /* nothing kept, or nothing to read */
    }
  }

  keep(changes) {
    Object.assign(this.known, changes);
    try {
      this.store.setItem(this.key, JSON.stringify(this.known));
    } catch {
      /* a private window keeps nothing */
    }
  }

  get usable() {
    return this.known.tries < TRIES;
  }

  /** Whether it ran the network the last time. */
  get proven() {
    return this.usable && this.known.speed > 0;
  }

  /** Thousandths of a second for one look when it is kept busy; 0 when unknown. */
  get speed() {
    return this.known.speed;
  }

  /** Why it is not used, or null. */
  get why() {
    return this.usable ? null : this.known.why || 'the app was closed while it started';
  }

  begins() {
    this.keep({ tries: this.known.tries + 1 });
  }

  /** The try was broken off for a reason of its own, such as the app leaving the screen. */
  forget() {
    this.keep({ tries: Math.max(0, this.known.tries - 1) });
  }

  works(speed) {
    this.keep({ tries: 0, speed, why: null });
  }

  /** It cannot do it, or not as fast as the processor. */
  fails(why) {
    this.keep({ tries: TRIES, speed: 0, why });
  }
}
