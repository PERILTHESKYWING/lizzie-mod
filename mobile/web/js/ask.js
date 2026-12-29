import { BLACK, Board, PASS, WHITE } from './board.js';
import { count } from './bot.js';
import { human, kata } from './engine.js';
import { Search, utility } from './mcts.js';
import { Lost } from './pc.js';
import { Position } from './position.js';
import { nameOf, pointOf } from './sgf.js';

/**
 * Answers the training tools' questions, which are the ones the desktop asks KataGo's analysis
 * engine, in the same words. Your computer answers when it is there, else the phone's own networks,
 * with fewer looks as they are much slower.
 */

/** Looks the phone takes for a question of so many visits, on its processor or on its graphics chip. */
const near = (visits, quick) => {
  if (visits <= 1) return 1;
  return quick ? Math.max(8, Math.min(64, Math.round(visits / 4))) : Math.max(5, Math.min(16, Math.round(visits / 16)));
};
export const NO_HUMAN = 'no human network';

const colour = (letter) => (/^b$/i.test(letter) ? BLACK : WHITE);
const named = (moves) => moves.map(([c, move]) => [colour(c), move]);

/** What a question asks for, in the app's own terms. */
export function read(query) {
  const size = query.boardXSize;
  const point = (name) => pointOf(name, size);
  const only = query.allowMoves && query.allowMoves[0].moves.map(point);
  const without = query.avoidMoves && point(query.avoidMoves[0].moves[0]);
  const stones = named(query.initialStones || []);
  const moves = named(query.moves || []);
  const of = (c) => stones.filter(([s]) => s === c).map(([, name]) => point(name));
  return {
    size, only, without, visits: query.maxVisits || 1, komi: query.komi,
    territory: /jap|korea|territory/i.test(query.rules), black: of(BLACK), white: of(WHITE),
    first: moves.length ? moves[0][0] : colour(query.initialPlayer || 'B'),
    moves: moves.flatMap(([c, name]) => [c, point(name)]),
    ownership: !!query.includeOwnership, policy: !!query.includePolicy,
    profile: (query.overrideSettings || {}).humanSLProfile || null, coach: query.coach || null,
  };
}

/** A question of the AI Coach for the computer: a turn of the AI, or the review of a position. */
const forCoach = ({ size, territory, black, white, komi, first, moves, visits, profile, coach }) => ({
  ...coach, size, territory, black, white, komi, first, moves, ...(coach.do === 'review' ? { visits, profile } : {}),
});

/** The position of a question for the phone's networks. */
export function position(q) {
  const board = new Board(q.size);
  for (const p of q.black) board.stones[p] = BLACK;
  for (const p of q.white) board.stones[p] = WHITE;
  let at = board;
  const boards = [board];
  const moves = [];
  let toMove = q.first;
  for (let i = 0; i < q.moves.length; i += 2) {
    const next = at.copy();
    next.play(q.moves[i + 1], q.moves[i]);
    at = next;
    boards.push(at);
    moves.push({ colour: q.moves[i], point: q.moves[i + 1] });
    toMove = q.moves[i] === BLACK ? WHITE : BLACK;
  }
  return new Position(at, {
    komi: q.komi, toMove, territory: q.territory, boards: boards.slice(-3), moves: moves.slice(-5),
    extra: q.territory ? at.ahead() : 0,
  });
}

/** An answer of the computer in KataGo's words. */
export function fromPc(found, size) {
  return {
    rootInfo: { visits: found.visits, winrate: found.winrate, scoreLead: found.lead, humanWinrate: found.humanWinrate },
    moveInfos: found.moves.map((m) => ({
      move: nameOf(m.point, size), visits: m.visits, winrate: m.winrate, scoreLead: m.lead, prior: m.prior,
      pv: m.line.map((p) => nameOf(p, size)),
    })),
    ownership: found.ownership, policy: found.policy, humanPolicy: found.human,
  };
}

/** A search of the phone in KataGo's words: all from the side to move, illegal points at -1. */
function fromPhone(search, q) {
  const { root } = search;
  const sign = root.sign;
  const { visits, winrate, score } = search.summary;
  return {
    rootInfo: { visits, winrate: (sign === 1 ? winrate : 100 - winrate) / 100, scoreLead: sign * score },
    moveInfos: search.candidates.map((m) => ({
      move: nameOf(m.point, q.size), visits: m.visits, winrate: m.winrate / 100, scoreLead: m.score, prior: m.prior,
      pv: m.pv.map((p) => nameOf(p, q.size)),
    })),
    ownership: q.ownership ? Array.from(root.look.ownership, (v) => sign * v) : undefined,
    policy: q.policy ? odds(root.look.policy) : undefined,
  };
}

/** How many of the likely moves are looked at in a turn of the AI Coach, and what share is enough. */
const FEWEST = 5;
const MOST = 12;
const ENOUGH = 0.95;
/** A pass this likely is worth a look. */
const PASSING = 0.05;
/** A review of so many visits is one before the player's move, not only of the move itself. */
const THOROUGH = 300;

/** The most likely points, best first, until they make up nearly all of the odds. */
function likely(policy, most, allowed) {
  const order = [...policy.keys()].filter((i) => policy[i] > 0 && allowed(i)).sort((a, b) => policy[b] - policy[a]);
  const all = order.reduce((sum, i) => sum + policy[i], 0);
  let sum = 0;
  return order.slice(0, most).filter((i) => {
    if (sum >= ENOUGH * all) return false;
    sum += policy[i];
    return true;
  });
}

const odds = (policy) => Array.from(policy, (p) => p || -1);

export class Asker {
  constructor({ pc, look = (p) => kata.look(p), people = (p, o) => human.look(p, o), lanes = () => kata.lanes, quick = () => kata.quick }) {
    Object.assign(this, { pc, look, people, lanes, quick });
  }

