import { Asker, NO_HUMAN } from './ask.js';
import { BLACK, WHITE } from './board.js';
import { human } from './engine.js';
import * as fox from './fox.js';
import { ITEMS } from '../logic/items.js';
import { WORDS } from '../logic/words.js';
import { files, logic } from './logic.js';
import { Bosses } from './bosses.js';
import { Practice } from './practice.js';
import * as sgf from './sgf.js';
import { play } from './sound.js';
import * as store from './store.js';
import { round } from './tool.js';
import { dialog, el, note } from './ui.js';

/**
 * The desktop's Train menu. Its tools are the desktop's own (mobile/logic) and draw themselves into
 * the panel below the board; this is their window: the board, the engine and the place they get.
 */

/** The width of the tools' column on the desktop; here it is as wide as the phone. */
const COLUMN = 340;
export const LARGEST = 1.25;
/** The room above the first line, see .column. */
const TOP = 12;
/** The folder of the tools' files, and how often it is looked at while a tool is open. */
const FOLDER = '/study';
const ANSWERS = `${FOLDER}/answers.jsonl`;
const KEEP = 5000;
/** Tries to read the files at the start, and the time between them: iOS is not always ready for the first one. */
const TRIES = 4;
const PAUSE = 250;
/** The switches of the menu that are on. */
const SWITCHES = 'lizzie-switches';

async function kept() {
  for (let i = 1; ; i++) {
    const found = await store.files();
    if (found || i === TRIES || !globalThis.indexedDB) return found;
    await new Promise((go) => setTimeout(go, PAUSE));
  }
}

const switches = () => JSON.parse(localStorage.getItem(SWITCHES) || '[]');
export class Study {
  /** @param desk the board and the analysis of the app, see app.js */
  constructor(desk) {
    this.desk = desk;
    this.look = 'study';
    /** Whether the engine's moves stay out of sight. */
    this.hidden = false;
    this.panel = el('div', { className: 'column' });
    this.over = el('div', { className: 'over' });
    this.asker = new Asker({ pc: desk.pc });
    this.scale = 0;
    this.fitted = '';
    this.code = null;
    this.kept = {};
    this.refused = new Set();
    this.practice = new Practice(desk, this);
    this.bosses = new Bosses(this);
    /** Something was answered in a drill, see Exchange. */
    this.onAnswers = () => {};
  }

  /** The tools' code, from the first use on. */
  load() {
    this.loading ||= this.start().catch((error) => {
      this.loading = null;
      throw error;
    });
    return this.loading;
  }

  async start() {
    const [code, before] = await Promise.all([logic(), kept(), files()]);
    for (const { path, text } of before || []) code.fileWrite(path, text);
    /** Whether the phone's files are here, so they may be written over. */
    this.read = !!before;
    this.kept = JSON.parse(code.files(FOLDER));
    window.lizzieWords = WORDS;
    window.lizzieSays = note;
    window.lizzieShare = (name, bytes) => this.share(new File([bytes.slice()], name, { type: 'image/gif' }));
    document.body.append(this.over);
    this.code = code;
    this.game();
    code.study(this.page(), this.panel, this.over);
    this.size();
    setInterval(() => this.keep(), KEEP);
    document.addEventListener('visibilitychange', () => this.keep());
  }

  /** Holds on to the files that changed: the tools have them only as long as the page is open. */
  async keep() {
    if (!this.read && !(await this.late())) return;
    const now = JSON.parse(this.code.files(FOLDER));
    const before = this.kept;
    this.kept = now;
    if (now[ANSWERS] !== before[ANSWERS]) this.onAnswers();
    const paths = Object.keys(now).filter((path) => before[path] !== now[path] || this.refused.has(path));
    await Promise.all(paths.map(async (path) => {
      const there = await store.keepFile(path, this.code.fileRead(path)).catch(() => null);
      /* what the phone did not take is tried again the next time */
      if (there === null) this.refused.add(path);
      else this.refused.delete(path);
    }));
    for (const path of Object.keys(before)) if (!(path in now)) store.dropFile(path).catch(() => {});
  }

