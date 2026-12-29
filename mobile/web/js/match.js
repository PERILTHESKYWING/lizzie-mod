import { BLACK, PASS } from './board.js';
import { count, gives, settled } from './bot.js';
import { kata } from './engine.js';
import { Search } from './mcts.js';

/** A bot answers at once when it is quick; a person takes a moment. */
const PAUSE = 450;
/** A bot made for the computer is this deep when the phone has to stand in. */
const MOST_HERE = 200;
const wait = (ms) => new Promise((yes) => setTimeout(yes, ms));

/** The AI plays its reply when the rating of your move takes longer than this. */
const PATIENCE = 4000;

/** A game against KataGo or the human-like opponent, played on the record that is open. */
export class Match {
  /**
   * @param bot {kind: 'katago', visits} or {kind: 'human', level, style, mode, name}; colour: the bot's;
   *   kept: what the coach knew of the game when it was put away; from: how many moves there were before the game;
   *   own: from which move on the line of the game goes first among the branches
   * @param coach (match) => promise of the Coach of a game with the human-like opponent
   */
  constructor({ bot, colour, kept = null, from = 0, own = from }, { onMove, onEnd, onState, coach = null, engine = kata, pc = null, pause = PAUSE }) {
    Object.assign(this, { bot, colour, kept, from, own, onMove, onEnd, onState, engine, pc, pause });
    this.thinking = false;
    this.over = false;
    this.error = null;
    this.run = 0;
    /** The position the AI was asked about, or where it was your turn. */
    this.at = null;
    /** The human-like opponent, once its code is there. */
    this.coach = null;
    this.coaching = bot.kind === 'human' ? coach : null;
    /** The AI's reply while you decide about your blunder: {node, answer}. */
    this.held = null;
    /** What KataGo thought of its game after each of its moves: {win, lead} of Black. */
    this.looks = [];
  }

  get name() {
    return this.bot.kind === 'human' ? this.bot.name || 'HumanSL' : 'KataGo';
  }

  stop() {
    this.run++;
    this.thinking = false;
    this.held = null;
  }

  /** What the coach needs to go on with this game another day. */
  keep() {
    return this.coach ? this.coach.keep() : this.kept;
  }

  async ready() {
    if (!this.coaching || this.coach) return;
    this.coach = await this.coaching(this);
  }

  /** Goes on from this position, usually the one on the board: the AI answers, or it is your turn. */
  async turn(kifu, node = kifu.current) {
    if (this.over) return;
    this.at = node;
    const run = ++this.run;
    const from = performance.now();
    this.held = null;
    this.error = null;
    const mine = node.toMove === this.colour;
    this.thinking = mine && !kifu.over(node);
    this.onState();
    try {
      await this.ready();
    } catch (error) {
      if (run === this.run) this.fail(error);
      return;
    }
    if (run !== this.run) return;
    const { coach } = this;
    if (kifu.over(node)) {
      this.finish(kifu, node);
      return;
    }
    if (!mine) {
      if (coach) coach.turn(node);
      this.onState();
      return;
    }
    let answer;
    if (coach) {
      const yours = node.move && node.move.colour !== this.colour;
      if (yours) coach.played(node);
      answer = coach.reply(node);
      answer.catch(() => {});
      this.onState();
      if (yours && (await Promise.race([coach.judged(), wait(PATIENCE)])) === 'blunder') {
        if (run !== this.run) return;
        coach.hold();
        this.held = { node, answer };
        this.thinking = false;
        this.onState();
        return;
      }
    } else answer = this.katago(kifu, node);
    await this.give(kifu, node, answer, run, from);
  }

  /** You keep your blunder, and the AI plays its reply. */
  async goOn(kifu) {
    if (!this.held) return;
    const { node, answer } = this.held;
    this.held = null;
    this.coach.goOn();
    this.thinking = true;
    this.onState();
    await this.give(kifu, node, answer, this.run, performance.now());
  }

  async give(kifu, node, answer, run, from) {
    let move;
    try {
      move = await answer;
      const left = (move.pause ?? this.pause) - (performance.now() - from);
      if (left > 0) await wait(left);
    } catch (error) {
      if (run === this.run) this.fail(error);
      return;
    }
    if (run !== this.run) return;
    this.thinking = false;
    if (move.look) this.looks.push(move.look);
    if (move.resign || (move.look && gives(kifu.size, node.number, this.colour, this.looks))) {
      this.end({ result: `${this.colour === BLACK ? 'W' : 'B'}+R` });
      return;
    }
    const next = this.onMove(move.point, node);
    if (!next) return;
    if (kifu.over(next)) this.finish(kifu, next);
    else if (this.coach) {
      this.coach.turn(next);
      this.onState();
    }
  }

