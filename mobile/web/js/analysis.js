import { kata } from './engine.js';
import { Search } from './mcts.js';

/** Searches kept for going on with later. */
const KEPT = 24;
/** At most this often the screen hears of a running search. */
const BEAT = 250;

/**
 * Lizzie's two kinds of analysis: the position on the board, for as long as the limit allows, and
 * the whole game move by move. Both stop by themselves; nothing runs when they are done.
 */
export class Analysis {
  /** @param shows () => {kifu, node} on the screen; onChange(node) after new numbers */
  constructor({ shows, onChange, onState, look = (p) => kata.look(p), lanes = () => kata.lanes }) {
    Object.assign(this, { shows, onChange, onState, look, lanes });
    this.on = false;
    this.limit = 100;
    this.running = null;
    /** {done, total, visits} of the whole-game run, or null. */
    this.auto = null;
    this.error = null;
    this.searches = new Map();
    this.beat = 0;
  }

  /** Turns the analysis of the board on or off. */
  toggle(on = !this.on) {
    this.on = on;
    this.error = null;
    this.follow();
    this.onState();
  }

  /** Called whenever another position is shown. */
  follow() {
    if (this.running) this.running.stopped = true;
    const { kifu, node } = this.shows();
    if (!this.on || kifu.position(node).over) return;
    if (node.analysis && node.analysis.visits >= this.limit) return;
    this.ponder(kifu, node);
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
    this.running = run;
    const s = this.search(kifu, node);
    try {
      await s.run(this.limit, {
        lanes: this.lanes(),
        stop: () => run.stopped,
        onVisit: () => this.note(node, s),
      });
    } catch (error) {
      if (!run.stopped) this.fail(error);
    }
    if (this.running === run) this.running = null;
    this.note(node, s, true);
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
    this.searches.clear();
    if (this.running) this.running.stopped = true;
    if (this.auto) this.auto.stopped = true;
    this.auto = null;
    for (const n of kifu.all()) n.analysis = null;
    this.follow();
  }

  /** Looks at every position of the main line that has had fewer visits than this. */
  async whole(kifu, visits) {
    this.halt();
    const todo = kifu.mainLine().filter((n) => !n.analysis || n.analysis.visits < visits);
    if (!todo.length) return true;
    const run = { done: 0, total: todo.length, visits, stopped: false };
    this.auto = run;
    this.error = null;
    this.onState();
    const lane = async () => {
      while (todo.length && !run.stopped) {
        const node = todo.shift();
        const s = this.search(kifu, node);
        await s.run(visits, { stop: () => run.stopped });
        run.done++;
        if (keep(node, s)) this.onChange(node);
        this.onState();
      }
    };
    try {
      await Promise.all(Array.from({ length: this.lanes() }, lane));
    } catch (error) {
      if (!run.stopped) this.fail(error);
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

/** Keeps the deeper of two analyses. */
export function keep(node, search) {
  const s = search.summary;
  if (!s || (node.analysis && node.analysis.visits > s.visits)) return false;
  node.analysis = {
    visits: s.visits, winrate: s.winrate, score: s.score, moves: search.candidates.slice(0, 20),
    ownership: s.ownership ? Array.from(s.ownership) : null,
  };
  return true;
}
