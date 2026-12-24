import { BLACK, PASS } from './board.js';
import { choose, count, gives, settled } from './bot.js';
import { human, kata } from './engine.js';
import { Search } from './mcts.js';

/** A bot answers at once when it is quick; a person takes a moment. */
const PAUSE = 450;
const wait = (ms) => new Promise((yes) => setTimeout(yes, ms));

/** A game against KataGo or the human-like network, played on the record that is open. */
export class Match {
  /** @param bot {kind: 'katago', visits} or {kind: 'human', rank}; colour: the bot's */
  constructor({ bot, colour }, { onMove, onEnd, onState, engines = { human, kata }, pause = PAUSE }) {
    Object.assign(this, { bot, colour, onMove, onEnd, onState, engines, pause });
    this.thinking = false;
    this.over = false;
    this.error = null;
    this.run = 0;
    /** What the bot thought of its game after each of its moves: {win, lead} of Black. */
    this.looks = [];
  }

  get name() {
    return this.bot.kind === 'human' ? `HumanSL ${this.bot.rank}` : 'KataGo';
  }

  get engine() {
    return this.bot.kind === 'human' ? this.engines.human : this.engines.kata;
  }

  stop() {
    this.run++;
    this.thinking = false;
  }

  /** Answers when it is the bot's turn. */
  async turn(kifu) {
    if (this.over) return;
    const node = kifu.current;
    if (kifu.over()) {
      this.finish(kifu);
      return;
    }
    if (node.toMove !== this.colour) return;
    const run = ++this.run;
    this.thinking = true;
    this.error = null;
    this.onState();
    const from = performance.now();
    let move;
    try {
      move = await (this.bot.kind === 'human' ? this.person(kifu) : this.katago(kifu));
      const left = this.pause - (performance.now() - from);
      if (left > 0) await wait(left);
    } catch (error) {
      if (run !== this.run) return;
      this.thinking = false;
      this.error = error.message;
      this.onState();
      return;
    }
    if (run !== this.run) return;
    this.thinking = false;
    this.looks.push(move.look);
    if (gives(kifu.size, node.number, this.colour, this.looks)) {
      this.end({ result: `${this.colour === BLACK ? 'W' : 'B'}+R` });
      return;
    }
    const next = this.onMove(move.point, node);
    if (next && kifu.over(next)) this.finish(kifu, next);
  }

  async person(kifu) {
    const { move, look } = await choose(kifu.position(), this.bot.rank, (p, o) => this.engine.look(p, o));
    return { point: move, look: { win: look.blackWin, lead: look.blackLead } };
  }

  async katago(kifu) {
    const position = kifu.position();
    const s = new Search(position, (p) => this.engine.look(p));
    await s.run(this.bot.visits, { lanes: this.engine.lanes });
    const look = { win: s.summary.winrate / 100, lead: s.summary.score };
    const { board, toMove, size, moves } = position;
    const latest = moves[moves.length - 1];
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
    this.thinking = true;
    this.onState();
    try {
      const look = await this.engine.look(kifu.position(node), this.bot.kind === 'human' ? { profile: 'rank_9d' } : {});
      this.thinking = false;
      this.end(score(look.ownership, kifu, node));
    } catch (error) {
      this.thinking = false;
      this.error = error.message;
      this.onState();
    }
  }

  end(what) {
    this.over = true;
    this.stop();
    this.onEnd(what);
  }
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