  /** The files could not be read at the start: they come first, and what was done meanwhile after them. */
  async late() {
    const before = await store.files();
    if (this.read || !before) return this.read;
    const { code } = this;
    const now = JSON.parse(code.files(FOLDER));
    for (const { path, text } of before) {
      if (path === ANSWERS) code.progressTakeAnswers(JSON.stringify(text.split('\n').filter(Boolean)));
      else if (!(path in now)) code.fileWrite(path, text);
      else if (path.endsWith('.jsonl')) code.fileWrite(path, `${text.replace(/\n?$/, '\n')}${code.fileRead(path)}`);
    }
    this.read = true;
    /* the answers are written a moment later */
    await new Promise((go) => setTimeout(go, 0));
    return true;
  }

  /** A film that is ready; the phone's share sheet opens only for a finger. */
  share(file) {
    const film = URL.createObjectURL(file);
    dialog(WORDS['Study.reel'], () => el('img', { className: 'film', src: film, alt: '' }), [
      ['Close', null], ['Share', () => this.desk.hand(file), true],
    ]).then(() => URL.revokeObjectURL(film));
  }

  /** Whether a switch of the menu is on, also while the tools are not loaded. */
  on(id) {
    return this.code ? this.code.studyOn(id) : switches().includes(id);
  }

  /** Whether a switch is on, so the tools have to be there from the start. */
  get awake() {
    return switches().length > 0;
  }

  /** Tells the tools how large the board of the game is. */
  game() {
    const { size } = this.desk.kifu;
    if (this.board === size) return;
    this.board = size;
    this.code.studyGame(size);
  }

  page() {
    const { desk } = this;
    const board = {
      root: () => desk.kifu.root,
      current: () => desk.kifu.current,
      show: (node) => desk.go(node),
      play: (point) => desk.put(point),
      remove: (node) => desk.drop(node),
      problems: () => '[]',
      keepAnalysing: () => {},
      analyse: (visits) => desk.analyse(visits),
      analysing: () => !!desk.analysis.auto,
      hide: () => {},
      refresh: () => desk.refresh(),
      relayout: () => {
        /* a card over the board opens a tool, too */
        if (this.code.studyTitle() !== null && desk.place.tool !== this) desk.place.open(this);
        desk.refresh();
      },
      player: (black) => desk.kifu.info[black ? 'black' : 'white'] || '',
    };
    return {
      board: () => board,
      ask: (query, dropped, answer) => this.asker.ask(JSON.parse(query), () => dropped()).then(
        (found) => answer(JSON.stringify(found), null),
        (error) => answer(null, error.message || String(error)),
      ),
      far: () => desk.pc.awake && desk.pc.human,
      question: (node) => JSON.stringify(desk.kifu.question(node)),
      result: () => desk.kifu.info.result || '',
      place: () => JSON.stringify(this.place()),
      room: () => JSON.stringify([innerWidth, innerHeight - this.foot()]),
      stone: (black, size) => desk.goban.stone(black ? BLACK : WHITE, 0, size),
      wood: () => desk.goban.images && desk.goban.images.board,
      hideSuggestions: (hidden) => {
        this.hidden = hidden;
        desk.refresh();
      },
      boardTaken: () => desk.taken(),
      openGame: (record, then) => desk.open(record).then((there) => there && then()),
      grill: (mistakes) => desk.grill(mistakes),
      read: (record) => sgf.parse(record).root,
      playGhost: () => desk.playGhost(),
      openMyGames: () => this.open('study.fox'),
      openPractice: () => this.practice.open(),
      openBosses: () => this.bosses.open(),
      openProgress: () => desk.openProgress(),
      fox: (what, of, after, answer) => fox.forTools(what, of, after, desk.pc).then(
        (found) => answer(found, null),
        (error) => answer(null, error.message || String(error)),
      ),
      sound: (name, make) => play(name, make),
      humanNetwork: (done) => {
        human.start().then(() => done(null, null), (error) => done(null, error.message));
      },
    };
  }

