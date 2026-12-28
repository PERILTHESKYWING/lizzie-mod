/**
 * Uses the app's own screens the way a finger does, with a KataGo that only makes things up: what no test of a single
 * file can see. open.mjs runs it after its own checks; `node play.mjs` runs it alone, `node play.mjs undo` only the ones
 * with that in their name, and SLOW=4 makes the browser four times slower.
 */
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import { launch, server, site } from './site.mjs';
import { TOOLS } from './tools.mjs';

const PHONE = { viewport: { width: 393, height: 760 }, deviceScaleFactor: 2, hasTouch: true, isMobile: true };

/** Goes to the end of engine.js: networks that like eight points in the same order, and take a moment for it; who leads depends on the komi alone. */
const DREAM = `
kata.has = human.has = async () => true;
kata.look = human.look = async (p) => {
  await new Promise((go) => setTimeout(go, 15));
  const n = p.size * p.size;
  const policy = new Float32Array(n + 1);
  for (let i = 0, k = 0; k < 8; i++) {
    const q = (p.moves.length * 37 + 41 + 17 * i) % n;
    if (p.board.legal(q, p.toMove)) policy[q] = 0.5 / 2 ** k++;
  }
  return { policy, blackLead: 8.5 - p.komi, blackWin: 0.6, scoreDeviation: 5, ownership: new Float32Array(n).fill(0.9) };
};
`;

/** The app on a phone, and what a finger can do with it. */
class Phone {
  constructor(page) {
    this.page = page;
    this.broke = [];
    page.on('pageerror', (e) => this.broke.push(e.message));
  }

  async start() {
    await this.page.goto(site);
    await this.page.waitForFunction(() => window.lizzie);
  }

  /** Waits until this holds in the page. */
  until(what, of) {
    return this.page.waitForFunction(what, of, { timeout: 30_000 });
  }

  async where(point) {
    return this.page.evaluate((p) => {
      const { goban } = lizzie;
      const box = goban.canvas.getBoundingClientRect();
      return [box.left + goban.x(p) / goban.dpr, box.top + goban.y(p) / goban.dpr];
    }, point);
  }

  async tap(point) {
    await this.page.touchscreen.tap(...await this.where(point));
  }

  press(button) {
    return this.page.tap(button);
  }

  async menu(name, item) {
    await this.press(`#menubar button:text-is("${name}")`);
    await this.page.locator('.menu button', { hasText: item }).first().tap();
    await this.settled();
  }

  /** Presses these buttons of the dialog, one after the other. */
  async pick(...labels) {
    for (const label of labels) await this.page.locator(`dialog button:text-is("${label}")`).last().tap();
  }

  /** The same; the last one closes the dialog. */
  async choose(...labels) {
    await this.pick(...labels);
    await this.until(() => !document.querySelector('dialog'));
    await this.settled();
  }

  /** Taps right after a menu or a dialog closed do not count, see shield in ui.js. */
  settled() {
    return this.until(() => !document.querySelector('.shield'));
  }

  async against(...labels) {
    await this.menu('Game', 'New game');
    await this.choose('KataGo', ...labels, 'Start');
  }

  /** The points of the line up to the position shown. */
  moves() {
    return this.page.evaluate(() => lizzie.kifu.path().filter((n) => n.move).map((n) => n.move.point));
  }

  /** Waits for the AI's answer, so many moves into the game. */
  answered(number) {
    return this.until((n) => lizzie.kifu.current.number === n && !lizzie.match.thinking, number);
  }
}

