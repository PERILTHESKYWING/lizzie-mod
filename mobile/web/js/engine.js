/**
 * The networks and the workers that run them. Where the phone's graphics chip can do it, one worker
 * looks at several positions at a time there; else each worker looks at one, and several of them make
 * the analysis faster. They end after a while without work, so the app costs nothing while you think.
 */

const STORE = 'lizzie-nets-1';
/** After this long without a question a network leaves memory; it is back in a second. */
const IDLE = 60_000;
/** Positions the graphics chip looks at together. */
const BATCH = 8;
/** A look that takes longer on the chip is better done by the processor. */
const SLOWEST = 300;
/** A chip that says nothing for as long as so many of these looks will not say anything any more. */
const PATIENCE = { start: 100, batch: 40 };
/** How much of the time the chip works, for each engine power; it rests in between and stays cooler. */
const WORK = { 1: 1 / 4, 2: 1 / 2, 4: 1 };
/** Times in a row that the chip may be taken away before the processor does the work. */
const LOSSES = 2;

/** `most`: how many workers may have it at once on the processor. */
const NETS = {
  kata: { file: 'engine/katago.lznet', name: 'KataGo', size: 27_301_968, most: 4 },
  human: { file: 'engine/humanv0.lznet', name: 'HumanSL', size: 28_896_400, most: 1 },
};

const here = (path) => new URL(path, document.baseURI).href;

async function store() {
  try {
    return await caches.open(STORE);
  } catch {
    /* some private windows have none */
    return null;
  }
}

export class Engine {
  constructor(id) {
    this.id = id;
    this.net = NETS[id];
    this.workers = [];
    this.queue = [];
    this.ready = null;
    this.idle = 0;
    this.share = null;
    /** 1, 2 or 4: workers on the processor, or how much of the time the graphics chip works. */
    this.strength = 1;
    this.held = false;
    /** What is known of the graphics chip, see Chip; null: it is not used. */
    this.chip = null;
    this.slowest = SLOWEST;
    /** Whether the chip runs the network now. */
    this.onChip = false;
    /** Thousandths of a second a worker takes for one look on the processor. */
    this.took = 0;
    this.soon = 0;
    this.watch = 0;
    this.losses = 0;
    /** Whether the chip is getting ready, and whether that is written down as a try. */
    this.trying = false;
    this.counted = false;
    this.onProgress = () => {};
  }

  /** Whether the network is already on this phone. */
  async has() {
    if (this.workers.length) return true;
    const kept = await store();
    return !!(kept && (await kept.match(here(this.net.file))));
  }

  /** The network file, from the phone or from the site. */
  async bytes() {
    const url = here(this.net.file);
    const kept = await store();
    const hit = kept && (await kept.match(url));
    if (hit) return hit.arrayBuffer();
    this.share = 0;
    this.onProgress(0);
    try {
      const answer = await fetch(url);
      if (!answer.ok) throw new Error(`The network file could not be loaded (${answer.status}).`);
      const parts = [];
      let got = 0;
      const reader = answer.body.getReader();
      for (;;) {
        const { done, value } = await reader.read();
        if (done) break;
        parts.push(value);
        got += value.length;
        const share = Math.min(0.99, got / this.net.size);
        if (share - this.share >= 0.01) this.onProgress((this.share = share));
      }
      const blob = new Blob(parts);
      const bytes = await blob.arrayBuffer();
      /* a login page of some wireless network is not a network of ours */
      if (new TextDecoder().decode(new Uint8Array(bytes, 0, 4)) !== 'LZN1') {
        throw new Error('The network file did not arrive whole. Try again.');
      }
      if (kept) await kept.put(url, new Response(blob)).catch(() => {});
      return bytes;
    } finally {
      this.share = null;
      this.onProgress(null);
    }
  }

  /** Loads the network and starts the workers, unless they are running. */
  start() {
    if (!this.ready) {
      this.ready = this.open().catch((error) => {
        this.stop();
        throw error;
      });
    }
    return this.ready;
  }

  async open() {
    const bytes = await this.bytes();
    this.onChip = false;
    let why = null;
    if (this.chip && this.chip.usable && navigator.gpu) {
      this.trying = true;
      this.count(!this.held);
      try {
        const { w, speed } = await this.worker(bytes.slice(0), { id: this.id, batch: BATCH, slowest: this.slowest });
        this.chip.works(speed);
        this.counted = false;
        this.onChip = true;
        this.workers = [w];
        this.rest();
        return;
      } catch (error) {
        why = error.message;
        this.count(false);
      } finally {
        this.trying = false;
        clearTimeout(this.watch);
      }
    }
    const all = await Promise.all(Array.from({ length: this.hands }, () => this.worker(bytes.slice(0))));
    /* had these failed too, it would not have been the chip's fault */
    if (why) this.chip.fails(why);
    this.workers = all.map(({ w }) => w);
    this.rest();
  }

  /** Writes a try of the chip down, or takes it back. */
  count(on) {
    if (on === this.counted) return;
    this.counted = on;
    if (on) this.chip.begins();
    else this.chip.forget();
  }

  /** Workers on the processor. */
  get hands() {
    return Math.min(this.strength, this.net.most);
  }

