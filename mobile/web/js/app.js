import { BLACK, PASS, WHITE } from './board.js';
import { Analysis, write } from './analysis.js';
import { Coach, CoachStrip, levelOf, nameOf as opponentName } from './coach.js';
import * as dialogs from './dialogs.js';
import { Chip } from './chip.js';
import { human, kata } from './engine.js';
import * as fox from './fox.js';
import { Goban } from './goban.js';
import { Grill } from './grill.js';
import { Graph, SHORTEST } from './graph.js';
import { install, installed } from './install.js';
import { Kifu, byTerritory } from './kifu.js';
import { Match, inWords, score, takeBack } from './match.js';
import { Outbox } from './outbox.js';
import { pairing, standing as pcStanding } from './pair.js';
import { MoveTable, ProblemList, paintInfo, standing } from './panels.js';
import { Pc, understand } from './pc.js';
import { set, settings } from './settings.js';
import * as sgf from './sgf.js';
import * as sound from './sound.js';
import * as store from './store.js';
import { ProgressView } from './progress.js';
import { Study } from './study.js';
import { THEMES, load as loadTheme } from './themes.js';
import { ToolPlace } from './tool.js';
import { Tree } from './tree.js';
import { solve } from './tsumego.js';
import { ask, choose, closeMenu, dialog, dropMenu, el, note, pick, say } from './ui.js';
import { Updates } from './update.js';
import { words } from './words.js';
import { ITEMS } from '../logic/items.js';
import { WORDS } from '../logic/words.js';

const VERSION = 'dev';
const $ = (id) => document.getElementById(id);
const newId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 6);

/** The game on the screen and how it is shown. */
let kifu = new Kifu();
let id = newId();
let match = null;
/** A candidate's line on the board: {pv, length}. */
let preview = null;
/** A stone waiting for its second tap. */
let ghost = null;
let territory = false;
/** Who owns what at the end of a game played here. */
let ended = null;
/** Goes up when the tree changes shape. */
let version = 0;
/** Set where the app is kept on the phone. */
let updates = null;
/** Where a training tool takes the place of the menus and the graph. */
const place = new ToolPlace({ head: $('tool-head'), panel: $('tool'), app: $('app') });

const goban = new Goban($('goban'), { onTap: tap, canAim });
const graph = new Graph($('graph'), { onGo: (node) => go(node, true) });
const tree = new Tree($('tree'), { onGo: (node) => go(node) });
const table = new MoveTable($('moves'), { onPick: show });
const problems = new ProblemList($('problems'), { onGo: (node) => go(node), onAnalyse: () => autoAnalysis() });
/** Lizzie on your computer, once it is paired. */
let there = false;
let trouble = null;
const pc = new Pc({ onChange: () => {
  if (pc.linked && !there) {
    outbox.send();
    analysis.arrived();
  }
  there = pc.linked;
  /* whoever counts on the computer should know why the phone thinks itself */
  if (pc.trouble && pc.trouble !== trouble) note(`KataGo on ${pc.name} does not start, so the phone analyses: ${pc.trouble}`);
  trouble = pc.trouble;
  refresh();
} });
const strip = new CoachStrip($('coach'), {
  RETRY: () => undo(), SHOW_BEST: () => coaching((c) => c.showBest()), CONTINUE: () => match.goOn(kifu),
  MORE_HINT: hint, CLOSE_HINT: () => coaching((c) => c.closeHint()), again: () => match.turn(kifu, match.at),
});
const outbox = new Outbox({ pc, load: store.load, all: async () => (await store.games()).map((g) => g.id) });
const analysis = new Analysis({
  pc,
  shows: () => ({ kifu, node: kifu.current }),
  onChange: () => {
    refresh();
    saveSoon();
  },
  onState: () => {
    refresh();
    awake();
  },
});

/* ---- showing ---- */

let asked = false;
function refresh() {
  if (asked) return;
  asked = true;
  requestAnimationFrame(() => {
    asked = false;
    paint();
  });
}

/** Candidates stay out of sight while you play, unless you ask for them. */
const playing = () => !!match && !match.over;
const candidates = () => {
  const { current } = kifu;
  if (study.hidden || (place.tool && !place.tool.candidates)) return [];
  if (!settings.candidates || !current.analysis || (playing() && !analysis.on)) return [];
  return current.analysis.moves;
};

/** The coach of the game that is running, when it comments on it. */
const commenting = () => (playing() && match.bot.mode === 'LIVE_FEEDBACK' ? match : null);

function paint() {
  const { current } = kifu;
  const talks = commenting();
  /* first what changes the room for everything else */
  $('app').classList.toggle('tools', settings.tools === true);
  $('app').classList.toggle('auto-tools', settings.tools !== true);
  $('app').classList.toggle('playing', playing());
  $('app').classList.toggle('coached', !!talks);
  $('coach').hidden = !talks;
  $('toolbar').hidden = settings.tools === false && !playing();
  const moves = candidates();
  const own = ended || (territory && current.analysis && current.analysis.ownership);
  goban.show({
    node: current, size: kifu.size, coords: settings.coords, numbers: settings.numbers, moves,
    label: settings.label, over: marks(talks),
    next: settings.next && !playing() && !place.tool ? current.main && current.main.move && current.main : null,
    line: preview && preview.pv.slice(0, preview.length), territory: own || null, ghost,
  });
  if (place.tool) {
    place.show();
    study.seen();
    return;
  }
  study.seen();
  paintInfo(kifu, analysis.busy || (match && match.thinking));
  if (talks) {
    paintCoach(talks);
    return;
  }
  paintStatus();
  for (const b of $('tabs').children) b.classList.toggle('on', b.dataset.tab === settings.tab);
  for (const p of $('panel').children) p.hidden = p.dataset.tab !== settings.tab;
  if (settings.tab === 'graph') {
    const line = kifu.line();
    graph.show(line, current);
    const known = line.filter((n) => n.analysis).length;
    $('draw').hidden = playing() || !!analysis.auto || line.length < 3 || known > line.length / 2;
    /* once the graph has values, the button keeps to the side they are not on */
    $('draw').classList.toggle('aside', known > 0);
    $('draw').classList.toggle('early', line.indexOf(current) > Math.max(SHORTEST, line.length - 1) * 0.45);
  }
  else if (settings.tab === 'tree') tree.show(kifu, version);
  else if (settings.tab === 'moves') table.show(current, moves, preview && preview.pv[0], emptyTable());
  else if (settings.tab === 'problems') problems.show(kifu, !!analysis.auto);
  else if (document.activeElement !== $('comment') || $('comment').node !== current) {
    $('comment').value = current.comment;
    $('comment').node = current;
  }
  paintControl();
}

