import { kata } from './engine.js';
import { Search } from './mcts.js';
import { Lost } from './pc.js';

/** Searches kept for going on with later. */
const KEPT = 24;
/** At most this often the screen hears of a running search. */
const BEAT = 250;
/** Positions the computer gets at once: more than it looks at together, so it never waits for the next. */
const FAR_LANES = 10;
/** The first answer of the computer comes at once, the next ones go deeper. */
const FIRST = 100;

/**
 * Lizzie's two kinds of analysis: the position on the board, for as long as the limit allows, and
 * the whole game move by move. Both stop by themselves; nothing runs when they are done. Your
 * computer does the work when it is there, else the phone.
 */
export class Analysis {
  /**
   * @param shows () => {kifu, node} on the screen
   * @param onChange (node) after new numbers
   * @param pc the computer, see Pc
   */
  constructor({ shows, onChange, onState, look = (p) => kata.look(p), lanes = () => kata.lanes, pc = null }) {
    Object.assign(this, { shows, onChange, onState, look, lanes, pc });
    this.on = false;
    /** Visits for the position on the board, on the phone and on the computer. */
    this.limit = 100;
    this.farLimit = 2000;
    /** Goes up when results of before no longer count. */
    this.epoch = 0;
    this.running = null;
    /** {done, total, far, waking, lost} of the whole-game run, or null; far: on the computer. */
    this.auto = null;
    this.error = null;
    this.searches = new Map();
    this.beat = 0;
  }

  /** Turns the analysis of the board on or off. */
  toggle(on = !this.on) {
    this.on = on;
    this.error = null;
    if (on) this.reach();
    this.follow();
    this.onState();
  }

  /** Called whenever another position is shown. */
  follow() {
    if (this.running) this.running.stopped = true;
    const { kifu, node } = this.shows();
    if (!this.on || kifu.position(node).over) return;
    if (this.far) {
      if (!node.analysis || node.analysis.visits < this.farLimit * 0.95) this.ponderFar(kifu, node);
      return;
    }
    /* until the computer's engine runs, the phone begins */
    if (this.pc && this.pc.linked) this.pc.wake().then((runs) => runs && this.on && this.follow());
    if (node.analysis && node.analysis.visits >= this.limit) return;
    this.ponder(kifu, node);
  }

  /** Whoever starts something wants the computer now, not when it is next looked for. */
  reach() {
    if (this.pc && !this.pc.linked) this.pc.call();
  }

  /** The computer has come: it takes over what the phone is at. */
  arrived() {
    if (this.on) this.follow();
    /* the run goes over by itself once the engine there answers, see `whole` */
    if (this.auto) this.pc.wake();
  }

  /** Whether the computer does the work. */
  get far() {
    return !!this.pc && this.pc.awake;
  }

  async ponderFar(kifu, node) {
    const run = { stopped: false };
    const { epoch } = this;
    this.running = run;
    const position = kifu.position(node);
    try {
      for (let visits = FIRST; !run.stopped; ) {
        const from = performance.now();
        const wanted = Math.min(visits, this.farLimit);
        const found = await this.pc.search(position, wanted);
        /* what comes back too late for the screen is still true of its position */
        if (epoch === this.epoch && write(node, found)) this.onChange(node);
        if (wanted === this.farLimit) break;
        visits *= performance.now() - from < 500 ? 4 : 2;
      }
    } catch (error) {
      if (this.running === run) this.running = null;
      if (run.stopped) return;
      if (error instanceof Lost) this.follow();
      else this.fail(error);
    }
    if (this.running === run) this.running = null;
    this.onState();
  }

  /** Whether the engine is thinking about the board right now. */
  get busy() {
    return !!this.running && !this.running.stopped;
  }

  search(kifu, node) {
    let s = this.searches.get(node);
    if (!s && node.move && this.searches.has(node.parent)) {
      s = this.searches.get(node.parent).after(node.move.point);
    }
    if (!s || s.root.position.komi !== kifu.komi) s = new Search(kifu.position(node), this.look);
    this.searches.delete(node);
    this.searches.set(node, s);
    if (this.searches.size > KEPT) this.searches.delete(this.searches.keys().next().value);
    return s;
  }

