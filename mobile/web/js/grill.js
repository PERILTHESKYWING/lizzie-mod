import { badge, icon } from './icons.js';
import { problems } from './panels.js';
import { set, settings } from './settings.js';
import { nameOf } from './sgf.js';
import { act, round, stone } from './tool.js';
import { dialog, el } from './ui.js';
import { words } from './words.js';

/**
 * Grill Me: find better moves than the mistakes of the game on the board. The round itself is the
 * desktop's (mobile/logic); this is its board and its panel.
 */

const COLOURS = { perfect: '#7ae0ba', great: '#a6dc7a', good: '#e6d870', better: '#fabc68', miss: '#fa8e76', none: '#a0e0b4', checking: '#b0b8aa' };
const OUTCOMES = { solved: COLOURS.great, solved_on_retry: COLOURS.good, partial: COLOURS.better, missed: COLOURS.miss, skipped: COLOURS.checking, pending: '' };
/** How often a round looks at the search and at its own clock. */
const BEAT = 100;
/** Visits for an answer: {least to judge by, lowest and highest target}; here and on the computer. */
const HERE = [8, 24, 40];
const THERE = [50, 200, 800];
/** Looks a move gets when the whole game is looked at first. */
const FIRST = { near: 1, far: 100 };

const percent = (v) => `${v >= 9.95 ? Math.round(v) : Math.max(0, v).toFixed(1)}%`;
const lost = (v) => (v < 0.05 ? '0%' : `−${percent(v)}`);
const points = (v) => words('GrillMe.pointsShort', (v < 0.05 ? '' : '−') + Math.max(0, v).toFixed(1));

export class Grill {
  /**
   * @param desk the board and the analysis of the app, see app.js
   * @param mistakes to start with these moves at once: [{number, black, move, winrate, points}]
   */
  constructor(desk, code, mistakes = null) {
    this.desk = desk;
    this.code = code;
    this.look = 'grill';
    this.title = words('GrillMe.button');
    this.hidden = false;
    this.hints = false;
    this.before = { on: desk.analysis.on, limit: desk.analysis.limit, far: desk.analysis.farLimit };
    this.analysing = false;
    this.kifu = desk.kifu;
    this.page = {
      root: () => desk.kifu.root,
      current: () => desk.kifu.current,
      show: (node) => desk.go(node),
      play: (point) => desk.put(point),
      remove: (node) => desk.drop(node),
      problems: () => JSON.stringify(problems(desk.kifu.mainLine()).map(({ node, win, points: lead }) => ({
        number: node.number, black: node.move.colour === 1, move: nameOf(node.move.point, desk.kifu.size), winrate: win,
        ...(lead === null ? {} : { points: lead }),
      }))),
      keepAnalysing: () => this.search(),
      analyse: () => desk.analyse(),
      analysing: () => !!desk.analysis.auto,
      hide: (hidden, hints) => {
        this.hidden = hidden;
        this.hints = hints;
      },
      refresh: () => desk.refresh(),
      relayout: () => {},
      player: (black) => desk.kifu.info[black ? 'black' : 'white'] || '',
    };
    code.grillOpen(this.page, desk.kifu.size);
    code.grillHints(settings.grillHints);
    if (mistakes) code.grillStart(mistakes);
    this.read();
    this.follow();
  }

  read() {
    this.state = JSON.parse(this.code.grillState());
    return this.state;
  }

  /* ---- the round ---- */

  /** Whether the board belongs to the round. */
  get running() {
    return this.state.owns;
  }

  do(what) {
    if (!this.running) this.desk.analysis.halt();
    this.code.grillDo(what);
    this.read();
    this.follow();
    this.desk.refresh();
  }

  /** While a round runs its clock ticks; the engine looks at the position in front of the player. */
  follow() {
    const { running } = this;
    if (running && !this.timer) this.timer = setInterval(() => this.tick(), BEAT);
    if (!running && this.timer) {
      clearInterval(this.timer);
      this.timer = 0;
      this.quiet();
    }
    if (running && this.state.phase === 'answering') this.search();
  }