/** What is drawn over the stones by a training tool or the coach. */
function marks(talks) {
  /* the board is painted a frame later, when the tool may be closed */
  if (place.tool) return place.tool.paint ? (g) => place.tool && place.tool.paint && place.tool.paint(g) : null;
  /* a hint is for the position the game stands at, not for one you look back at */
  return talks && talks.coach && !kifu.current.main ? (g) => talks.coach.paint(g) : null;
}

const loading = () => {
  const net = [kata, human].find((e) => e.share !== null);
  return net && `Loading ${net.net.name} ${Math.round(100 * net.share)}%`;
};

function paintCoach({ coach, error }) {
  if (!coach) {
    strip.show({ status: '' }, { loading: loading() || 'Loading', trouble: error });
    return;
  }
  const { state } = coach;
  strip.show(state, { loading: loading(), trouble: error });
  const button = $('toolbar').querySelector('.hint');
  if (button) button.disabled = !state.hint;
}

function paintControl() {
  const { current } = kifu;
  const button = $('control').querySelector('.analyze');
  button.classList.toggle('on', analysis.on);
  button.setAttribute('aria-pressed', String(analysis.on));
  $('control').querySelector('.delete').disabled = !current.parent;
}

function emptyTable() {
  if (playing() && !analysis.on) return 'Press Analyze to see the moves KataGo likes.';
  if (!settings.candidates) return 'Candidates are switched off in the View menu.';
  if (analysis.on && !kifu.over()) return 'KataGo is looking at this position.';
  return 'Press Analyze to see the moves KataGo likes.';
}

/** Whether the AI did not come to an answer, and waits to be asked again. */
const failed = () => playing() && !!match.error && !analysis.auto;

function paintStatus() {
  const coming = loading();
  const trouble = analysis.error || (match && match.error);
  let left;
  let right = '';
  let stop = false;
  if (coming) left = coming;
  else if (trouble) left = trouble;
  else if (analysis.auto) {
    left = analysis.auto.waking ? `${pc.name} is starting KataGo` : analysis.auto.lost ? `Looking for ${pc.name}…` : `Auto analysis ${analysis.auto.done} of ${analysis.auto.total}${!pc.paired ? '' : analysis.auto.far ? ' on your PC' : ' on the phone'}`;
    stop = true;
  } else if (match && match.thinking) left = `${match.name} is thinking`;
  else [left, right] = playing() && !analysis.on ? ['', ''] : standing(kifu.current);
  if (!left && !right && match && match.over) left = inWords(kifu.info.result);
  $('lead').textContent = left;
  $('last').textContent = right;
  /* a coach that comments has a button of its own for this, see CoachStrip */
  const again = failed();
  $('halt').textContent = again ? 'Try again' : 'Stop';
  $('halt').hidden = !stop && !again;
}

/* ---- moving through the game ---- */

function changed(shape = true) {
  if (shape) version++;
  saveSoon();
  refresh();
}

function go(node, quiet = false) {
  if (!node || node === kifu.current) return;
  const on = node.parent === kifu.current && node.move;
  kifu.current = node;
  preview = null;
  ghost = null;
  ended = null;
  if (on && !quiet) click(node);
  if (territory) ownership();
  analysis.follow();
  saveSoon();
  refresh();
}

const click = (node) => node.move.point !== PASS && sound.play(node.move.captured.length ? 'take' : 'stone');

/** Steps along the line shown; while a variation is on the board it grows and shrinks instead. */
function step(by) {
  if (preview) {
    preview.length = Math.max(1, Math.min(preview.pv.length, preview.length + by));
    refresh();
    return;
  }
  let node = kifu.current;
  for (let i = 0; i < Math.abs(by); i++) {
    const next = by < 0 ? node.parent : node.main;
    if (!next) break;
    node = next;
  }
  go(node, Math.abs(by) > 1);
}

/* ---- the board ---- */

const yours = () => !playing() || kifu.current.toMove !== match.colour;

function canAim(point) {
  if (place.tool) return !!place.tool.canAim && place.tool.canAim(point);
  return !preview && !ended && yours() && kifu.current.board.legal(point, kifu.current.toMove);
}

function show(point) {
  const move = candidates().find((m) => m.point === point);
  if (!move) return;
  ghost = null;
  preview = preview && preview.pv[0] === point ? null : { pv: move.pv, length: move.pv.length };
  refresh();
}