const CHECKS = {
  ...TOOLS,

  'deleting the last move of the AI lets it play again': async (phone) => {
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.menu('Edit', 'Delete move');
    await phone.answered(2);
    await phone.tap(288);
    await phone.answered(4);
  },

  'undo in a game against the AI, after the app was opened again': async (phone) => {
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.tap(288);
    await phone.answered(4);
    const before = await phone.moves();
    await phone.page.evaluate(() => new Promise((go) => setTimeout(go, 2700)));
    await phone.start();
    await phone.until(() => lizzie.kifu.current.number === 4);
    await phone.press('#control .game');
    assert.deepEqual(await phone.moves(), before.slice(0, 2));
  },

  'the AI answers after the app was opened again, also when you were looking back': async (phone) => {
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    /* the app is closed before the AI comes to an answer */
    await phone.page.evaluate(async () => { (await import('./js/engine.js')).kata.look = () => new Promise(() => {}); });
    await phone.tap(288);
    await phone.press('#control [aria-label=Back]');
    await phone.page.evaluate(() => new Promise((go) => setTimeout(go, 2700)));
    await phone.start();
    await phone.until(() => lizzie.kifu.current.number === 2);
    await phone.until(() => lizzie.kifu.line().length === 5);
    await phone.press('#control [aria-label="Last move"]');
    await phone.answered(4);
  },

  'going back in a game against the AI and playing on from there': async (phone) => {
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.tap(288);
    await phone.answered(4);
    const before = await phone.moves();
    await phone.press('#control [aria-label=Back]');
    await phone.press('#control [aria-label=Back]');
    await phone.tap(300);
    await phone.answered(4);
    const main = () => phone.page.evaluate(() => lizzie.kifu.mainLine().slice(1).map((n) => n.move.point));
    assert.deepEqual(await main(), await phone.moves(), 'the game that went on is the main line');
    assert.equal((await main())[2], 300);
    await phone.press('#control .game');
    assert.deepEqual([await phone.moves(), await main()], [before.slice(0, 2), before]);
  },

  'another komi in the middle of a game with the coach is no mistake of yours': async (phone) => {
    const { page } = phone;
    const said = (text) => phone.until((t) => document.querySelector('#coach').textContent.includes(t), text);
    await phone.menu('Game', 'New game');
    await phone.choose('HumanSL', 'Start');
    await phone.tap(72);
    await phone.answered(2);
    await said('Your turn');
    await page.waitForTimeout(400);
    await phone.menu('Game', 'Edit game info');
    await page.locator('dialog input[type=number]').fill('17.5');
    await phone.choose('Save');
    await phone.tap(288);
    await said('Move 3');
    await phone.until(() => document.querySelector('#coach .top b'));
    assert.equal(await page.locator('#coach .top b').textContent(), 'Good');
  },

  'deleting your move while the AI thinks about it is the end of it': async (phone) => {
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.tap(288);
    await phone.answered(4);
    const before = await phone.moves();
    await phone.press('#control [aria-label=Back]');
    await phone.press('#control [aria-label=Back]');
    /* the AI does not come to an answer this time */
    await phone.page.evaluate(async () => { (await import('./js/engine.js')).kata.look = () => new Promise(() => {}); });
    await phone.tap(300);
    await phone.until(() => lizzie.match.thinking);
    await phone.menu('Edit', 'Delete move');
    assert.equal(await phone.page.evaluate(() => lizzie.match.thinking), false);
    assert.deepEqual(await phone.page.evaluate(() => [...lizzie.kifu.all()].slice(1).map((n) => n.move.point)), before);
  },

  'every menu can be opened and read, upright and turned': async (phone) => {
    const { page } = phone;
    /* letters as wide as they come */
    await page.addStyleTag({ content: 'body { font-family: "DejaVu Sans", Verdana, sans-serif }' });
    for (const [width, height] of [[393, 760], [375, 667], [760, 393], [667, 375]]) {
      await page.setViewportSize({ width, height });
      await page.waitForTimeout(100);
      const where = `at ${width} x ${height}`;
      for (const name of await page.locator('#menubar button').allTextContents()) {
        const button = `#menubar button:text-is("${name}")`;
        await phone.press(button);
        const [right, hidden, broken] = await page.evaluate(() => {
          const menu = document.querySelector('.menu');
          return [Math.max(...[...document.querySelectorAll('#menubar button, .menu')].map((e) => e.getBoundingClientRect().right)),
            menu.scrollHeight - menu.clientHeight,
            /* two lines only where the menu is as wide as the screen */
            [...menu.querySelectorAll('span')].filter((e) => e.offsetHeight > 30 && menu.offsetWidth < innerWidth - 9).map((e) => e.textContent)];
        });
        assert.ok(right < width + 1, `${name} goes over the edge ${where}`);
        assert.deepEqual(broken, [], `lines of ${name} ${where}`);
        if (width === 393) assert.equal(hidden, 0, `the end of ${name} is hidden ${where}`);
        await phone.press(button);
        await phone.settled();
      }
    }
  },

  'a stone on the first line stands off the edge and off the coordinates': async (phone) => {
    for (const size of [9, 13, 19]) {
      await phone.page.evaluate((n) => lizzie.openText(`(;SZ[${n}];B[aa])`), size);
      for (const free of [0.025, 0]) {
        await phone.page.waitForTimeout(60);
        const left = await phone.page.evaluate(() => (lizzie.goban.x(0) - lizzie.goban.radius) / lizzie.goban.side);
        assert.ok(left >= free, `${left} of the board is left beside it on ${size} x ${size}`);
        await phone.menu('View', 'Coordinates');
      }
    }
  },

  'the page stands where it stood when the keyboard is gone': async (phone) => {
    const { page } = phone;
    await phone.press('#tabs [data-tab=comments]');
    await phone.press('#comment');
    /* what an iPhone does when its keyboard comes */
    await page.evaluate(() => {
      document.documentElement.append(Object.assign(document.createElement('p'), { style: 'height: 3000px' }));
      window.scrollTo(0, 200);
    });
    await page.waitForTimeout(250);
    assert.equal(await page.evaluate(() => window.scrollY), 200, 'nothing moves while you write');
    await page.evaluate(() => document.activeElement.blur());
    await phone.until(() => window.scrollY === 0);
  },

  'the buttons at the end of a game hold their words': async (phone) => {
    const { page } = phone;
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await page.evaluate(() => lizzie.match.end({ result: 'B+R' }));
    for (const width of [393, 375]) {
      await page.setViewportSize({ width, height: 667 });
      const tight = await page.evaluate(() => [...document.querySelectorAll('dialog footer button')].filter((b) => {
        const words = document.createRange();
        words.selectNodeContents(b);
        return b.getBoundingClientRect().right - words.getBoundingClientRect().right < 10;
      }).map((b) => b.textContent));
      assert.deepEqual(tight, [], `at ${width}`);
    }
  },

  'the AI can be asked again when it did not come to a move': async (phone) => {
    const { page } = phone;
    await phone.against();
    await page.evaluate(async () => {
      const { kata } = await import('./js/engine.js');
      const { look } = kata;
      kata.look = async () => {
        kata.look = look;
        throw new Error('no connection');
      };
    });
    await phone.tap(72);
    await phone.until(() => document.querySelector('#lead').textContent === 'no connection');
    await phone.press('#halt:text-is("Try again")');
    await phone.answered(2);
    assert.equal(await page.locator('#halt').isHidden(), true);
  },

  'a game with live analysis still has it after the app was opened again, and other games do not get it': async (phone) => {
    const { page } = phone;
    await phone.menu('Game', 'New game');
    await page.locator('dialog select:has([value=LIVE_ANALYSIS])').selectOption('LIVE_ANALYSIS');
    await phone.choose('HumanSL', 'Start');
    await phone.tap(72);
    await phone.answered(2);
    await phone.until(() => lizzie.kifu.current.analysis);
    await page.evaluate(() => new Promise((go) => setTimeout(go, 2700)));
    await phone.start();
    await phone.until(() => lizzie.kifu.current.number === 2);
    assert.equal(await page.evaluate(() => lizzie.analysis.on), true);
    /* and a game without it that is taken up again */
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await page.evaluate(() => lizzie.openText('(;SZ[19];B[pd])'));
    await page.evaluate(() => lizzie.analysis.toggle(true));
    await phone.menu('File', 'Saved games');
    await page.locator('dialog .list button', { hasText: 'KataGo' }).first().tap();
    await phone.until(() => lizzie.match && lizzie.kifu.current.number === 2);
    assert.equal(await page.evaluate(() => lizzie.analysis.on), false);
  },

  'a stone tried out after the end of a game is taken back, and the game stays over': async (phone) => {
    const state = () => phone.page.evaluate(() => [lizzie.match.over, lizzie.kifu.info.result, lizzie.kifu.mainLine().length, [...lizzie.kifu.all()].length]);
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.tap(288);
    await phone.answered(4);
    await phone.page.evaluate(() => lizzie.match.end({ result: 'W+R' }));
    await phone.choose('Close');
    const over = await state();
    for (const button of ['Back', 'Back', 'Back']) await phone.press(`#control [aria-label=${button}]`);
    await phone.tap(200);
    await phone.until(() => [...lizzie.kifu.all()].length === 6);
    await phone.menu('Edit', 'Undo');
    assert.deepEqual(await state(), over);
    /* the next one is for the game, which goes on then */
    await phone.menu('Edit', 'Undo');
    assert.deepEqual(await state(), [false, '', 3, 3]);
  },

  'the AI plays on when its game was among the branches that were deleted': async (phone) => {
    await phone.page.evaluate(() => lizzie.openText('(;SZ[19];B[pd];W[dd];B[pp];W[dp])'));
    await phone.page.evaluate(() => lizzie.go(lizzie.kifu.root.main.main));
    await phone.menu('Game', 'Continue game');
    await phone.choose('KataGo', 'White', 'Start');
    await phone.answered(3);
    await phone.tap(200);
    await phone.answered(5);
    await phone.menu('Edit', 'Delete all branches');
    await phone.answered(3);
    assert.equal(await phone.page.evaluate(() => lizzie.kifu.current.toMove), 2);
  },

  'the coach speaks only of the moves of its own game': async (phone) => {
    const { page } = phone;
    await page.evaluate(() => lizzie.openText('(;SZ[19];B[pd];W[dd];B[pp];W[dp])'));
    await page.evaluate(() => lizzie.go(lizzie.kifu.root.main.main.main));
    await phone.menu('Game', 'Continue game');
    await phone.choose('HumanSL', 'White', 'Start');
    await phone.until(() => /Your turn/.test(document.querySelector('#coach').textContent));
    assert.doesNotMatch(await page.locator('#coach').textContent(), /Move 2/);
    await phone.tap(200);
    await phone.until(() => /Move 4/.test(document.querySelector('#coach').textContent) && lizzie.kifu.current.number === 5);
    await page.evaluate(() => lizzie.match.end({ result: 'B+R' }));
    assert.match(await page.locator('dialog .body').textContent(), /Moves: 2\b/);
  },

  'what Grill Me says of an answer fits between the board and the buttons': async (phone) => {
    const { page } = phone;
    /* a card that slides in is lower for a moment */
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.evaluate(async () => {
      await lizzie.openText('(;SZ[19];B[pd];W[dd];B[pp];W[dp];B[jj];W[qj])');
      await lizzie.study.load();
      lizzie.desk.grill(JSON.stringify([{ number: 5, black: true, move: 'K10', winrate: 20, points: 8 }]));
    });
    await phone.tap(65);
    await phone.until(() => document.querySelectorAll('.verdict .rows b').length === 6);
    for (const [width, height] of [[393, 760], [430, 739], [375, 667], [375, 553], [760, 393], [667, 375]]) {
      await page.setViewportSize({ width, height });
      const [hidden, head] = await page.evaluate(() => {
        const cards = document.querySelector('.cards');
        return [cards.scrollHeight - cards.clientHeight, document.querySelector('#tool-head').offsetHeight];
      });
      assert.ok(hidden <= 0, `${hidden} px of it are hidden at ${width} x ${height}`);
      assert.ok(head < 70, `the head is ${head} px high at ${width} x ${height}`);
    }
  },

  'going on with an opened game leaves its own moves in front': async (phone) => {
    await phone.page.evaluate(() => lizzie.openText('(;SZ[19];B[pd];W[dd];B[pp];W[dp])'));
    await phone.page.evaluate(() => lizzie.go(lizzie.kifu.root.main.main));
    await phone.menu('Game', 'Continue game');
    await phone.choose('KataGo', 'Black', 'Start');
    await phone.tap(200);
    await phone.answered(4);
    assert.deepEqual(await phone.page.evaluate(() => lizzie.kifu.mainLine().slice(1).map((n) => n.move.point)), [72, 60, 300, 288]);
    await phone.press('#control .game');
    assert.deepEqual(await phone.moves(), [72, 60]);
  },

  'a Fox account that is looked up slowly does not get into the list of the next one': async (phone) => {
    const { page } = phone;
    await page.route('https://h5.foxwq.com/**', async (route) => {
      const slow = /dstuid=111/.test(route.request().url());
      if (slow) await new Promise((go) => setTimeout(go, 900));
      const game = { chessid: slow ? '1' : '2', blacknick: slow ? 'slow' : 'quick', whitenick: 'other', blackdan: 18, whitedan: 18, movenum: 9 };
      const chesslist = /dstuid=333/.test(route.request().url()) ? (/lastcode=0/.test(route.request().url()) ? Array(20).fill(game) : []) : [game];
      await route.fulfill({ body: JSON.stringify({ chesslist }), contentType: 'application/json', headers: { 'access-control-allow-origin': '*' } });
    });
    await phone.menu('File', 'Fox Kifu');
    for (const uid of ['111', '222']) {
      await page.locator('dialog input').fill(uid);
      await page.locator('dialog button', { hasText: 'Search' }).tap();
    }
    await page.waitForTimeout(1200);
    assert.deepEqual(await page.locator('dialog .list b').allTextContents(), ['quick 1d – other 1d']);
    assert.equal(await page.evaluate(() => JSON.parse(localStorage.lizzie).fox), '222');
    /* and the end of a list is told */
    await page.locator('dialog input').fill('333');
    await page.locator('dialog button', { hasText: 'Search' }).tap();
    await page.locator('dialog .list .pill').tap();
    await page.locator('dialog .list p', { hasText: 'These are all of them.' }).waitFor({ timeout: 3000 });
  },

  'a file is opened, and the control that picks it stays on the page until then': async (phone) => {
    const { page } = phone;
    const chosen = page.waitForEvent('filechooser');
    await phone.menu('File', 'Open');
    const chooser = await chosen;
    assert.equal(await chooser.element().evaluate((input) => input.isConnected), true);
    await chooser.setFiles({ name: 'a.sgf', mimeType: '', buffer: Buffer.from('(;SZ[9]PB[李];B[ee];W[cc])') });
    await phone.until(() => lizzie.kifu.info.black === '李');
    assert.equal(await page.locator('input[type=file]').count(), 0);
  },

  'when the AI gives up while you are asked whether you do, it has lost': async (phone) => {
    const { page } = phone;
    await phone.against();
    await phone.tap(72);
    await phone.answered(2);
    await phone.menu('Game', 'Resign');
    await page.evaluate(() => lizzie.match.end({ result: 'B+R' }));
    await page.locator('dialog button:text-is("Close")').tap();
    await phone.until(() => document.querySelectorAll('dialog').length === 1);
    await phone.choose('Resign');
    assert.equal(await page.evaluate(() => lizzie.kifu.info.result), 'B+R');
  },

  'a new game without a komi written down gets the usual one': async (phone) => {
    for (const [rules, komi] of [['Japanese', 6.5], ['Chinese', 7.5]]) {
      await phone.menu('Game', 'New game');
      await phone.pick('None', rules);
      await phone.page.locator('dialog input[type=number]').fill('');
      await phone.choose('Start');
      assert.equal(await phone.page.evaluate(() => lizzie.kifu.komi), komi);
    }
  },

  'the second of two quick taps on a button does nothing behind it': async (phone) => {
    await phone.tap(72);
    await phone.tap(288);
    await phone.tap(300);
    await phone.page.evaluate(() => lizzie.go(lizzie.kifu.root.main));
    const twice = async (button) => {
      const box = await button.boundingBox();
      const at = [box.x + box.width / 2, box.y + box.height / 2];
      await phone.page.touchscreen.tap(...at);
      await phone.page.touchscreen.tap(...at);
      await phone.page.waitForTimeout(400);
    };
    await phone.menu('Edit', 'Delete branch');
    assert.deepEqual(await phone.moves(), [72]);
    await phone.page.waitForTimeout(400);
    await twice(phone.page.locator('dialog button:text-is("Delete")'));
    assert.deepEqual(await phone.page.evaluate(() => [...lizzie.kifu.all()].length), 1, 'the board under the button is empty');
    await phone.press('#menubar button:text-is("Game")');
    await twice(phone.page.locator('.menu button', { hasText: 'Pass' }));
    assert.deepEqual(await phone.moves(), [-1]);
  },

  'the rows of the table can be pressed while it analyses': async (phone) => {
    await phone.page.evaluate(() => { lizzie.analysis.limit = 1e6; });
    await phone.press('#tabs [data-tab=moves]');
    await phone.press('#control .analyze');
    await phone.until(() => document.querySelectorAll('#moves tbody tr').length > 2);
    const { mouse } = phone.page;
    const { x, y } = await phone.page.evaluate(() => document.querySelectorAll('#moves tbody tr')[1].getBoundingClientRect());
    await mouse.move(x + 60, y + 10);
    await mouse.down();
    await phone.page.waitForTimeout(700);
    await mouse.up();
    await phone.until(() => document.querySelector('#moves .picked'));
  },
};