  fail(error) {
    this.thinking = false;
    this.error = error.message;
    this.onState();
  }

  /** Moves were taken back; the game goes on from the position on the board. */
  takenBack(kifu) {
    if (this.coach) this.coach.takenBack(kifu.current);
    return this.turn(kifu);
  }

  /** KataGo's answer from the computer, or null when the phone has to think itself. */
  async fromPc(position, visits) {
    if (!this.pc || !this.pc.awake) return null;
    return this.pc.search(position, visits).catch(() => null);
  }

  async katago(kifu, node = kifu.current) {
    const position = kifu.position(node);
    const { board, toMove, size, moves } = position;
    const latest = moves[moves.length - 1];
    const far = await this.fromPc(position, this.bot.visits);
    if (far) {
      const look = { win: far.winrate / 100, lead: far.score };
      const pass = !far.moves.length || (latest && latest.point === PASS && settled(far, size));
      return { point: pass ? PASS : far.moves[0].point, look };
    }
    const s = new Search(position, (p) => this.engine.look(p));
    await s.run(Math.min(MOST_HERE, this.bot.visits), { lanes: this.engine.lanes });
    const look = { win: s.summary.winrate / 100, lead: s.summary.score };
    if (latest && latest.point === PASS && settled(s.summary, size)) return { point: PASS, look };
    const [best] = s.candidates;
    if (best) return { point: best.point, look };
    /* one look only: the network's first idea */
    const order = [...s.summary.policy.keys()].sort((a, b) => s.summary.policy[b] - s.summary.policy[a]);
    for (const i of order) {
      if (i === size * size) break;
      if (board.legal(i, toMove) && !board.fillsOwnEye(i, toMove)) return { point: i, look };
    }
    return { point: PASS, look };
  }

  async finish(kifu, node = kifu.current) {
    if (this.over) return;
    const { run } = this;
    this.thinking = true;
    if (this.coach) this.coach.count(node);
    this.onState();
    try {
      const position = kifu.position(node);
      const look = (await this.fromPc(position, 100))
        || (await this.engine.look(position));
      if (run !== this.run) return;
      this.thinking = false;
      this.end(score(look.ownership, kifu, node));
    } catch (error) {
      if (run === this.run) this.fail(error);
    }
  }

  end(what) {
    this.over = true;
    this.stop();
    if (this.coach) this.coach.over(what.result);
    this.onEnd(what);
  }
}

/**
 * Takes back the last step; in a game against the AI your last move with the answer to it, also when the app was
 * opened again since. Returns whether there was one.
 */
export function takeBack(kifu, match = null) {
  const back = () => kifu.undo() || (!!match && kifu.takeBack(match.from, match.own));
  const done = back();
  while (done && match && kifu.current.toMove === match.colour && back());
  return done;
}

/** The result of a finished board: {result, margin, owner, dead}. */
export function score(ownership, kifu, node = kifu.current) {
  const c = count(ownership, node.board, kifu.komi + (kifu.territory ? 0 : kifu.given), kifu.territory);
  const { margin } = c;
  return { ...c, result: margin === 0 ? '0' : `${margin > 0 ? 'B' : 'W'}+${Math.abs(margin)}` };
}

/** "White wins by 3.5 points", from B+R, W+3.5 and the like. */
export function inWords(result) {
  if (/^(0|draw|jigo)$/i.test(result)) return 'The game is a draw.';
  const m = /^([BW])\+(.*)$/i.exec(result);
  if (!m) return result;
  const who = m[1].toUpperCase() === 'B' ? 'Black' : 'White';
  if (/^r/i.test(m[2])) return `${who} wins by resignation.`;
  if (/^t/i.test(m[2])) return `${who} wins on time.`;
  if (/^f/i.test(m[2])) return `${who} wins by forfeit.`;
  if (Number(m[2]) > 0) return `${who} wins by ${Number(m[2])} ${Number(m[2]) === 1 ? 'point' : 'points'}.`;
  return `${who} wins.`;
}