  /** Resolves with KataGo's answer; `dropped` says when nobody waits for it any more. */
  async ask(query, dropped = () => false) {
    const q = read(query);
    if (q.coach) return this.forCoach(q, dropped);
    if (await this.pc.wake()) {
      try {
        return await this.there(q);
      } catch (error) {
        if (error.message === NO_HUMAN) return this.here(q, dropped);
        if (!(error instanceof Lost)) throw error;
      }
    }
    return this.here(q, dropped);
  }

  async there(q) {
    const { visits, profile } = q;
    if (profile && !this.pc.human) throw new Error(NO_HUMAN);
    const question = { do: 'search', ...q, visits };
    for (const key of ['only', 'without', 'profile']) if (question[key] === null || question[key] === undefined) delete question[key];
    try {
      return fromPc(await this.pc.ask(question), q.size);
    } catch (error) {
      if (profile && !this.pc.human) throw new Error(NO_HUMAN);
      throw error;
    }
  }

  async forCoach(q, dropped) {
    if ((await this.pc.wake()) && this.pc.human) {
      try {
        const found = await this.pc.ask(forCoach(q));
        if (found.humanPolicy) return found;
      } catch {
        /* the line is lost, or that Lizzie is older than the coach: the phone can do it, too */
      }
    }
    return q.coach.do === 'turn' ? this.turn(q) : this.review(q, dropped);
  }

  /**
   * The search of the AI's turn on the phone. The odds of the rank decide the move; one look at each
   * of the likely ones tells what they are worth.
   */
  async turn(q) {
    const at = position(q);
    const { size, board, toMove } = at;
    const sign = toMove === BLACK ? 1 : -1;
    const area = size * size;
    const [people, root] = await Promise.all([this.people(at, { profile: q.profile }), this.look(at)]);
    const most = Math.max(FEWEST, Math.min(MOST, Math.round(q.visits / 30)));
    const points = likely(people.policy, most, (i) => i < area && board.legal(i, toMove));
    /* what the network itself would play is the measure for the others */
    const [best] = likely(root.policy, 1, (i) => i < area && board.legal(i, toMove));
    if (best !== undefined && !points.includes(best)) points.push(best);
    const centre = 0.8 * root.blackLead;
    const move = (point, look, prior) => {
      const lead = sign * look.blackLead;
      return {
        move: nameOf(point, size), visits: 1, winrate: sign === 1 ? look.blackWin : 1 - look.blackWin, scoreLead: lead,
        scoreStdev: look.scoreDeviation, utility: sign * utility(look, size, centre), playSelectionValue: prior,
        humanPrior: people.policy[point === PASS ? area : point],
      };
    };
    const moves = (await Promise.all(points.map(async (point) => {
      const next = at.play(point);
      return next && move(point, await this.look(next), root.policy[point]);
    }))).filter(Boolean);
    const last = at.moves[at.moves.length - 1];
    if (last && last.point === PASS) {
      /* passing too ends the game, with the board as it is */
      const { margin } = count(root.ownership, board, q.komi, q.territory);
      moves.push(move(PASS, { blackLead: margin, blackWin: margin > 0 ? 1 : margin < 0 ? 0 : 0.5 }, root.policy[area]));
    } else if (root.policy[area] > PASSING || people.policy[area] > PASSING) {
      moves.push(move(PASS, await this.look(at.play(PASS)), root.policy[area]));
    }
    moves.sort((a, b) => b.utility - a.utility);
    return {
      rootInfo: { visits: moves.length + 1, winrate: sign === 1 ? root.blackWin : 1 - root.blackWin, scoreLead: sign * root.blackLead },
      moveInfos: moves.map((m, order) => ({ ...m, order })), humanPolicy: odds(people.policy),
    };
  }

  /** The review of a position on the phone: a few looks of KataGo and the odds of the rank. */
  async review(q, dropped) {
    const at = position(q);
    const search = new Search(at, this.look);
    const [people] = await Promise.all([
      this.people(at, { profile: q.profile }),
      search.run((q.visits >= THOROUGH ? 6 : 2) * (this.quick() ? 4 : 1), { lanes: this.lanes(), stop: dropped }),
    ]);
    if (!search.summary) throw new Error('KataGo did not answer.');
    const found = fromPhone(search, q);
    found.rootInfo.humanScoreStdev = people.scoreDeviation;
    return { ...found, moveInfos: found.moveInfos.map((m, order) => ({ ...m, order })), humanPolicy: odds(people.policy) };
  }

  async here(q, dropped) {
    const at = position(q);
    if (q.profile) {
      const look = await this.people(at, { profile: q.profile });
      const sign = at.toMove === BLACK ? 1 : -1;
      const winrate = sign === 1 ? look.blackWin : 1 - look.blackWin;
      return {
        rootInfo: { visits: 1, winrate, scoreLead: sign * look.blackLead, humanWinrate: winrate },
        moveInfos: [], policy: odds(look.policy), humanPolicy: odds(look.policy),
      };
    }
    const only = q.only && new Set(q.only);
    const wanted = only ? (p) => only.has(p) : q.without === undefined ? null : (p) => p !== q.without;
    const search = new Search(at, this.look, { wanted, every: !!only });
    const looks = near(q.visits, this.quick());
    /* each of a few moves is looked at; of half the board those the network likes best, or it would take minutes */
    await search.run(only && only.size <= looks ? Math.max(looks, only.size + 1) : looks, { lanes: this.lanes(), stop: dropped });
    if (!search.summary) throw new Error('KataGo did not answer.');
    return fromPhone(search, q);
  }
}

export { PASS };