function tap(point, quick) {
  sound.wake();
  if (place.tool) {
    if (settings.twice && ghost !== point) ghost = canAim(point) ? point : null;
    else {
      ghost = null;
      if (place.tool.tap) place.tool.tap(point);
    }
    refresh();
    return;
  }
  if (preview) {
    const first = preview.pv[0];
    preview = null;
    if (point === first) play(point);
    else if (candidates().some((m) => m.point === point)) show(point);
    refresh();
    return;
  }
  if (quick && candidates().some((m) => m.point === point)) {
    show(point);
    return;
  }
  if (settings.twice && ghost !== point) {
    ghost = canAim(point) ? point : null;
    refresh();
    return;
  }
  play(point);
}

function play(point) {
  if (!yours() || (match && match.thinking)) return;
  if (ended) ended = null;
  /* in a game, what is played now is the game, not what was played from here before */
  const next = kifu.play(point, kifu.current, playing() ? match.own : Infinity);
  ghost = null;
  preview = null;
  if (!next) return;
  click(next);
  after(next);
  if (match) match.turn(kifu);
}

/** What follows every new position. */
function after() {
  if (territory) ownership();
  analysis.follow();
  changed();
}

/** Finds out who owns what where the last analysis did not say. */
async function ownership() {
  const node = kifu.current;
  if (node.analysis && node.analysis.ownership) return;
  const { epoch } = analysis;
  try {
    if (analysis.far) {
      const found = await pc.search(kifu.position(node), 100);
      if (epoch !== analysis.epoch) return;
      write(node, found);
    }
    if (!node.analysis || !node.analysis.ownership) {
      const look = await kata.look(kifu.position(node));
      if (epoch !== analysis.epoch) return;
      node.analysis ||= { visits: 1, winrate: 100 * look.blackWin, score: look.blackLead, moves: [] };
      node.analysis.ownership = Array.from(look.ownership);
    }
  } catch (error) {
    analysis.error = error.message;
  }
  refresh();
}

/* ---- training tools ---- */

/** What a training tool may do with the app. */
const desk = {
  place, analysis, pc, refresh, goban, play, hand,
  get kifu() { return kifu; },
  go: (node) => go(node),
  /** Plays a stone that Undo does not know of; the node shown afterwards. */
  put(point) {
    const next = kifu.add(kifu.current, point);
    if (next) {
      version++;
      go(next);
    }
    return kifu.current;
  },
  /** Takes away a stone put there, with everything after it. */
  drop(node) {
    const { parent } = node;
    if (!parent || !parent.next.includes(node)) return;
    if (kifu.path().includes(node)) go(parent);
    parent.next.splice(parent.next.indexOf(node), 1);
    version++;
  },
  /** Whether something else has the board: a game against the AI, or a round of Grill Me. */
  taken: () => playing() || (place.tool instanceof Grill && place.tool.running),
  open: (text) => openText(text),
  /** Shows how this phone connects to the computer. */
  pair: () => pairing(pc, outbox),
  /** Starts Grill Me on these mistakes, see Grill; true when it has the board. */
  grill(mistakes) {
    place.close();
    place.open(new Grill(desk, study.code, mistakes));
    refresh();
    return true;
  },
  /** The New game dialog with the ghost that was just made as the opponent. */
  playGhost() {
    const { ghostLevel: level } = JSON.parse(study.code.coachChoices());
    place.close();
    newGame({ wish: { kind: 'human', style: 'ghost', level } });
  },
  openProgress: () => progress.open(),
  copied,
  /** The game on the board as a record, or "". */
  record: () => (kifu.root.next.length ? sgf.write(kifu) : ''),
  analyse: (visits) => (visits ? analyseAll({ near: visits, far: OF_PC }) : autoAnalysis()),
  noEngine: () => 'KataGo did not answer.',
  closeTool() {
    place.close();
    changed();
  },
};

/** The tools of the desktop's Train menu; their code loads with the first one. */
const study = new Study(desk);
const progress = new ProgressView(desk, study);

/** Neither the tools nor the solver help in a game against the AI. */
function busy() {
  if (playing()) say('Training', 'Finish the game against the AI first.');
  return playing();
}

async function train(tool) {
  if (busy()) return;
  try {
    preview = ghost = ended = null;
    if (tool === 'grill') {
      analysis.halt();
      await study.load();
      place.open(new Grill(desk, study.code));
    } else {
      if (place.tool && place.tool !== study) place.close();
      await study.open(tool);
    }
  } catch (error) {
    note(error.message);
  }
  refresh();
}

/* ---- playing against the AI ---- */

/** Puts the desktop's coach to a game against the human-like opponent. */
async function coached(of) {
  await study.load();
  study.game();
  /* a saved game of the time before the coach has a rank only */
  const choices = JSON.parse(study.code.coachChoices());
  of.bot.level = levelOf(of.bot, choices);
  return new Coach(study.code, kifu.current, {
    bot: of.bot, colour: of.colour, komi: kifu.komi, handicap: kifu.given, from: of.from,
  }, { kept: of.kept, onChange: () => {
    refresh();
    saveSoon();
  } });
}

function begin(bot, colour, { over = false, kept: known = null, from = kifu.current.number, own = from + (kifu.current.main ? 1 : 0) } = {}) {
  if (match) match.stop();
  match = new Match({ bot, colour, kept: known, from, own }, {
    onMove: (point, node) => {
      const next = kifu.play(point, node, match.own);
      if (!next) return null;
      if (kifu.current === next) click(next);
      if (next.move.point === PASS) note(`${match.name} passes.`);
      after();
      return next;
    },
    onEnd: finished,
    onState: refresh,
    coach: coached,
    pc,
  });
  pc.wake();
  match.over = over;
  toolbar();
}

