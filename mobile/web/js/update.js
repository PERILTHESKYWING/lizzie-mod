/** New versions of the app: loaded in the background, shown without waiting for the next visit. */

/** A version that arrives this soon after the start is shown at once; later you are busy. */
const FRESH = 12_000;

/**
 * Keeps the app on the phone and up to date.
 * @param worker navigator.serviceWorker
 * @param reload shows the new version
 * @param idle () => whether you have not touched anything yet
 */
export class Updates {
  constructor({ worker, reload, idle, now = () => performance.now() }) {
    Object.assign(this, { worker, reload, idle, now });
    /** Whether a newer version is on the phone and waits to be shown. */
    this.waiting = false;
    this.registration = null;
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
      if (this.now() < FRESH && this.idle()) this.reload();
    });
    this.registration = await this.worker.register(file, { updateViaCache: 'none' });
  }

  /** Looks for a new version and shows it. Resolves with false when this is the newest. */
  async check() {
    if (!this.waiting) {
      if (!this.registration) return false;
      await this.registration.update();
      const coming = this.registration.installing || this.registration.waiting;
      if (!coming && !this.waiting) return false;
      if (coming) await settled(coming);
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