  search() {
    const { analysis } = this.desk;
    [, , analysis.limit] = HERE;
    [, , analysis.farLimit] = THERE;
    if (analysis.on) analysis.follow();
    else analysis.toggle(true);
  }

  quiet() {
    const { analysis } = this.desk;
    analysis.limit = this.before.limit;
    analysis.farLimit = this.before.far;
    analysis.toggle(false);
  }

  tick() {
    const { phase } = this.state;
    this.code.grillDo('tick');
    this.read();
    if (this.state.phase !== phase) this.follow();
    this.desk.place.show();
  }

  tap(point) {
    if (!this.running) return true;
    /* the computer may have come or gone since the last question */
    this.code.grillPace(...(this.desk.analysis.far ? THERE : HERE));
    this.code.grillTap(point);
    this.read();
    this.follow();
    this.desk.refresh();
    return true;
  }

  canAim(point) {
    const { board, toMove } = this.desk.kifu.current;
    return this.state.phase === 'answering' && board.legal(point, toMove);
  }

  /** What the board may show of the analysis. */
  get candidates() {
    return this.running ? this.hidden && this.hints : false;
  }

  close() {
    clearInterval(this.timer);
    this.timer = 0;
    if (this.analysing) this.desk.analysis.halt();
    if (this.state.phase !== 'closed') this.code.grillDo('close');
    this.quiet();
    this.desk.analysis.toggle(this.before.on);
  }

  /** The cross at the top: a round ends with its results, everything else just closes. */
  leave() {
    const { phase, entries } = this.state;
    if (this.running && entries.some((e) => e.outcome !== 'pending')) this.do('finish');
    else if (phase !== 'closed') this.desk.closeTool();
  }

  async analyse() {
    this.analysing = true;
    this.desk.refresh();
    await this.desk.analysis.whole(this.desk.kifu, FIRST.near, FIRST.far);
    this.analysing = false;
    this.desk.refresh();
  }

  async options() {
    await dialog(words('GrillMe.settings'), () => el('label', { className: 'switch' }, el('span', {}, words('GrillMe.settings.hints')), el('input', {
      type: 'checkbox', checked: settings.grillHints, onchange: (e) => {
        set({ grillHints: e.target.checked });
        this.code.grillHints(settings.grillHints);
        this.desk.refresh();
      },
    })), [[words('GrillMe.done'), null, true]]);
  }

  /* ---- the board ---- */

  paint(goban) {
    if (this.running) this.code.grillPaint(goban.ctx, goban.x(0), goban.y(0), goban.square);
  }

  /* ---- the panel ---- */

  key() {
    const { visits, checked, following, ...rest } = this.read();
    return JSON.stringify([rest, this.analysing, this.desk.kifu.info.black, this.desk.kifu.info.white]);
  }

  head() {
    const s = this.state;
    const gear = round('gear', words('GrillMe.settings'), () => this.options());
    if (!s.entries) return [round('cross', words('GrillMe.close'), () => this.leave()), el('h1', {}, this.title), gear];
    return [
      round('cross', words(this.running ? 'GrillMe.end' : 'GrillMe.close'), () => this.leave()),
      this.stats(s.score, this.running ? s.streak : s.bestStreak),
      gear,
      el('div', { className: 'steps' }, s.entries.map((e, i) => el('i', {
        className: this.running && i === s.index ? 'now' : '', style: `background:${OUTCOMES[e.outcome]}`,
      }))),
    ];
  }

  stats(score, streak) {
    const { entries, solved } = this.state;
    const stat = (name, label, value) => el('span', { className: name, 'aria-label': `${words(label)} ${value}` }, icon(name), String(value));
    return el('div', { className: 'stats' }, stat('star', 'GrillMe.score', score), stat('flame', 'GrillMe.streak', streak),
      stat('tick', 'GrillMe.solved', `${solved}/${entries.length}`));
  }