async function finished(what) {
  const { coach } = match;
  /** The step of the game that Undo takes back, when it is not one from after the end. */
  match.last = kifu.undone.at(-1);
  kifu.info.result = what.result;
  ended = what.owner || null;
  toolbar();
  changed(false);
  const next = await dialogs.matchOver(what.result, coach && coach.state);
  if (coach) coach.leave();
  refresh();
  if (next === 'analyse') autoAnalysis();
  else if (next === 'again') start(settings.opponent);
  else if (next && next.go) go(kifu.path().find((n) => n.number === next.go));
}

const coaching = (what) => {
  if (!playing() || !match.coach) return;
  what(match.coach);
  refresh();
};

/** First where to look, then the point; for the position the game stands at. */
function hint() {
  while (kifu.current.main) go(kifu.current.main);
  coaching((c) => c.hint());
}

function endMatch() {
  if (!match) return;
  match.stop();
  match = null;
  toolbar();
}

const LEVELS = 'The human-like opponent could not be loaded. Check your connection.';

/** The dialog of a new game, with the levels and styles of the desktop's coach. */
async function setUp(options) {
  try {
    await study.load();
  } catch {
    note(LEVELS);
    return null;
  }
  return dialogs.newGame(JSON.parse(study.code.coachChoices()), options);
}

function bot(o) {
  if (o.kind !== 'human') return { kind: 'katago', visits: o.visits };
  const { levels, ghost: whose, ghostStrength: strength, ghostLevel } = JSON.parse(study.code.coachChoices());
  const against = { kind: 'human', level: o.level, style: o.style, mode: o.mode, name: opponentName(levels.find((l) => l.id === o.level)) };
  return o.style === 'ghost' ? { ...against, level: ghostLevel, ghost: whose, strength, name: whose ? words('Study.ghost.of', whose) : words('Study.ghost') } : against;
}

async function newGame(options) {
  const o = await setUp(options);
  if (o) await start(o);
}

async function start(o) {
  await saveNow();
  endMatch();
  const colour = o.colour === 'random' ? (Math.random() < 0.5 ? 'black' : 'white') : o.colour;
  const other = o.kind === 'none' ? null : bot(o);
  const names = other ? { [colour]: 'You', [colour === 'black' ? 'white' : 'black']: other.name || 'KataGo' } : {};
  const date = new Date();
  const info = { ...names, date: [date.getFullYear(), date.getMonth() + 1, date.getDate()].map((n) => String(n).padStart(2, '0')).join('-') };
  const options = { komi: o.komi, rules: o.rules, info };
  adopt(o.handicap ? Kifu.handicap(o.size, o.handicap, options) : new Kifu({ size: o.size, ...options }));
  if (other) playAgainst(other, colour === 'black');
}

/** Starts the game against a bot on the position that is shown. */
function playAgainst(other, black) {
  territory = false;
  begin(other, black ? WHITE : BLACK);
  analysis.toggle(other.mode === 'LIVE_ANALYSIS');
  match.turn(kifu);
}

async function continueGame() {
  const o = await setUp({ going: true });
  if (!o) return;
  playAgainst(bot(o), o.colour === 'black' || (o.colour === 'random' && Math.random() < 0.5));
  changed(false);
}

async function resign() {
  const game = match;
  if (!playing() || !(await ask('Resign', 'Give up this game?', 'Resign'))) return;
  /* the AI may have given up first */
  if (!playing() || match !== game) return;
  match.end({ result: `${match.colour === BLACK ? 'B' : 'W'}+R` });
}

/** Takes back your last move, and the answer to it. */
function undo() {
  /* a stone tried out after the end of a game is not a move of it: the game stays over */
  const game = match && match.over && kifu.undone.at(-1) !== match.last ? null : match;
  if (game) {
    match.stop();
    if (match.over) {
      match.over = false;
      ended = null;
      kifu.info.result = '';
      toolbar();
    }
  }
  const done = takeBack(kifu, game);
  if (!done) note('Nothing to undo.');
  preview = ghost = ended = null;
  after();
  if (!playing()) return;
  /* when the bot opened the game, its move may be what was taken back */
  if (done) match.takenBack(kifu);
  else match.turn(kifu);
}

async function countNow() {
  const game = kifu;
  const node = kifu.current;
  try {
    const { ownership: owner } = analysis.far ? await pc.search(game.position(node), 200) : await kata.look(game.position(node));
    /* you may have gone on while it was counted */
    if (node !== kifu.current) return;
    const what = score(owner, game, node);
    ended = what.owner;
    refresh();
    say('Score', inWords(what.result).replace('wins', 'is ahead').replace('The game is a draw.', 'The game is even.'));
  } catch (error) {
    say('Score', error.message);
  }
}

/* ---- games ---- */

/** Puts another record on the screen. */
function adopt(next, as = newId(), node = next.root) {
  /* the study tools go on with the other game */
  if (place.tool !== study) place.close();
  analysis.halt();
  analysis.searches.clear();
  kifu = next;
  id = as;
  kifu.current = node;
  preview = null;
  ghost = null;
  ended = null;
  goban.unzoom();
  set({ game: id });
  analysis.follow();
  toolbar();
  changed();
}

async function openText(text) {
  let next;
  try {
    next = sgf.parse(text);
  } catch (error) {
    say('Open', error.message);
    return false;
  }
  await saveNow();
  endMatch();
  adopt(next);
  if (settings.quick && next.root.main && (pc.linked || (await kata.has()))) analysis.whole(next, 1, 30);
  return true;
}

