/**
 * The networks and the workers that run them. A worker holds one network and looks at one position
 * at a time; several of them make the analysis faster. They end after a while without work, so the
 * app costs nothing while you think.
 */

const STORE = 'lizzie-nets-1';
/** After this long without a question a network leaves memory; it is back in a second. */
const IDLE = 60_000;

const NETS = {
  kata: { file: 'engine/katago.lznet', name: 'KataGo', size: 27_301_968 },
  human: { file: 'engine/humanv0.lznet', name: 'HumanSL', size: 28_896_400 },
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

class Engine {
  constructor(id) {
    this.id = id;
    this.net = NETS[id];
    this.workers = [];
    this.queue = [];
    this.ready = null;
    this.idle = 0;
    this.share = null;
    this.lanes = 1;
    this.held = false;
    /** Thousandths of a second one look takes, as measured on this phone. */
    this.speed = 0;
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
    const wanted = this.lanes;
    this.workers = await Promise.all(Array.from({ length: wanted }, (_, i) => new Promise((yes, no) => {
      const worker = new Worker(here('engine/worker.js'), { type: 'module' });
      const w = { worker, job: null };
      worker.onerror = (e) => {
        no(new Error(e.message || 'The engine could not start.'));
        this.broken(e.message);
      };
      worker.onmessage = ({ data }) => {
        if (data.ready) yes(w);
        else if (data.failed) no(new Error(data.failed));
        else this.answered(w, data);
      };
      const mine = i === wanted - 1 ? bytes : bytes.slice(0);
      worker.postMessage({ net: mine }, [mine]);
    })));
    this.rest();
  }

  /** One look at a position. options: {profile} for the human network. */
  look(position, options = {}) {
    return new Promise((yes, no) => {
      this.queue.push({ position, options, yes, no });
      clearTimeout(this.idle);
      this.start().then(() => this.feed(), (error) => {
        this.queue.splice(0).forEach((j) => j.no(error));
      });
    });
  }

  /** Stops asking the workers while the app is not on the screen. */
  hold(on) {
    this.held = on;
    if (!on) this.feed();
  }

  feed() {
    for (const w of this.workers) {
      if (w.job || !this.queue.length || this.held) continue;
      w.job = this.queue.shift();
      w.from = performance.now();
      w.worker.postMessage({ position: w.job.position.pack(), options: w.job.options });
    }
    if (!this.busy) this.rest();
  }

  get busy() {
    return this.queue.length > 0 || this.workers.some((w) => w.job);
  }

  answered(w, data) {
    const { job } = w;
    w.job = null;
    const took = performance.now() - w.from;
    this.speed = this.speed ? this.speed * 0.9 + took * 0.1 : took;
    this.feed();
    if (!job) return;
    if (data.error) job.no(new Error(data.error));
    else job.yes(data.value);
  }

  broken(message) {
    const lost = [...this.queue.splice(0), ...this.workers.map((w) => w.job).filter(Boolean)];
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
    this.ready = null;
  }

  /** How many positions to look at side by side; takes effect at the next start. */
  power(lanes) {
    if (lanes === this.lanes) return;
    this.lanes = lanes;
    if (!this.busy) this.stop();
  }
}

export const kata = new Engine('kata');
export const human = new Engine('human');