  async ponder(kifu, node) {
    const run = { stopped: false };
    const { epoch } = this;
    this.running = run;
    const s = this.search(kifu, node);
    /* a look that was under way when the numbers were cleared must not bring them back */
    const note = (now) => epoch === this.epoch && this.note(node, s, now);
    try {
      await s.run(this.limit, {
        lanes: this.lanes(),
        stop: () => run.stopped,
        onVisit: () => note(false),
      });
    } catch (error) {
      if (!run.stopped) this.fail(error);
    }
    if (this.running === run) this.running = null;
    note(true);
    this.onState();
  }

  fail(error) {
    this.on = false;
    this.auto = null;
    this.error = error.message;
  }

  /** Writes a search down at its node. */
  note(node, s, now = false) {
    const time = Date.now();
    if (!now && time - this.beat < BEAT) return;
    this.beat = time;
    if (keep(node, s)) this.onChange(node);
  }

  /** Forgets every search: the komi or the rules have changed. */
  reset(kifu) {
    this.epoch++;
    this.searches.clear();
    if (this.running) this.running.stopped = true;
    if (this.auto) this.auto.stopped = true;
    this.auto = null;
    for (const n of kifu.all()) n.analysis = null;
    this.follow();
  }

  /**
   * Looks at every position of the main line that has had fewer visits than this: `near` on the
   * phone, `far` on the computer. A computer that comes while the phone is at it does the rest, and
   * what the phone has looked at too, as it looks deeper. Resolves with whether it got to the end.
   */
  async whole(kifu, near, far = near) {
    this.halt();
    const run = { done: 0, total: 0, far: this.far, stopped: false, waking: !!this.pc && this.pc.linked && !this.far };
    this.auto = run;
    this.error = null;
    this.reach();
    this.onState();
    if (run.waking) {
      await this.pc.wake();
      run.waking = false;
      if (run.stopped) return false;
    }
    let todo = [];
    const finished = () => {
      run.done++;
      this.onState();
    };
    const { epoch } = this;
    const lane = async () => {
      const stop = () => run.stopped || this.far;
      while (todo.length && !stop()) {
        const node = todo.shift();
        const s = this.search(kifu, node);
        await s.run(near, { stop });
        if (epoch !== this.epoch) return;
        if (keep(node, s)) this.onChange(node);
        finished();
      }
    };
    const farLane = async () => {
      while (todo.length && !run.stopped) {
        const node = todo.shift();
        let found;
        try {
          found = await this.pc.search(kifu.position(node), far);
        } catch (error) {
          if (!(error instanceof Lost) || run.stopped) throw error;
          todo.unshift(node);
          run.lost = true;
          this.onState();
          const there = await this.pc.back(() => run.stopped);
          run.lost = false;
          if (!there) {
            throw new Error('Your PC is gone. Auto analysis can go on later.');
          }
          continue;
        }
        if (epoch !== this.epoch) return;
        if (write(node, found)) this.onChange(node);
        finished();
      }
    };
    try {
      do {
        run.far = this.far;
        const enough = run.far ? far * 0.95 : near;
        todo = kifu.mainLine().filter((n) => !n.analysis || n.analysis.visits < enough);
        Object.assign(run, { done: 0, total: todo.length });
        this.onState();
        await Promise.all(Array.from({ length: run.far ? FAR_LANES : this.lanes() }, run.far ? farLane : lane));
      } while (!run.stopped && !run.far && this.far);
    } catch (error) {
      if (!run.stopped) this.fail(error);
      run.stopped = true;
    }
    const whole = !run.stopped && !this.error;
    if (this.auto === run) this.auto = null;
    this.onState();
    return whole;
  }

  halt() {
    if (this.auto) this.auto.stopped = true;
    this.auto = null;
    this.onState();
  }
}

/** Writes a search of the phone down, unless a deeper one is there. */
export function keep(node, search) {
  const s = search.summary;
  return !!s && write(node, {
    visits: s.visits, winrate: s.winrate, score: s.score, moves: search.candidates.slice(0, 20),
    ownership: s.ownership ? Array.from(s.ownership) : null,
  });
}

/** Keeps the deeper of two analyses. */
export function write(node, analysis) {
  if (node.analysis && node.analysis.visits > analysis.visits) return false;
  node.analysis = analysis;
  return true;
}