/** Solves the problem on the board; its main line can become a branch, and the game keeps its own. */
async function solveProblem() {
  if (busy()) return;
  const start = kifu.current;
  const line = await solve(start, kifu.size);
  if (!line) return;
  let node = start;
  for (const point of line) node = (node && kifu.add(node, point)) || null;
  if (kifu.current !== start) return;
  const first = start.next.find((n) => n.move.point === line[0]);
  changed();
  if (first && start.main !== first) go(first);
  note('Press > to play the main line');
}

async function openFile() {
  const [file] = await pick();
  if (file) openText(sgf.decode(await file.arrayBuffer()));
}

/** The record of a game that was copied, also by its link on Fox, or null. */
async function copied(does) {
  const text = await dialogs.paste(does);
  if (!text || !text.trim()) return null;
  const link = fox.understand(text);
  return link && link.game ? fox.sgf(link.game) : text;
}

async function paste() {
  try {
    const text = await copied();
    if (text) openText(text);
  } catch (error) {
    say('Fox Kifu', error.message);
  }
}

async function foxKifu() {
  const got = await dialogs.foxGames(pc);
  if (got) openText(got.sgf);
}

async function openSaved() {
  await saveNow();
  const pick = await dialogs.savedGames(id);
  if (pick && pick.id !== id) openGame(await store.load(pick.id));
}

function openGame(game) {
  if (!game) return;
  endMatch();
  const next = sgf.parse(game.sgf);
  adopt(next, game.id, next.at(game.at));
  if (game.match) begin(game.match.bot, game.match.colour, { from: 0, own: 0, ...game.match });
  kept = JSON.stringify(record());
  stored = id;
  /* also when you were looking back at an earlier move: the game stands at its end */
  if (playing()) {
    analysis.toggle(match.bot.mode === 'LIVE_ANALYSIS');
    match.turn(kifu, kifu.line().pop());
  }
}

const title = () => {
  const { black, white, event } = kifu.info;
  if (black || white) return `${black || 'Black'} – ${white || 'White'}`;
  return event || 'Game without names';
};

let saving = 0;
function saveSoon() {
  /* not put off by the next change: a running analysis changes something all the time */
  saving ||= setTimeout(saveNow, 2500);
}

/** The game as it is kept, without the time. */
function record() {
  const line = kifu.mainLine();
  return {
    id, sgf: sgf.write(kifu), title: title(), moves: line[line.length - 1].number, result: kifu.info.result,
    at: kifu.way(), match: match && { bot: match.bot, colour: match.colour, over: match.over, from: match.from, own: match.own, kept: match.keep() },
  };
}

/** What was kept last; looking at a game does not make it a newer one. */
let kept = '';
/** The game that was kept last or opened from there: when all its stones are taken back, that is kept too. */
let stored = null;

async function saveNow() {
  clearTimeout(saving);
  saving = 0;
  /* what a tool tries out on the board is not part of the game */
  if ((kifu.empty && stored !== id) || (place.tool && place.tool.running)) return;
  /* also a game that began with a stone on the empty board comes back at the next start */
  if (settings.game !== id) set({ game: id });
  const game = record();
  const now = JSON.stringify(game);
  if (now === kept) return;
  kept = now;
  stored = id;
  try {
    /* what the phone did not take is tried again with the next change */
    if (!(await store.save({ ...game, changed: Date.now() })) && kept === now) kept = '';
    outbox.add(game.id);
  } catch {
    kept = '';
    note('This game could not be saved on the phone.');
  }
}

async function copySgf() {
  const text = sgf.write(kifu);
  try {
    await navigator.clipboard.writeText(text);
    note('SGF copied.');
  } catch {
    dialogs.copyBy(text);
  }
}

async function hand(file) {
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try {
      await navigator.share({ files: [file] });
      return;
    } catch (error) {
      if (error.name === 'AbortError') return;
    }
  }
  const url = URL.createObjectURL(file);
  el('a', { href: url, download: file.name }).click();
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}

const fileName = (end) => `${title().replace(/[\\/:*?"<>|]+/g, ' ').trim() || 'game'}.${end}`;

/* ---- analysis ---- */

/** Visits a move for a tool that needs the whole game, when your computer thinks. */
const OF_PC = 200;

async function autoAnalysis() {
  const line = kifu.mainLine();
  if (line.length < 2) {
    note('There are no moves to analyse yet.');
    return;
  }
  const depth = await dialogs.autoAnalysis(line.length, pc.linked ? { name: pc.name, speed: pc.speed } : null, kata);
  if (depth) analyseAll(depth);
}

/** @param near visits a move on the phone; far: on your computer */
async function analyseAll({ near, far }) {
  if (!(await analysis.whole(kifu, near, far))) return;
  note('Auto analysis is done.');
  saveNow();
}

/** The screen stays on while a whole game is analysed, and only then. */
let lock = null;
let locking = false;
async function awake() {
  if (!navigator.wakeLock || locking) return;
  if (analysis.auto && !lock && !document.hidden) {
    locking = true;
    lock = await navigator.wakeLock.request('screen').catch(() => null);
    locking = false;
  }
  /* it may be over before the phone has agreed */
  if (!analysis.auto && lock) {
    lock.release().catch(() => {});
    lock = null;
  }
}

async function clearing(what) {
  const has = [...kifu.all()].some((n) => n.analysis);
  return !has || ask(what, 'The analysis of this game was made for the old setting and will be cleared.', 'Change');
}