/** Resolves with how many of the checks failed. */
export async function play(browser, only = '') {
  let failed = 0;
  let done = 0;
  for (const [name, check] of Object.entries(CHECKS)) {
    if (!name.includes(only)) continue;
    const context = await browser.newContext(PHONE);
    await context.addInitScript(() => { localStorage.lizzie ||= JSON.stringify({ quick: false }); });
    await context.route('**/js/engine.js', async (route) => {
      const response = await route.fetch();
      await route.fulfill({ response, body: await response.text() + DREAM });
    });
    const phone = new Phone(await context.newPage());
    try {
      if (process.env.SLOW) await (await context.newCDPSession(phone.page)).send('Emulation.setCPUThrottlingRate', { rate: Number(process.env.SLOW) });
      await phone.start();
      await check(phone);
      assert.deepEqual(phone.broke, []);
    } catch (e) {
      failed++;
      console.log(`${name}:\n  ${e.message.split('\n').slice(0, 8).join('\n  ')}`);
      console.log(`  on the screen: ${await phone.page.evaluate(() => document.body.innerText.replace(/\s+/g, ' ').slice(0, 600)).catch((gone) => gone.message)}`);
    }
    done++;
    await context.close();
  }
  console.log(failed ? `${failed} of ${done} uses of the app went wrong.` : `All ${done} uses of the app went well.`);
  return failed;
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const browser = await launch();
  const failed = await play(browser, process.argv[2]);
  await browser.close();
  server.close();
  process.exit(failed ? 1 : 0);
}
