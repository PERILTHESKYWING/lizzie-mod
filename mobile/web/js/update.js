/** New versions of the app: a pop-up as soon as there is one, and the next time you open the app it is there. */

/** Coming back to the app looks for a new version, but not more often than this. */
const OFTEN = 60_000;

/**
 * Keeps the app on the phone and up to date.
 * @param worker navigator.serviceWorker
 * @param version the version that is running
 * @param newest async () => the version the site has now
 * @param reload shows the version that is on the phone
 * @param tell async () => asks whether to update now; the answer
 */
export class Updates {
  constructor({ worker, version, newest, reload, tell, now = () => Date.now() }) {
    Object.assign(this, { worker, version, newest, reload, tell, now });
    /** Whether a newer version is on the phone and waits to be shown. */
    this.waiting = false;
    this.registration = null;
    this.looked = 0;
    this.checking = false;
    /** You were asked about the new version, and said later. */
    this.asked = false;
    this.later = false;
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
      if (!this.checking) this.offer();
    });
    this.registration = await this.worker.register(file, { updateViaCache: 'none' });
    await this.look();
  }

  /** Asks the site itself: the browser looks for new versions when it likes, and tells nobody until one is loaded. */
  async look() {
    this.looked = this.now();
    if (!this.registration || !(await this.newer())) return;
    /* loading it can begin while you read the question, or after you put it off */
    this.registration.update().catch(() => {});
    await this.offer();
  }

  /** Whether the site has another version than this one; false without a connection. */
  async newer() {
    try {
      const there = await this.newest();
      return !!there && there !== this.version;
    } catch {
      return false;
    }
  }

  async offer() {
    if (this.asked) return;
    this.asked = true;
    this.later = !(await this.tell());
  }

  /** You come back to the app: the version you put off is shown, or it is time to look for one. */
  async back() {
    if (this.waiting && this.later) this.reload();
    else if (this.now() - this.looked > OFTEN) await this.look();
  }

  /** Loads the new version and shows it. Resolves with false when this is the newest. */
  async check() {
    if (!this.waiting) {
      if (!this.registration) return false;
      this.checking = true;
      try {
        await this.registration.update();
        const coming = this.registration.installing || this.registration.waiting;
        if (coming) await settled(coming);
        else if (!this.waiting && !(await this.newer())) return false;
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
