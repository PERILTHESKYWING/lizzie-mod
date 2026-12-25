import { BLACK, PASS, WHITE } from './board.js';
import { Analysis, write } from './analysis.js';
import * as dialogs from './dialogs.js';
import { human, kata } from './engine.js';
import * as fox from './fox.js';
import { Goban } from './goban.js';
import { Graph, SHORTEST } from './graph.js';
import { install, installed } from './install.js';
import { Kifu } from './kifu.js';
import { Match, inWords, score } from './match.js';
import { Outbox } from './outbox.js';
import { pairing, standing as pcStanding } from './pair.js';
import { MoveTable, ProblemList, paintInfo, standing } from './panels.js';
import { Pc, understand } from './pc.js';
import { set, settings } from './settings.js';
import * as sgf from './sgf.js';
import * as sound from './sound.js';
import * as store from './store.js';
import { THEMES, load as loadTheme } from './themes.js';
import { Tree } from './tree.js';
import { ask, choose, closeMenu, dropMenu, el, note, say } from './ui.js';
import { Updates } from './update.js';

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

const goban = new Goban($('goban'), { onTap: tap, canAim });
const graph = new Graph($('graph'), { onGo: (node) => go(node, true) });
const tree = new Tree($('tree'), { onGo: (node) => go(node) });
const table = new MoveTable($('moves'), { onPick: show });
const problems = new ProblemList($('problems'), { onGo: (node) => go(node), onAnalyse: () => autoAnalysis() });
/** Lizzie on your computer, once it is paired. */
let there = false;
const pc = new Pc({ onChange: () => {
  if (pc.linked && !there) {
    outbox.send();
    if (analysis.on) analysis.follow();
  }
  there = pc.linked;
  refresh();
} });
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
  if (!settings.candidates || !current.analysis || (playing() && !analysis.on)) return [];
  return current.analysis.moves;
};