  body() {
    const s = this.state;
    if (s.phase === 'setup') return this.setup();
    if (s.phase === 'summary') return this.summary();
    if (!s.puzzle) return [];
    const cards = [this.prompt()];
    if (s.phase === 'checking') cards.push(this.checking(words('GrillMe.checking')));
    else if (s.phase === 'replying') cards.push(this.checking(words('GrillMe.fight.replying')));
    else if (s.phase === 'no_engine') cards.push(card(this.desk.analysis.error || this.desk.noEngine()));
    else if (s.phase === 'judged') cards.push(this.verdict());
    else if (s.revealed) cards.push(card(words('GrillMe.practice')));
    else if (s.hinted) cards.push(card(words('GrillMe.hintShown')));
    return cards;
  }

  setup() {
    const s = this.state;
    const { info } = this.desk.kifu;
    const count = (n) => (n ? n === 1 ? words('GrillMe.count.one') : words('GrillMe.count', n) : words('GrillMe.count.none'));
    if (this.analysing) {
      return [card(words('GrillMe.analysing')), el('div', { className: 'card' }, el('div', { className: 'bar' }, el('i')))];
    }
    if (!s.both) {
      const known = this.desk.kifu.mainLine().filter((n) => n.analysis).length;
      return known > 2 ? [card(words('GrillMe.noBlunders'))]
        : [card(words('GrillMe.notAnalysed')), act(words('GrillMe.analyse'), () => this.analyse(), { main: true })];
    }
    const choice = (side, stones, name) => el('button', {
      type: 'button', className: 'card choice', disabled: !s[side], onclick: () => this.do(side),
    }, el('span', { className: 'stones' }, stones), el('b', {}, name || words(`GrillMe.side.${side}`)), el('span', {}, count(s[side])));
    return [
      el('h2', { className: 'card' }, words('GrillMe.choose')),
      choice('black', stone(true), info.black), choice('white', stone(false), info.white),
      choice('both', [stone(true), stone(false)]),
    ];
  }

  prompt() {
    const { puzzle: p, inPoints, fightMove, reply } = this.state;
    return el('div', { className: 'card prompt' },
      el('p', {}, stone(p.black), el('b', {}, words(p.black ? 'GrillMe.toPlay.black' : 'GrillMe.toPlay.white')), el('span', {}, words('GrillMe.moveNumber', p.number))),
      fightMove > 1
        ? el('p', {}, el('span', {}, words('GrillMe.aiMove')), stone(!p.black), el('b', {}, reply || ''), el('em', { className: 'fight' }, words('GrillMe.fight.step', fightMove)))
        : el('p', {}, el('span', {}, 'Find better than'), icon('cross'), el('b', {}, p.move), el('em', {}, inPoints ? points(p.points) : lost(p.winrate))));
  }

  checking(label) {
    return el('div', { className: 'card check' }, el('b', {}, label), el('span', { className: 'visits' }), el('div', { className: 'bar' }, el('i')));
  }

  verdict() {
    const s = this.state;
    const g = s.grade;
    const kind = !g ? 'ai' : g.gameMove || g.verdict === 'miss' ? 'cross' : g.verdict === 'perfect' ? 'perfect' : g.verdict === 'better' ? 'tilde' : 'tick';
    const colour = !g ? COLOURS.none : g.gameMove ? COLOURS.miss : COLOURS[g.verdict];
    const title = words(`GrillMe.verdict.${!g ? 'revealed' : g.gameMove ? 'gameMove' : g.verdict}`);
    const scored = s.award && s.award.first;
    return el('div', { className: 'card verdict', style: `--rating:${colour}` },
      el('p', {}, badge(kind, colour), el('b', {}, title),
        scored && s.award.bonus > 0 ? el('span', { className: 'bonus' }, icon('flame'), `+${s.award.bonus}`) : null,
        scored && s.award.total > 0 ? el('em', {}, `+${s.award.total}`) : null),
      el('div', { className: 'rows' }, this.rows().flatMap(([label, mark, move, loss]) => [
        el('span', {}, label), mark, el('b', {}, move), el('b', {}, loss)])));
  }