  /** The board on the screen and the first of its lines, in points of the screen. */
  place() {
    const { goban } = this.desk;
    const box = goban.canvas.getBoundingClientRect();
    const { dpr } = goban;
    return [box.left, box.top, box.width, box.height, goban.x(0) / dpr, goban.y(0) / dpr, goban.square / dpr];
  }

  foot() {
    const control = document.getElementById('control');
    return control.offsetHeight ? innerHeight - control.getBoundingClientRect().top : 0;
  }

  /** The tools are as wide as the panel, larger than on the desktop as far as `most` goes. */
  size(most = LARGEST) {
    const width = document.getElementById('tool').clientWidth || innerWidth;
    const scale = Math.max(0.9, Math.min(most, width / COLUMN));
    const sized = `${scale} ${innerWidth} ${innerHeight} ${this.foot()}`;
    if (sized === this.sized) return;
    Object.assign(this, { scale, sized });
    this.code.studySize(scale);
  }

  /** Another part of the app draws with the tools' code at its own size; null gives it back. */
  zoom(scale) {
    this.sized = '';
    if (scale) this.code.studySize(scale);
    else this.size();
  }

  /** The width and the height for a column in its holder, in pixels of the desktop. */
  room(holder) {
    const { clientWidth: width, clientHeight: height } = holder;
    return [Math.floor(width / this.scale), Math.floor((height - TOP) / this.scale) - 1];
  }

  fit() {
    this.size();
    const room = this.room(this.panel.parentElement);
    const fitted = [this.scale, ...room].join();
    if (fitted === this.fitted) return;
    this.fitted = fitted;
    this.code.studyFit(...room);
  }

  /** Opens a tool of the menu, or turns a switch; most tools take the panel, some a place of their own. */
  async open(id) {
    await this.load();
    this.game();
    const before = this.code.studyTitle();
    this.code.studyOpen(id);
    localStorage.setItem(SWITCHES, JSON.stringify(ITEMS.filter(([each, , turns]) => turns && this.code.studyOn(each)).map(([each]) => each)));
    const title = this.code.studyTitle();
    if (title !== null && (title !== before || this.desk.place.tool !== this)) {
      if (this.desk.place.tool !== this) this.desk.place.open(this);
      else if (this.panel.parentElement) this.panel.parentElement.scrollTop = 0;
    }
    this.desk.refresh();
  }

  /** The app has painted: another position may be on the board, or more is known of this one. */
  seen() {
    if (!this.code) return;
    this.game();
    this.code.studyLook();
  }

  /* ---- the place of the tool, see ToolPlace ---- */

  key() {
    return this.code.studyTitle();
  }

  head() {
    return [el('h1', {}, this.code.studyTitle()), round('cross', 'Close', () => this.desk.closeTool())];
  }

  body() {
    return [this.panel];
  }

  live() {
    if (this.code.studyTitle() === null) this.desk.closeTool();
    else {
      /* the film has a board of its own */
      this.desk.place.app.classList.toggle('film', this.code.studyTitle() === WORDS['Study.reel']);
      this.fit();
    }
  }

  paint(goban) {
    this.code.studyPaint(goban.ctx, goban.x(0), goban.y(0), goban.square);
  }

  canAim(point) {
    const { board, toMove } = this.desk.kifu.current;
    return board.legal(point, toMove) || !!board.stones[point];
  }

  tap(point) {
    if (!this.code.studyTap(point)) this.desk.play(point);
  }

  get candidates() {
    return true;
  }

  close() {
    this.desk.place.app.classList.remove('film');
    this.code.studyClose();
  }
}