function paint() {
  const { current } = kifu;
  /* first what changes the room for everything else */
  $('app').classList.toggle('tools', settings.tools === true);
  $('app').classList.toggle('auto-tools', settings.tools !== true);
  $('app').classList.toggle('playing', playing());
  $('toolbar').hidden = settings.tools === false && !playing();
  const moves = candidates();
  const own = ended || (territory && current.analysis && current.analysis.ownership);
  goban.show({
    node: current, size: kifu.size, coords: settings.coords, numbers: settings.numbers, moves,
    label: settings.label, next: settings.next && !playing() ? current.main && current.main.move && current.main : null,
    line: preview && preview.pv.slice(0, preview.length), territory: own || null, ghost,
  });
  paintInfo(kifu, analysis.busy || (match && match.thinking));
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

function paintStatus() {
  const loading = [kata, human].find((e) => e.share !== null);
  const trouble = analysis.error || (match && match.error);
  let left;
  let right = '';
  let stop = false;
  if (loading) left = `Loading ${loading.net.name} ${Math.round(100 * loading.share)}%`;
  else if (trouble) left = trouble;
  else if (analysis.auto) {
    left = analysis.auto.waking ? `${pc.name} is starting KataGo` : analysis.auto.lost ? `Looking for ${pc.name}…` : `Auto analysis ${analysis.auto.done} of ${analysis.auto.total}`;
    stop = true;
  } else if (match && match.thinking) left = `${match.name} is thinking`;
  else [left, right] = playing() && !analysis.on ? ['', ''] : standing(kifu.current);
  if (!left && !right && match && match.over) left = inWords(kifu.info.result);
  $('lead').textContent = left;
  $('last').textContent = right;
  $('halt').hidden = !stop;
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
  const next = kifu.play(point);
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
  try {
    if (analysis.far) write(node, await pc.search(kifu.position(node), 100));
    if (!node.analysis || !node.analysis.ownership) {
      const look = await kata.look(kifu.position(node));
      node.analysis ||= { visits: 1, winrate: 100 * look.blackWin, score: look.blackLead, moves: [] };
      node.analysis.ownership = Array.from(look.ownership);
    }
  } catch (error) {
    analysis.error = error.message;
  }
  refresh();
}

/* ---- playing against the AI ---- */

function begin(bot, colour, over = false) {
  if (match) match.stop();
  match = new Match({ bot, colour }, {
    onMove: (point, node) => {
      const next = kifu.add(node, point);
      if (!next) return null;
      kifu.remember(() => {
        node.next = node.next.filter((n) => n !== next);
        kifu.current = node;
      });
      if (kifu.current === node) {
        kifu.current = next;
        click(next);
      }
      if (next.move.point === PASS) note(`${match.name} passes.`);
      after();
      return next;
    },
    onEnd: finished,
    onState: refresh,
    pc,
  });
  pc.wake();
  match.over = over;
  toolbar();
}

async function finished(what) {
  kifu.info.result = what.result;
  ended = what.owner || null;
  toolbar();
  changed(false);
  if ((await dialogs.matchOver(what.result)) === 'analyse') autoAnalysis();
}

function endMatch() {
  if (!match) return;
  match.stop();
  match = null;
  toolbar();
}

const BOT = (o) => (o.kind === 'human' ? { kind: 'human', rank: o.rank } : { kind: 'katago', visits: o.visits });

async function newGame() {
  const o = await dialogs.newGame();
  if (!o) return;
  await saveNow();
  endMatch();
  const colour = o.colour === 'random' ? (Math.random() < 0.5 ? 'black' : 'white') : o.colour;
  const names = o.kind === 'none' ? {} : { [colour]: 'You', [colour === 'black' ? 'white' : 'black']: o.kind === 'human' ? `HumanSL ${o.rank}` : 'KataGo' };
  const date = new Date();
  const info = { ...names, date: [date.getFullYear(), date.getMonth() + 1, date.getDate()].map((n) => String(n).padStart(2, '0')).join('-') };
  const options = { komi: o.komi, rules: o.rules, info };
  adopt(o.handicap ? Kifu.handicap(o.size, o.handicap, options) : new Kifu({ size: o.size, ...options }));
  if (o.kind === 'none') return;
  analysis.toggle(false);
  territory = false;
  begin(BOT(o), colour === 'black' ? WHITE : BLACK);
  match.turn(kifu);
}

async function continueGame() {
  const o = await dialogs.newGame(true);
  if (!o) return;
  const black = o.colour === 'black' || (o.colour === 'random' && Math.random() < 0.5);
  analysis.toggle(false);
  begin(BOT(o), black ? WHITE : BLACK);
  match.turn(kifu);
  changed(false);
}

async function resign() {
  if (!playing() || !(await ask('Resign', 'Give up this game?', 'Resign'))) return;
  match.end({ result: `${match.colour === BLACK ? 'B' : 'W'}+R` });
}

/** Takes back your last move, and the answer to it. */
function undo() {
  if (match) {
    match.stop();
    if (match.over) {
      match.over = false;
      ended = null;
      kifu.info.result = '';
      toolbar();
    }
  }
  let done = kifu.undo();
  while (done && match && kifu.current.toMove === match.colour && kifu.undo());
  if (!done) note('Nothing to undo.');
  preview = null;
  after();
  /* the bot opened the game, so its move is what was taken back */
  if (playing()) match.turn(kifu);
}

async function countNow() {
  try {
    const { ownership: owner } = analysis.far ? await pc.search(kifu.position(), 200) : await kata.look(kifu.position());
    const what = score(owner, kifu);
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

function openFile() {
  const input = el('input', { type: 'file' });
  input.addEventListener('change', async () => {
    const [file] = input.files;
    if (file) openText(decode(await file.arrayBuffer()));
  });
  input.click();
}

/** Chinese programs still write GB18030. */
function decode(bytes) {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder('gb18030').decode(bytes);
  }
}

async function paste() {
  const text = await dialogs.paste();
  if (!text || !text.trim()) return;
  const link = fox.understand(text);
  if (!link || !link.game) {
    openText(text);
    return;
  }
  try {
    openText(await fox.sgf(link.game));
  } catch (error) {
    say('Fox Kifu', error.message);
  }
}

async function foxKifu() {
  const got = await dialogs.foxGames();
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
  if (game.match) begin(game.match.bot, game.match.colour, game.match.over);
  kept = JSON.stringify(record());
  if (match && !match.over && kifu.current.toMove === match.colour && !kifu.current.main) match.turn(kifu);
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
    at: kifu.way(), match: match && { bot: match.bot, colour: match.colour, over: match.over },
  };
}

/** What was kept last; looking at a game does not make it a newer one. */
let kept = '';

async function saveNow() {
  clearTimeout(saving);
  saving = 0;
  if (kifu.empty) return;
  /* also a game that began with a stone on the empty board comes back at the next start */
  if (settings.game !== id) set({ game: id });
  const game = record();
  const now = JSON.stringify(game);
  if (now === kept) return;
  kept = now;
  try {
    await store.save({ ...game, changed: Date.now() });
    outbox.add(id);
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

async function autoAnalysis() {
  const line = kifu.mainLine();
  if (line.length < 2) {
    note('There are no moves to analyse yet.');
    return;
  }
  const depth = await dialogs.autoAnalysis(line.length, pc.linked ? { name: pc.name, speed: pc.speed } : null, kata.speed, kata.lanes);
  if (!depth || !(await analysis.whole(kifu, depth.near, depth.far))) return;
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
  const other = v.komi !== kifu.komi || /jap/i.test(v.rules) !== kifu.territory;
  if (other && !(await clearing('Komi and rules'))) return;
  Object.assign(kifu.info, v.info);
  delete kifu.info.komi;
  if (other) {
    kifu.komi = v.komi;
    kifu.rules = v.rules;
    analysis.reset(kifu);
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

const POWER = [[1, 'Low', 'Coolest, longest battery.'], [2, 'Normal', 'Two positions at a time.'], [4, 'High', 'Fastest, warms the phone.']];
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
    { label: 'New game…', run: newGame },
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
  Edit: () => [
    { label: 'Undo', run: undo },
    { label: 'Delete move', off: !kifu.current.parent || kifu.current.next.length > 0, run: remove },
    { label: 'Delete branch', off: !kifu.current.parent, run: remove },
    { label: 'Delete all branches except main line', run: () => {
      const n = kifu.prune();
      note(n ? `${n} ${n === 1 ? 'branch' : 'branches'} deleted.` : 'This game has no branches.');
      after();
    } },
    { label: 'Set as main trunk', off: kifu.onMainLine(), run: () => {
      kifu.promote();
      changed();
    } },
  ],
  Settings: () => [
    { label: 'Use my PC…', value: pcStanding(pc), run: () => pairing(pc, outbox) },
    { label: 'Engine power…', value: named(POWER, settings.power), run: async () => {
      if (await setBy('power', 'Engine power', POWER)) kata.power(settings.power);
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
    { label: 'About', run: () => dialogs.about(VERSION) },
  ].filter((i) => i !== undefined),
};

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
  if (after1 > 1 && !(await ask('Delete', `Delete this move and the ${after1 - 1} after it? Undo brings them back.`, 'Delete'))) return;
  preview = null;
  kifu.remove();
  after();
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
    pill('New game', newGame, 'tint'), pill('Fox Kifu', foxKifu, 'tint'), pill('Open', openFile), pill('Paste SGF', paste),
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
$('halt').addEventListener('click', () => analysis.halt());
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
new ResizeObserver(() => refresh()).observe($('app'));
/* iOS zooms the page with two fingers whatever the page says */
document.addEventListener('gesturestart', (e) => e.preventDefault());

kata.onProgress = refresh;
human.onProgress = refresh;
kata.power(settings.power);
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

if ('serviceWorker' in navigator && VERSION !== 'dev') {
  let touched = false;
  document.addEventListener('pointerdown', () => {
    touched = true;
  }, { once: true, capture: true });
  updates = new Updates({
    worker: navigator.serviceWorker, idle: () => !touched,
    reload: () => saveNow().then(() => location.reload()),
    tell: async () => {
      if (await ask('New version', 'A new version of Lizzie is ready. Your game stays as it is.', 'Update', 'Later')) updates.back();
    },
  });
  updates.start('sw.js').catch(() => {});
}

/* for the checks in mobile/test */
window.lizzie = { pc, get kifu() { return kifu; }, get match() { return match; }, analysis, goban, openText, go };
