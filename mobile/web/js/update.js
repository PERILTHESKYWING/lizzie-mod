/** New versions of the app: loaded in the background, shown without waiting for the next visit. */

/** A version that arrives this soon after the start is shown at once; later you are asked. */
const FRESH = 12_000;
/** An app that stays open for days looks again after this long, when you come back to it. */
const OFTEN = 10 * 60_000;

/**
 * Keeps the app on the phone and up to date.
 * @param worker navigator.serviceWorker
 * @param reload shows the new version
 * @param idle () => whether you have not touched anything yet
 * @param tell a new version is ready while you are busy
 */
export class Updates {
  constructor({ worker, reload, idle, tell, now = () => performance.now() }) {
    Object.assign(this, { worker, reload, idle, tell, now });
    /** Whether a newer version is on the phone and waits to be shown. */
    this.waiting = false;
    this.registration = null;
    this.looked = 0;
    this.checking = false;
  }

  async start(file) {
    /* the very first visit has no older version to replace */
    let first = !this.worker.controller;
    this.worker.addEventListener('controllerchange', () => {
      if (first) {
        first = false;
        return;
      }
      this.waiting = true;
      if (this.checking) return;
      if (this.now() < FRESH && this.idle()) this.reload();
      else this.tell();
    });
    this.registration = await this.worker.register(file, { updateViaCache: 'none' });
  }

  /** You come back to the app: the new version is there, or it is time to look for one. */
  back() {
    if (this.waiting) this.reload();
    else if (this.registration && this.now() - this.looked > OFTEN) {
      this.looked = this.now();
      this.registration.update().catch(() => {});
    }
  }

  /** Looks for a new version and shows it. Resolves with false when this is the newest. */
  async check() {
    if (!this.waiting) {
      if (!this.registration) return false;
      this.checking = true;
      try {
        await this.registration.update();
        const coming = this.registration.installing || this.registration.waiting;
        if (!coming && !this.waiting) return false;
        if (coming) await settled(coming);
      } finally {
        this.checking = false;
      }
    }
    this.reload();
    return true;
  }
}

/** Waits until a version is in use; fails when it could not be loaded. */
function settled(version) {
  return new Promise((yes, no) => {
    const look = () => {
      if (version.state === 'activated') yes();
      else if (version.state === 'redundant') no(new Error('The new version could not be loaded.'));
      else return false;
      version.removeEventListener('statechange', look);
      return true;
    };
    if (!look()) version.addEventListener('statechange', look);
  });
}