async function changeInfo() {
  const v = await dialogs.gameInfo(kifu);
  if (!v) return;
  const { komi, ...names } = v.info;
  Object.assign(kifu.info, names);
  if (v.komi === kifu.komi && byTerritory(v.rules) === kifu.territory) kifu.rules = v.rules;
  else if (await clearing('Komi and rules')) {
    kifu.komi = v.komi;
    kifu.rules = v.rules;
    analysis.reset(kifu);
    coaching((c) => c.rules(kifu.komi));
  }
  changed(false);
  toolbar();
}

/* ---- menus ---- */

async function setBy(key, heading, options) {
  const v = await choose(heading, options, settings[key]);
  if (v === null) return false;
  set({ [key]: v });
  refresh();
  return true;
}

const flip = (key) => () => {
  set({ [key]: !settings[key] });
  refresh();
};

const wear = async (theme) => {
  try {
    goban.dress(await loadTheme(theme));
  } catch (error) {
    if (theme !== 'default') wear('default');
    else note(error.message);
  }
};

const POWER = [[1, 'Low', 'Coolest, longest battery.'], [2, 'Normal', 'Faster, uses more battery.'], [4, 'High', 'Fastest, warms the phone.']];
/** Where the phone's own networks run. */
function onChip() {
  const { speed, why } = kata.chip;
  if (!navigator.gpu) return 'This browser does not let the app use the graphics chip, so the processor does the work.';
  if (why) return `The graphics chip is not used (${why}), so the processor does the work.`;
  if (!speed) return 'The app tries the graphics chip the next time the phone analyses by itself.';
  return `They run on the graphics chip, where KataGo looks at up to ${Math.round(1000 / speed)} positions a second.`;
}
const LIMITS = [[30, '30'], [100, '100'], [300, '300'], [1000, '1000']];
const FAR_LIMITS = [[500, '500'], [2000, '2,000'], [10_000, '10,000'], [50_000, '50,000']];
const LABELS = [['winrate', 'Winrate'], ['score', 'Score'], ['visits', 'Visits']];
const named = (options, v) => (options.find(([k]) => k === v) || ['', ''])[1];

const menus = {
  File: () => [
    { label: 'Open…', run: openFile },
    { label: 'Paste SGF…', run: paste },
    { label: 'Fox Kifu…', run: foxKifu },
    { label: 'Saved games…', run: openSaved },
    null,
    { label: 'Save as…', run: () => hand(new File([sgf.write(kifu)], fileName('sgf'), { type: 'application/x-go-sgf' })) },
    { label: 'Copy SGF', run: copySgf },
    { label: 'Save board picture', run: () => $('goban').toBlob((b) => b && hand(new File([b], fileName('png'), { type: 'image/png' }))) },
  ],
  View: () => [
    { label: 'Coordinates', checked: settings.coords, run: flip('coords') },
    { label: 'Move numbers', checked: settings.numbers, run: flip('numbers') },
    { label: 'Candidates', checked: settings.candidates, run: flip('candidates') },
    { label: 'Next move', checked: settings.next, run: flip('next') },
    { label: 'Territory', checked: territory, run: showTerritory },
    { label: 'Toolbar', checked: !$('toolbar').hidden && $('toolbar').offsetHeight > 0, run: () => {
      set({ tools: !($('toolbar').offsetHeight > 0) });
      refresh();
    } },
    null,
    { label: 'Theme…', value: (THEMES[settings.theme] || THEMES.default).name, run: chooseTheme },
    { label: 'Numbers on candidates…', value: named(LABELS, settings.label), run: () => setBy('label', 'Numbers on candidates', [
      ['winrate', 'Winrate'], ['score', 'Score'], ['visits', 'Visits']].map(([v, l]) => [v, l, v === 'winrate' ? 'All three appear when you zoom in with two fingers.' : null])) },
  ],
  Game: () => [
    { label: 'New game…', run: () => newGame() },
    { label: 'Continue game against AI…', run: continueGame },
    match ? { label: 'End game against AI', run: () => {
      endMatch();
      changed(false);
    } } : undefined,
    null,
    { label: 'Pass', off: !yours(), run: () => play(PASS) },
    { label: 'Undo', run: undo },
    { label: 'Resign', off: !playing(), run: resign },
    { label: 'Score', run: countNow },
    null,
    { label: 'Edit game info…', run: changeInfo },
  ].filter((i) => i !== undefined),
  Analyze: () => [
    { label: 'Analyze', checked: analysis.on, run: () => analysis.toggle() },
    analysis.auto ? { label: 'Stop auto analysis', run: () => analysis.halt() } : { label: 'Auto analysis…', run: autoAnalysis },
    { label: 'Problem moves', run: () => tab('problems') },
    null,
    { label: 'Komi and rules…', value: `${kifu.komi} ${kifu.territory ? 'Japanese' : 'Chinese'}`, run: changeInfo },
    { label: 'Clear analysis', run: async () => {
      if (!(await ask('Clear analysis', 'Remove all winrates and candidates from this game?', 'Clear'))) return;
      analysis.toggle(false);
      analysis.reset(kifu);
      changed(false);
    } },
  ],
  /* the desktop's own, with what stands elsewhere there */
  Train: () => {
    const item = ([id, key]) => ({ label: WORDS[key], run: () => train(id) });
    const turn = ([id, key]) => ({ label: WORDS[key], checked: study.on(id), run: () => study.open(id).catch((error) => note(error.message)) });
    const [first, fights, ...tools] = ITEMS;
    return [
      [{ label: WORDS[first[1]], run: () => progress.open() }, item(fights)],
      item(['grill', 'GrillMe.button']), ...tools.filter(([, , turns]) => !turns).map(item), item(['strength', 'Strength.title']), null,
      { label: 'Solve tsumego…', run: solveProblem }, null,
      ...tools.filter(([, , turns]) => turns).map(turn),
    ];
  },
  Edit: () => [
    { label: 'Undo', run: undo },
    { label: 'Delete move', off: !kifu.current.parent || kifu.current.next.length > 0, run: remove },
    { label: 'Delete branch', off: !kifu.current.parent, run: remove },
    { label: 'Delete all branches except main line', run: () => {
      preview = ghost = ended = null;
      const n = kifu.prune();
      note(n ? `${n} ${n === 1 ? 'branch' : 'branches'} deleted.` : 'This game has no branches.');
      after();
      /* a game that went on from the middle of a record is a branch of it, and goes on from there again */
      if (playing() && match.at && !kifu.has(match.at)) match.takenBack(kifu);
    } },
    { label: 'Set as main trunk', off: kifu.onMainLine(), run: () => {
      kifu.promote();
      changed();
    } },
  ],
  Settings: () => [
    { label: 'Use my PC…', value: pcStanding(pc), run: () => pairing(pc, outbox) },
    { label: 'Engine power…', value: named(POWER, settings.power), run: async () => {
      if (await setBy('power', 'Engine power', POWER)) [kata, human].forEach((net) => net.power(settings.power));
    } },
    { label: 'Visits per move…', value: String(pc.linked ? settings.farLimit : settings.limit), run: async () => {
      const [key, limits, usual] = pc.linked ? ['farLimit', FAR_LIMITS, 2000] : ['limit', LIMITS, 100];
      if (!(await setBy(key, 'Visits per move', limits.map(([v, l]) => [v, l, v === usual ? 'Analyze stops by itself when it has this many.' : null])))) return;
      analysis.limit = settings.limit;
      analysis.farLimit = settings.farLimit;
      analysis.follow();
    } },
    { label: 'Analyse games when opened', checked: settings.quick, run: flip('quick') },
    { label: 'Tap twice to place a stone', checked: settings.twice, run: flip('twice') },
    { label: 'Play sound', checked: settings.sound, run: flip('sound') },
    null,
    installed() ? undefined : { label: 'Add to home screen…', run: install },
    { label: updates && updates.waiting ? 'Update to the new version' : 'Check for updates', run: checkUpdates },
    { label: 'About', run: () => dialogs.about(VERSION, onChip()) },
  ].filter((i) => i !== undefined),
};