  /** Your move, the game's move and, when it is shown, the AI's: [label, mark, move, what it lost]. */
  rows() {
    const { grade: g, puzzle: p, inPoints, revealed, best } = this.state;
    const byPoints = g ? g.byPoints : inPoints;
    const top = words('GrillMe.best');
    const rows = [];
    if (g && !g.gameMove) rows.push([words('GrillMe.yourMove'), icon('dot'), g.move, g.playedBest ? top : byPoints ? points(g.points) : lost(g.winrate)]);
    if (p.move) rows.push([words('GrillMe.gameMove'), icon('cross'), p.move, byPoints ? points(p.points) : lost(p.winrate)]);
    if (best && (revealed || (g && g.solved && !g.playedBest))) rows.push([words('GrillMe.aiMove'), icon('ring'), best, top]);
    return rows;
  }

  summary() {
    const s = this.state;
    return [
      el('div', { className: 'result card' },
        el('div', { className: 'earned' }, [0, 1, 2].map((i) => el('i', { className: i < s.stars ? 'stone white' : 'place', style: `animation-delay:${i * 220}ms` }))),
        el('b', {}, words(`GrillMe.summary.title${s.stars}`))),
      el('div', { className: 'tiles' }, s.entries.map((e) => el('div', { className: 'card tile', style: `--rating:${OUTCOMES[e.outcome] || 'var(--track)'}` },
        stone(e.black), String(e.number)))),
    ];
  }

  foot() {
    const s = this.state;
    const b = (key, what, more) => act(words(key), () => this.do(what), more);
    const main = { main: true };
    switch (s.phase) {
      case 'answering':
        return [
          s.hinted || s.revealed ? null : b('GrillMe.hint', 'hint', { off: !s.bestKnown }),
          b('GrillMe.showAnswer', 'reveal', { off: !s.bestKnown }), b('GrillMe.skip', 'skip'),
        ].filter(Boolean);
      case 'checking':
      case 'replying':
        return [b('GrillMe.skip', 'skip')];
      case 'judged':
        if (s.fightGoesOn) return [b('GrillMe.skip', 'skip'), b('GrillMe.fight.continue', 'reply', main)];
        return [
          b('GrillMe.tryAgain', 'retry'), b('GrillMe.followUp', 'follow', { off: !s.followKnown }),
          b(s.index >= s.entries.length - 1 ? 'GrillMe.results' : 'GrillMe.next', 'next', main),
        ];
      case 'no_engine':
        return [b('GrillMe.tryAgain', 'retry'), b('GrillMe.skip', 'skip'), b('GrillMe.checkAgain', 'again', main)];
      case 'summary': {
        const done = act(words('GrillMe.done'), () => this.desk.closeTool(), { main: !s.missed });
        return s.missed ? [done, act(words('GrillMe.retryMissed', s.missed), () => this.do('missed'), main)] : [done];
      }
      default:
        return [];
    }
  }

  /** What moves while a search runs. */
  live(panel) {
    const bar = panel.querySelector('.bar i');
    if (!bar) return;
    const { auto } = this.desk.analysis;
    const part = this.analysing ? (auto && auto.total ? auto.done / auto.total : 0) : this.state.checked;
    bar.style.transform = `scaleX(${Math.max(0.03, part || 0).toFixed(3)})`;
    const count = panel.querySelector('.visits');
    if (count) count.textContent = `${this.state.visits}/${this.state.target}`;
  }
}

const card = (text) => el('p', { className: 'card' }, text);