  /** Starts a worker with the network; `chip` for the graphics chip, see worker.js. */
  worker(bytes, chip = null) {
    return new Promise((yes, no) => {
      const worker = new Worker(here('engine/worker.js'), { type: 'module' });
      const w = { worker, jobs: [], from: 0, free: 0 };
      let ready = false;
      const failed = (message) => {
        worker.terminate();
        no(new Error(message || 'The engine could not start.'));
      };
      worker.onerror = (e) => {
        if (ready) this.broken(e.message);
        else failed(e.message);
      };
      worker.onmessage = ({ data }) => {
        if (ready) this.answered(w, data);
        else if (data.failed) failed(data.failed);
        else {
          ready = true;
          yes({ w, speed: data.ready.speed });
        }
      };
      worker.postMessage({ net: bytes, chip }, [bytes]);
      if (chip) this.patience(PATIENCE.start, () => !ready && failed('it did not answer'));
    });
  }

  /** Runs this when the chip has been silent for too long; the time the app is put aside does not count. */
  patience(looks, late) {
    clearTimeout(this.watch);
    this.late = [looks, late];
    if (!this.held) this.watch = setTimeout(late, looks * this.slowest);
  }

  /** Whether the graphics chip runs the network, or did the last time. */
  get chipLikely() {
    return this.workers.length ? this.onChip : !!this.chip && this.chip.proven;
  }

  /** How many positions to ask for side by side. */
  get lanes() {
    return this.chipLikely ? BATCH : this.hands;
  }

  /** Thousandths of a second for each look when there are many; 0 when unknown. */
  get speed() {
    return this.chipLikely ? this.chip.speed / WORK[this.strength] : this.took / this.hands;
  }

  /** Whether there is time for deeper answers than the processor can give. */
  get quick() {
    return this.chipLikely && this.speed < 80;
  }

  /** One look at a position. options: {profile} for the human network. */
  look(position, options = {}) {
    return new Promise((yes, no) => {
      this.queue.push({ position, options, yes, no });
      clearTimeout(this.idle);
      this.start().then(() => this.feedSoon(), (error) => {
        this.queue.splice(0).forEach((j) => j.no(error));
      });
    });
  }

  /** Stops asking the workers while the app is not on the screen. */
  hold(on) {
    if (on === this.held) return;
    this.held = on;
    /* the phone may close an app that is put aside, which says nothing about the chip */
    if (this.trying) this.count(!on);
    if (this.trying || (this.onChip && this.busy)) this.patience(...this.late);
    if (!on) this.feedSoon();
  }

  /** Lets those who ask at the same time get into one batch, and the chip have its rest. */
  feedSoon() {
    if (!this.onChip) this.feed();
    else if (!this.soon) {
      this.soon = setTimeout(() => {
        this.soon = 0;
        this.feed();
      }, Math.max(0, this.workers[0].free - performance.now()));
    }
  }

  feed() {
    for (const w of this.workers) {
      if (w.jobs.length || !this.queue.length || this.held) continue;
      w.jobs = this.onChip ? this.batch() : [this.queue.shift()];
      w.from = performance.now();
      w.worker.postMessage({ jobs: w.jobs.map((j) => ({ position: j.position.pack(), options: j.options })) });
      if (this.onChip) this.patience(PATIENCE.batch, () => this.chipGone(w.jobs, 'it stopped answering'));
    }
    if (!this.busy) this.rest();
  }

  /** The next jobs whose boards have the same size. */
  batch() {
    const { size } = this.queue[0].position;
    const jobs = this.queue.filter((j) => j.position.size === size).slice(0, BATCH);
    this.queue = this.queue.filter((j) => !jobs.includes(j));
    return jobs;
  }

  get busy() {
    return this.queue.length > 0 || this.workers.some((w) => w.jobs.length);
  }

  answered(w, data) {
    const { jobs } = w;
    w.jobs = [];
    const now = performance.now();
    const took = now - w.from;
    if (this.onChip) {
      clearTimeout(this.watch);
      if (data.error) {
        this.chipGone(jobs, data.error);
        return;
      }
      this.losses = 0;
      w.free = now + took * (1 / WORK[this.strength] - 1);
      if (jobs.length === BATCH) this.chip.works(this.chip.speed * 0.9 + (took / BATCH) * 0.1);
    } else this.took = this.took ? this.took * 0.9 + took * 0.1 : took;
    if (data.error) jobs.forEach((j) => j.no(new Error(data.error)));
    else jobs.forEach((j, i) => j.yes(data.values[i]));
    this.feedSoon();
  }

  /** The phone takes the chip away from an app it puts aside; the work begins again, if need be without it. */
  chipGone(jobs, why) {
    if (++this.losses > LOSSES) this.chip.fails(why);
    const waiting = [...jobs, ...this.queue.splice(0)];
    this.stop();
    this.queue.push(...waiting);
    this.start().then(() => this.feedSoon(), (error) => {
      this.queue.splice(0).forEach((j) => j.no(error));
    });
  }

  broken(message) {
    const lost = [...this.queue.splice(0), ...this.workers.flatMap((w) => w.jobs)];
    this.stop();
    lost.forEach((j) => j.no(new Error(message || 'The engine stopped.')));
  }

  rest() {
    clearTimeout(this.idle);
    this.idle = setTimeout(() => {
      if (!this.busy) this.stop();
    }, IDLE);
  }

  stop() {
    clearTimeout(this.idle);
    this.workers.forEach((w) => w.worker.terminate());
    this.workers = [];
    this.onChip = false;
    this.ready = null;
    clearTimeout(this.watch);
    clearTimeout(this.soon);
    this.soon = 0;
  }

  /** How hard to work: 1, 2 or 4. More workers come at the next start. */
  power(strength) {
    if (strength === this.strength) return;
    this.strength = strength;
    if (!this.busy && !this.onChip) this.stop();
  }
}

export const kata = new Engine('kata');
export const human = new Engine('human');