/** The pop-up about a new version; it stays while that is loading. Resolves with whether you took it. */
async function newVersion() {
  const text = el('p', {}, 'There is a new version of Lizzie. Your game stays as it is.');
  const update = async () => {
    text.textContent = 'Loading the new version. It opens by itself.';
    try {
      return await updates.check();
    } catch {
      note('The new version could not be loaded. Check your connection.');
      return false;
    }
  };
  return !!(await dialog('New version', () => text, [['Later', false], ['Update', update, true]]));
}

async function checkUpdates() {
  note('Looking for a new version…');
  try {
    if (!updates || !(await updates.check())) note('This is the newest version.');
  } catch {
    note('No new version could be loaded. Check your connection.');
  }
}

async function remove() {
  const { current } = kifu;
  const after1 = [...count(current)].length;
  const game = kifu;
  if (after1 > 1 && !(await ask('Delete', `Delete this move and the ${after1 - 1} after it? Undo brings them back.`, 'Delete'))) return;
  /* the AI may have played meanwhile */
  if (game !== kifu || !current.parent.next.includes(current)) return;
  preview = ghost = ended = null;
  kifu.remove(current);
  after();
  /* the game goes on from here; a branch you only tried out leaves it alone */
  if (playing() && (!kifu.current.main || (match.at && !kifu.has(match.at)))) match.takenBack(kifu);
}

/** A node and everything after it. */
function* count(node) {
  const stack = [node];
  while (stack.length) {
    const n = stack.pop();
    yield n;
    stack.push(...n.next);
  }
}

async function chooseTheme() {
  const v = await choose('Theme', Object.entries(THEMES).map(([k, t]) => [k, t.name]), settings.theme);
  if (!v) return;
  set({ theme: v });
  wear(v);
}

function showTerritory() {
  territory = !territory;
  ended = null;
  if (territory) ownership();
  refresh();
}

function tab(name) {
  set({ tab: name });
  refresh();
}

/** Lizzie's toolbar. */
function toolbar() {
  const pill = (label, run, look = '') => el('button', { className: `pill ${look}`, onclick: run }, label);
  const pass = pill('Pass', () => play(PASS));
  $('toolbar').replaceChildren(
    ...(playing() ? [pass, pill('Resign', resign, 'stop')] : []),
    ...(commenting() ? [pill('Hint', hint, 'hint')] : []),
    pill('New game', () => newGame(), 'tint'), pill(WORDS['Progress.title'], () => progress.open(), 'tint'), pill('Fox Kifu', foxKifu, 'tint'), pill('Open', openFile), pill('Paste SGF', paste),
    pill('Auto analysis', autoAnalysis, 'tint'), pill('Undo', undo), ...(playing() ? [] : [pass]),
    pill('Territory', showTerritory), pill('Theme', chooseTheme), pill(`Komi ${kifu.komi}`, changeInfo),
  );
}

/* ---- wiring ---- */

$('menubar').append(...Object.entries(menus).map(([name, items]) => {
  const button = el('button', { type: 'button', onclick: () => dropMenu(button, items()) }, name);
  return button;
}));

$('tabs').append(...[['graph', 'Graph'], ['moves', 'Moves'], ['tree', 'Tree'], ['comments', 'Comments'], ['problems', 'Problem moves']]
  .map(([key, label]) => el('button', { type: 'button', role: 'tab', 'data-tab': key, onclick: () => tab(key) }, label)));

