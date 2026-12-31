/**
 * Opens everything the phone has of the desktop at the size of a phone: each tool of the Train menu, each drill and
 * each page of Progress. It fails when one breaks, stays empty, or has words that are cut off, lie on others or are
 * too small. So a feature built on the desktop needs no second look on a phone. Then it uses the app's own screens the
 * way a finger does, see play.mjs. It needs a browser and what
 * logic/build.sh makes, and no network of KataGo: open.mjs [folder for the pictures]. Chance is the same every time;
 * CHANCE=7 is another one.
 */
import { execFileSync } from 'node:child_process';
import { mkdirSync, mkdtempSync, readFileSync } from 'node:fs';
import { homedir, tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { answer, record } from './games.mjs';
import { play } from './play.mjs';
import { launch, server, site } from './site.mjs';

const HERE = fileURLToPath(new URL('.', import.meta.url));
const LOGIC = join(HERE, '../../logic');
/** An iPhone SE, the smallest there is, and an iPhone 16. */
const PHONES = { small: [375, 553], phone: [393, 760] };
/** Pixels of the smallest words. */
const SMALLEST = 13;
/** Words may come so close to an edge or to each other by a rounding. */
const SLACK = 2.5;
/** Screens of one page that are looked at after the first. */
const MOST = 6;
const [pictures] = process.argv.slice(2);
if (pictures) mkdirSync(pictures, { recursive: true });

/* ---- what a computer would send for Progress ---- */

/** The library logic/pom.xml names, where Maven keeps it. */
function library(name) {
  const [, version] = new RegExp(`<artifactId>${name}</artifactId>\\s*<version>([^<]+)`).exec(readFileSync(join(LOGIC, 'pom.xml'), 'utf8'));
  return join(homedir(), `.m2/repository/org/json/${name}/${version}/${name}-${version}.jar`);
}

/** Made by the desktop's own code, with the phone's place holders for what that would drag along. */
function packed() {
  const out = mkdtempSync(join(tmpdir(), 'phone-sample-'));
  const json = library('json');
  const main = join(HERE, '../../../src/main');
  execFileSync('javac', ['-nowarn', '-proc:none', '-encoding', 'UTF-8', '-cp', json, '-sourcepath', [join(LOGIC, 'src'), join(main, 'java')].join(':'), '-d', out,
    join(HERE, '../../../src/test/java/featurecat/lizzie/progress/Games.java'), join(HERE, 'Sample.java'), join(HERE, 'SampleGames.java')], { stdio: ['ignore', 'ignore', 'inherit'] });
  return ['progress.Sample', 'gui.SampleGames'].map((name) => execFileSync('java', ['-Dstdout.encoding=UTF-8', '-cp', [out, json, join(main, 'resources')].join(':'), `featurecat.lizzie.${name}`], { encoding: 'utf8', maxBuffer: 1e8, stdio: ['ignore', 'pipe', 'inherit'] }));
}

/* ---- the app ---- */

/** In the page: numbers that only look like chance, or a drill would fit on one day and not on the next. */
function chance(seed) {
  let now = seed;
  Math.random = () => {
    now = (now + 0x6d2b79f5) | 0;
    let t = Math.imul(now ^ (now >>> 15), 1 | now);
    t ^= t + Math.imul(t ^ (t >>> 7), 61 | t);
    return ((t ^ (t >>> 14)) >>> 0) / 2 ** 32;
  };
}

/** In the page: notes all words that are painted, with their place on their canvas. */
function listen() {
  const proto = CanvasRenderingContext2D.prototype;
  const { fillText, clearRect } = proto;
  proto.fillText = function said(text, x, y, ...rest) {
    if (String(text).trim() && this.globalAlpha > 0.2) {
      const m = this.getTransform();
      const across = this.measureText(text);
      const [a, b] = [[x - across.actualBoundingBoxLeft, y - across.actualBoundingBoxAscent], [x + across.actualBoundingBoxRight, y + across.actualBoundingBoxDescent]]
        .map(([px, py]) => m.transformPoint({ x: px, y: py }));
      /* a long page is a row of canvases, and each is painted with all of it: words above and below are on another one */
      const here = b.y >= 0 && a.y <= this.canvas.height;
      /* words that are turned have a place of their own */
      if (here && Math.abs(m.b) < 1e-6) {
        (this.canvas.said ||= []).push({
          text: String(text), left: a.x, top: a.y, right: b.x, bottom: b.y, size: parseFloat(/([\d.]+)px/.exec(this.font)[1]) * m.d,
        });
      }
    }
    return fillText.call(this, text, x, y, ...rest);
  };
  proto.clearRect = function cleared(x, y, w, h) {
    const m = this.getTransform();
    const [a, b] = [m.transformPoint({ x, y }), m.transformPoint({ x: x + w, y: y + h })];
    this.canvas.said = (this.canvas.said || []).filter((t) => t.right < a.x || t.left > b.x || t.bottom < a.y || t.top > b.y);
    return clearRect.call(this, x, y, w, h);
  };
  const across = Object.getOwnPropertyDescriptor(HTMLCanvasElement.prototype, 'width');
  Object.defineProperty(HTMLCanvasElement.prototype, 'width', {
    ...across, set(v) {
      this.said = [];
      across.set.call(this, v);
    },
  });
}

/** In the page: what is wrong with the words below `root`. */
function look([root, smallest, slack]) {
  const wrong = [];
  let words = 0;
  for (const canvas of document.querySelector(root).querySelectorAll('canvas')) {
    const box = canvas.getBoundingClientRect();
    if (!box.width || !box.height) continue;
    const ratio = canvas.width / box.width;
    const all = (canvas.said || []).map((t) => ({ text: t.text, size: t.size / ratio, left: t.left / ratio, right: t.right / ratio, top: t.top / ratio, bottom: t.bottom / ratio }));
    words += all.length;
    for (const t of all) {
      if (t.left < -slack || t.right > box.width + slack) wrong.push(`"${t.text}" is cut off at the side`);
      if (t.size < smallest) wrong.push(`"${t.text}" is ${t.size.toFixed(1)} px high`);
    }
    for (let i = 0; i < all.length; i++) {
      for (let j = i + 1; j < all.length; j++) {
        const [a, b] = [all[i], all[j]];
        /* the same words again are their shadow, or painted anew */
        if (a.text === b.text) continue;
        if (Math.min(a.right, b.right) - Math.max(a.left, b.left) > slack && Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > slack) wrong.push(`"${a.text}" lies on "${b.text}"`);
      }
    }
  }
  const of = document.querySelector(root);
  if (of.scrollWidth > of.clientWidth + 1) wrong.push('it is wider than the phone');
  if (!words && !of.innerText.trim()) wrong.push('it is empty');
  return [...new Set(wrong)];
}

/** In the page: rolls what is below `root` on by most of a screen; false at its end. */
function roll(root) {
  const all = [...document.querySelector(root).querySelectorAll('*')];
  const box = all.find((e) => e.scrollHeight > e.clientHeight + 4 && /auto|scroll/.test(getComputedStyle(e).overflowY));
  if (!box) return false;
  const before = box.scrollTop;
  box.scrollTop += box.clientHeight * 0.8;
  return box.scrollTop > before + 1;
}

const browser = await launch();
const [sample, games] = packed();
let failed = 0;
let opened = 0;

await Promise.all(Object.entries(PHONES).map(async ([phone, [width, height]]) => {
  const context = await browser.newContext({ viewport: { width, height }, deviceScaleFactor: 2, hasTouch: true, isMobile: true });
  await context.addInitScript(chance, Number(process.env.CHANCE) || 1);
  await context.addInitScript(listen);
  await context.addInitScript(() => { localStorage.lizzie ||= JSON.stringify({ quick: false }); });
  let page;
  let said = [];

  /** The app with a game on its board, new after everything that broke, so each has only its own to answer for. */
  const start = async () => {
    if (page) await page.close();
    page = await context.newPage();
    page.on('pageerror', (e) => said.push(e.message));
    page.on('console', (m) => m.type() === 'error' && said.push(m.text()));
    await page.route('**/*.lznet', (route) => route.abort());
    await page.goto(site);
    await page.evaluate(async ([game, code]) => {
      lizzie.study.asker.ask = new Function(`return ${code}`)();
      await lizzie.openText(game);
      lizzie.go(lizzie.kifu.root);
      for (let i = 0; i < 31; i++) lizzie.go(lizzie.kifu.current.next[0]);
    }, [record(), answer.toString()]);
  };

  /** Opens something and looks at it; `root` is where it is on the page. */
  const check = async (name, root, open, of) => {
    said = [];
    let wrong = [];
    try {
      await page.evaluate(open, of);
      await page.waitForTimeout(1200);
      for (let screens = 0; ; screens++) {
        wrong.push(...await page.evaluate(look, [root, SMALLEST, SLACK]));
        if (pictures) await page.screenshot({ path: join(pictures, `${phone} ${name.replace(/[^\w ]/g, '')}${screens ? ` ${screens + 1}` : ''}.png`) });
        /* a list goes on in the same way for many screens */
        if (screens === MOST || !await page.evaluate(roll, root)) break;
        await page.waitForTimeout(150);
      }
    } catch (e) {
      wrong = [e.message.split('\n')[0]];
    }
    wrong = [...new Set([...said, ...wrong])];
    opened++;
    if (!wrong.length) return;
    failed++;
    const more = wrong.length > 8 ? [`and ${wrong.length - 8} more`] : [];
    console.log([`${name} (${width} x ${height}):`, ...wrong.slice(0, 8), ...more].join('\n  '));
    await start();
  };

  await start();
  const { items, drills, places } = await page.evaluate(async (text) => {
    const { ITEMS } = await import('./logic/items.js');
    await lizzie.study.load();
    await lizzie.progress.load();
    const { code } = lizzie.study;
    /* some pages are only there once the computer has sent what they show */
    code.progressTake(text);
    return { items: ITEMS, drills: code.practiceDrills(), places: JSON.parse(code.progressPlaces()) };
  }, sample);
  const tool = (id) => lizzie.train(id);
  for (const [id, , turns] of items) {
    /* these have a place of their own, below */
    if (turns || ['study.progress', 'study.practice', 'study.boss'].includes(id)) continue;
    await check(id, /Critical$/.test(id) ? '.over' : '#tool', tool, id);
  }
  await check('strength', '#tool', tool, 'strength');
  await check('study.practice', '#tool', tool, 'study.practice');
  for (let i = 0; i < drills; i++) {
    await check(`drill ${i + 1}`, '#tool', async (n) => {
      await lizzie.train('study.practice');
      lizzie.study.code.practiceOpen(n);
    }, i);
  }
  await check('study.boss', '#bosses', tool, 'study.boss');
  for (const boss of ['fox', 'tiger', 'monkey', 'tortoise', 'dragon', 'rival']) {
    await check(`boss ${boss}`, '#bosses', async (id) => {
      const { study } = lizzie;
      if (!study.bosses.shown) await lizzie.train('study.boss');
      await study.bosses.ready;
      /* the film first, which is stopped by the way back, then the fight and the mountain again */
      while (study.code.bossesBack());
      study.code.bossesFight(id);
      study.code.bossesBack();
    }, boss);
  }
  await page.evaluate(() => lizzie.study.bosses.close());
  /* what the computer says about the page of games: many of them, then some that have just come */
  const answers = JSON.parse(games);
  for (const [place, said] of places.flatMap(([p]) => (p === 'GAMES' ? answers.map((a) => [p, a]) : [[p, null]]))) {
    await check(`Progress ${place}${said === answers[1] ? ' new' : ''}`, '#progress', async ([to, text, about]) => {
      const { progress, study } = lizzie;
      if (!progress.shown) {
        lizzie.desk.closeTool();
        await progress.load();
        study.code.progressTake(text);
        await progress.open();
      }
      lizzie.desk.pc.ask = async () => (about || Promise.reject(new Error('Your PC is not connected.')));
      study.code.progressGo(to === 'GAMES' ? 'WALL' : to);
      study.code.progressGo(to);
    }, [place, sample, said]);
  }
  await context.close();
}));
console.log(failed ? `${failed} of ${opened} do not fit a phone.` : `All ${opened} open and fit.`);
const broken = await play(browser);
await browser.close();
server.close();
process.exit(failed || broken ? 1 : 0);
