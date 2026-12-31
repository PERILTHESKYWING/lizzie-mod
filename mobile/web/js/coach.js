import { BLACK } from './board.js';
import { words } from './words.js';
import { el } from './ui.js';

/**
 * The AI Coach: the human-like opponent with its levels, styles and comments. The game's moves and
 * ratings are made by the desktop's code (mobile/logic); this tells it what happens on the board and
 * shows what it says.
 */

/** Levels as they were called before the coach came: the level that plays like a player of the rank. */
export function levelOf({ level, rank }, { levels, usual }) {
  if (level) return level;
  const same = levels.filter((l) => l.profile === `rank_${rank}`);
  /* the weakest level is as weak as the coach goes */
  return same.length ? same[0].id : /k$/.test(rank || '') ? levels[0].id : usual;
}

export class Coach {
  /**
   * @param code the desktop's code, see logic.js
   * @param node where the game stands
   * @param options {colour: the AI's, bot: {level, style, mode, ghost, strength: the ghost's}, handicap, komi, from: how many moves there were before}
   * @param kept what keep() gave when the game was put away
   */
  constructor(code, node, { bot, colour, handicap = 0, komi = 7.5, from = 0 }, { kept = null, onChange = () => {} } = {}) {
    this.code = code;
    this.mode = bot.mode;
    code.coachBegin({ changed: onChange }, node, JSON.stringify({
      black: colour !== BLACK, level: bot.level, style: bot.style, ghost: bot.ghost || '', strength: bot.strength, mode: bot.mode, handicap, komi, from,
    }), kept);
  }

  turn(node) {
    this.code.coachTurn(node);
  }

  /** The game goes on with another komi or by other rules: positions looked at before no longer count. */
  rules(komi) {
    this.code.coachRules(komi);
  }

  played(node) {
    this.code.coachPlayed(node);
  }

  /** The AI's move: {point, resign, pause}. */
  reply(node) {
    return new Promise((yes, no) => {
      this.code.coachReply(node, (said, problem) => (said === null ? no(new Error(problem || words('CoachPanel.status.aiFailed'))) : yes(JSON.parse(said))));
    });
  }

  /** "blunder", or "" for every other move of yours; comes once it is rated. */
  judged() {
    return new Promise((yes) => {
      this.code.coachJudged(yes);
    });
  }

  hold() {
    this.code.coachHold();
  }

  goOn() {
    this.code.coachGoOn();
  }

  takenBack(node) {
    this.code.coachTakenBack(node);
  }

  hint() {
    this.code.coachHint();
  }

  closeHint() {
    this.code.coachCloseHint();
  }

  showBest() {
    this.code.coachShowBest();
  }

  count(node) {
    this.code.coachCount(node);
  }

  /** @param result as in a record: B+3.5, W+R, 0 */
  over(result) {
    const m = /^([BW])\+(.*)$/i.exec(result);
    this.code.coachOver(m ? (/b/i.test(m[1]) ? 1 : 2) : result === '0' ? 0 : -1, m && Number(m[2]) > 0 ? Number(m[2]) : -1);
  }

  leave() {
    this.code.coachLeave();
  }

  keep() {
    return this.code.coachKeep();
  }

  get state() {
    return JSON.parse(this.code.coachState());
  }

  paint(goban) {
    this.code.coachPaint(goban.ctx, goban.x(0), goban.y(0), goban.square);
  }
}

/** "HumanSL 3d", or "3d+" for the stronger half of a rank. */
export const nameOf = ({ kataGo }) => `HumanSL ${kataGo.replace(/(strong )?(\d+) (k|d).*/i, (_, strong, n, k) => n + k + (strong ? '+' : ''))}`;

const tallies = (list) => el('p', { className: 'tallies' }, list.filter((t) => t.count).map((t) => el('span', { className: t.verdict },
  el('b', {}, String(t.count)), ` ${t.label}`)));

/** What the coach says, in the place of the graph while a game with live feedback runs. */
export class CoachStrip {
  /** @param act {RETRY, SHOW_BEST, CONTINUE, MORE_HINT, CLOSE_HINT, again}: what the buttons do */
  constructor(box, act) {
    Object.assign(this, { box, act, key: null });
  }

  /** @param loading what the app is waiting for, @param trouble why the AI did not move */
  show(state, { loading = null, trouble = null } = {}) {
    const key = JSON.stringify([state, loading, trouble]);
    /* a button that is pressed must stay the same button until the finger leaves it */
    if (key === this.key) return;
    this.key = key;
    this.box.className = state.prompt ? 'asks' : '';
    this.box.replaceChildren(...(trouble ? this.trouble(trouble) : state.prompt ? this.prompt(state.prompt) : this.move(state, loading)));
  }

  trouble(text) {
    return [el('p', { className: 'why' }, text), el('div', {}, this.button({ action: 'again', label: 'Try again' }, true))];
  }

  prompt(p) {
    /* the AI's move is said in a sentence of its own, for which the numbers make room */
    const told = p.verdict && !p.choices.some((c) => c.action === 'SHOW_BEST');
    return [
      el('p', { className: 'top' }, el('b', { className: p.verdict || 'hint' }, p.tag), el('span', {}, p.title)),
      p.headline && !told ? el('p', { className: 'change' }, [p.headline, p.detail].filter(Boolean).join(' · ')) : null,
      p.body ? el('p', { className: 'why' }, p.body) : null,
      el('div', {}, p.choices.map((c, i) => this.button(c, i === 0))),
    ].filter(Boolean);
  }

  button({ action, label }, main) {
    return el('button', { type: 'button', className: main ? 'main' : '', onclick: () => this.act[action]() }, label);
  }

  move({ move, status, tallies: counts }, loading) {
    const now = el('em', {}, loading || status);
    if (!move) return [el('p', { className: 'top' }, now), el('p', { className: 'why' }, words('HumanSlTraining.mode.feedback.desc'))];
    return [
      el('p', { className: 'top' }, move.verdict ? el('b', { className: move.verdict }, move.label) : null, el('span', {}, move.move), now),
      move.change ? el('p', { className: 'change' }, move.change) : null,
      move.why ? el('p', { className: 'why' }, move.why) : null,
      tallies(counts),
    ].filter(Boolean);
  }
}

/** How a game with the coach went, for the dialog at its end; `go` gets the number of a move. */
export function report({ summary, tallies: counts, rows = [] }, result, go) {
  return [
    el('p', { className: 'won' }, el('b', {}, summary.headline), ` ${result}`),
    el('p', {}, summary.stats),
    counts ? tallies(counts) : null,
    rows.length ? el('p', { className: 'look' }, words('CoachPanel.keyMoves')) : null,
    rows.length ? el('div', { className: 'mistakes' }, rows.map((r) => el('button', { type: 'button', onclick: () => go(r.number) },
      el('span', {}, String(r.number)), el('span', {}, r.move), el('b', { className: r.verdict }, r.label), el('span', {}, r.change)))) : null,
  ].filter(Boolean);
}