/** Holding < or > keeps going. */
function repeating(label, name, by) {
  let timer = 0;
  const stop = () => {
    clearTimeout(timer);
    timer = 0;
  };
  const button = el('button', { type: 'button', 'aria-label': name, className: Math.abs(by) === 1 ? 'near' : Math.abs(by) === 10 ? 'far ten' : 'far' }, label);
  button.addEventListener('pointerdown', (e) => {
    if (e.button) return;
    stop();
    sound.wake();
    step(by);
    let pause = 380;
    const again = () => {
      timer = setTimeout(() => {
        step(by);
        pause = 90;
        again();
      }, pause);
    };
    if (Math.abs(by) === 1) again();
  });
  for (const end of ['pointerup', 'pointercancel', 'pointerleave']) button.addEventListener(end, stop);
  /* a keyboard or a screen reader presses without a finger */
  button.addEventListener('click', (e) => e.detail === 0 && step(by));
  button.addEventListener('contextmenu', (e) => e.preventDefault());
  return button;
}

$('control').append(
  el('button', { type: 'button', className: 'analyze', onclick: () => analysis.toggle() }, 'Analyze'),
  el('button', { type: 'button', className: 'delete', 'aria-label': 'Delete move', onclick: remove }, 'Delete'),
  el('button', { type: 'button', className: 'game', onclick: undo }, 'Undo'),
  repeating('|<', 'First move', -1000), repeating('<<', 'Back ten moves', -10), repeating('<', 'Back', -1),
  repeating('>', 'Forward', 1), repeating('>>', 'Forward ten moves', 10), repeating('>|', 'Last move', 1000),
);

$('draw').addEventListener('click', () => autoAnalysis());
$('halt').addEventListener('click', () => (failed() ? match.turn(kifu, match.at) : analysis.halt()));
$('info').addEventListener('click', changeInfo);
$('comment').addEventListener('input', () => {
  $('comment').node.comment = $('comment').value;
  saveSoon();
});

document.addEventListener('keydown', (e) => {
  if (/^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName) || document.querySelector('dialog[open]')) return;
  const keys = {
    ArrowLeft: () => step(-1), ArrowRight: () => step(1), ArrowUp: () => step(-10), ArrowDown: () => step(10),
    Home: () => step(-1000), End: () => step(1000), ' ': () => analysis.toggle(), Escape: () => {
      closeMenu();
      preview = null;
      refresh();
    },
  };
  if (!keys[e.key] || e.ctrlKey || e.metaKey) return;
  e.preventDefault();
  keys[e.key]();
});

/* nothing runs while the app is not on the screen */
document.addEventListener('visibilitychange', () => {
  kata.hold(document.hidden);
  human.hold(document.hidden);
  pc.hold(document.hidden);
  if (document.hidden) {
    lock = null;
    saveNow().then(() => outbox.send());
  } else {
    awake();
    if (updates) updates.back();
  }
});
window.addEventListener('pagehide', () => saveNow());
/** All the menus are in one row, also on a phone whose letters are wide. */
function fitMenus() {
  const bar = $('menubar');
  bar.style.fontSize = '';
  for (let size = 14.5; size >= 11 && bar.scrollWidth > bar.clientWidth; size -= 0.5) bar.style.fontSize = `${size}px`;
}
new ResizeObserver(() => {
  fitMenus();
  refresh();
}).observe($('app'));
/* iOS moves the page up for its keyboard, and may leave it there when the keyboard is gone */
const level = () => {
  if (/^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement ? document.activeElement.tagName : '')) return;
  if (window.scrollY || (window.visualViewport && window.visualViewport.offsetTop)) window.scrollTo(0, 0);
};
document.addEventListener('focusout', () => setTimeout(level, 100));
if (window.visualViewport) window.visualViewport.addEventListener('resize', level);
/* iOS zooms the page with two fingers whatever the page says */
document.addEventListener('gesturestart', (e) => e.preventDefault());

kata.onProgress = refresh;
human.onProgress = refresh;
kata.chip = new Chip('kata');
human.chip = new Chip('human');
for (const net of [kata, human]) net.power(settings.power);
analysis.limit = settings.limit;
analysis.farLimit = settings.farLimit;
/* the code on the computer's screen is a link to here */
if (understand(location.hash)) {
  pc.pair(location.hash);
  history.replaceState(null, '', location.pathname + location.search);
  pairing(pc, outbox);
} else pc.call();
toolbar();
wear(settings.theme);
document.fonts.load('600 10px "Open Sans"', '0123').then(refresh, () => {});
store.keep();
if (settings.game) store.load(settings.game).then((game) => game && kifu.empty && openGame(game)).catch(() => {});
refresh();
if (study.awake) study.load().then(refresh, () => {});

if ('serviceWorker' in navigator && VERSION !== 'dev') {
  updates = new Updates({
    worker: navigator.serviceWorker, version: VERSION, tell: newVersion,
    newest: async () => (/VERSION = '([^']+)'/.exec(await (await fetch('sw.js', { cache: 'no-store' })).text()) || [])[1],
    reload: () => saveNow().then(() => location.reload()),
  });
  updates.start('sw.js').catch(() => {});
  /* for an app that stays open in front of you */
  setInterval(() => document.hidden || updates.look(), 15 * 60_000);
  if (settings.version && settings.version !== VERSION) note('Lizzie is updated.');
  set({ version: VERSION });
}

/* for the checks in mobile/test */
window.lizzie = { pc, place, desk, study, progress, train, get kifu() { return kifu; }, get match() { return match; }, analysis, goban, openText, go };
