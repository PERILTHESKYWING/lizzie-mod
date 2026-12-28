/** What becomes of the training tools after they were opened: more uses of the app for play.mjs. */
import assert from 'node:assert/strict';
import { answer, record } from './games.mjs';

/** In the page: the tools' questions are answered at once, by a KataGo that makes things up. */
const answered = async (phone) => phone.page.evaluate((code) => {
  lizzie.study.asker.ask = new Function(`return ${code}`)();
}, answer.toString());

/** An answer as the drills keep it. */
const given = (at) => `${JSON.stringify({ at: `2026-12-0${at}T10:00:00Z`, kind: 'count', position: `p${at}`, answer: 'B', right: 'B', ok: true, level: 1 })}\n`;

/** In the page: what the phone keeps of a file of the tools. */
const keptFile = async (path) => {
  const { files } = await import('./js/store.js');
  return ((await files()).find((f) => f.path === path) || {}).text;
};

export const TOOLS = {
  'answers of the drills stay when the phone could not read them at the start': async (phone) => {
    const { page } = phone;
    const file = '/study/answers.jsonl';
    await page.evaluate(async ([path, text]) => {
      const { keepFile } = await import('./js/store.js');
      await keepFile(path, text);
    }, [file, given(1)]);
    await page.addInitScript(() => {
      const open = indexedDB.open.bind(indexedDB);
      IDBFactory.prototype.open = (...of) => {
        if (window.ready) return open(...of);
        const ask = {};
        setTimeout(() => ask.onerror(), 0);
        return ask;
      };
    });
    await phone.start();
    await page.evaluate(async (line) => {
      await lizzie.study.load();
      lizzie.study.code.progressTakeAnswers(JSON.stringify([line]));
      await lizzie.study.keep();
      window.ready = true;
      await lizzie.study.keep();
    }, given(2).trim());
    const days = (text) => text.trim().split('\n').map((line) => JSON.parse(line).position).sort();
    assert.deepEqual(days(await page.evaluate(keptFile, file)), ['p1', 'p2']);
    assert.equal(await page.evaluate(() => lizzie.study.code.progressAnswers()), 2);
  },

  'Enter while a Chinese name is being written chooses its letters': async (phone) => {
    const { page } = phone;
    await answered(phone);
    await page.evaluate(() => lizzie.train('study.fox'));
    const input = page.locator('#tool input');
    await input.fill('li');
    for (const how of [{ isComposing: true }, { keyCode: 229 }]) {
      await input.evaluate((field, more) => field.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', ...more })), how);
    }
    await page.waitForTimeout(100);
    assert.equal(await input.count(), 1, 'the name is not finished');
    await input.press('Enter');
    await input.waitFor({ state: 'detached', timeout: 2000 });
  },

  'the solver puts its line beside the moves of the game': async (phone) => {
    const { page } = phone;
    await page.evaluate((text) => lizzie.openText(text), '(;GM[1]SZ[9]AB[ac][bc][cb][db][da]AW[ab][bb][ca];B[ff];W[gg])');
    await phone.menu('Train', 'Solve tsumego');
    await phone.choose('Show main line on the board');
    const [main, now, next] = await page.evaluate(() => [
      lizzie.kifu.mainLine().map((n) => n.move && n.move.point), lizzie.kifu.current.number, Boolean(lizzie.kifu.current.main),
    ]);
    assert.deepEqual(main, [null, 50, 60], 'the game keeps its moves');
    assert.deepEqual([now, next], [1, true], 'the line can be played on');
  },

  'no level is made up for a game with handicap': async (phone) => {
    const { page } = phone;
    await answered(phone);
    const levels = page.locator('#tool [aria-label^="Lin"], #tool [aria-label^="Moonrabbit"]');
    const look = async (text) => {
      await page.evaluate((game) => lizzie.openText(game), text);
      await page.evaluate(() => lizzie.train('strength'));
      await page.waitForTimeout(300);
      return levels.evaluateAll((rows) => rows.filter((row) => row.checkVisibility()).length);
    };
    assert.equal(await look(record()), 2);
    await page.evaluate(() => lizzie.desk.closeTool());
    assert.equal(await look(record().replace('SZ[19]', 'SZ[19]HA[2]AB[jj][aa]')), 0);
    assert.equal(await page.locator('#tool [aria-label*="without handicap"]').count(), 1);
  },

  'words that are taken back leave the screen': async (phone) => {
    const { page } = phone;
    await page.evaluate((text) => lizzie.openText(text), record());
    await page.evaluate(() => lizzie.train('study.reel'));
    await page.tap('#tool [aria-label="Share film"]');
    await page.waitForSelector('dialog .film');
    await phone.choose('Close');
    const said = page.locator('#tool [aria-label="The film is ready."] canvas');
    assert.equal(await said.count(), 1);
    await said.evaluate((canvas) => { window.said = canvas; });
    await page.evaluate(() => lizzie.openText('(;SZ[19];B[pd];W[dd])'));
    await phone.until(() => !said.offsetHeight);
  },

  'a tool that closes just before the board is painted paints no more': async (phone) => {
    await answered(phone);
    await phone.page.evaluate(async () => {
      const frame = () => new Promise((go) => requestAnimationFrame(go));
      await lizzie.study.open('study.reel');
      await frame();
      lizzie.desk.refresh();
      await frame();
      lizzie.desk.closeTool();
      await frame();
      await frame();
    });
  },

  'a hint of the coach without an answer does not wait for ever': async (phone) => {
    const { page } = phone;
    await page.evaluate(async () => {
      const { Coach } = await import('./js/coach.js');
      const { study, kifu } = lizzie;
      await study.load();
      study.game();
      window.asked = 0;
      study.asker.ask = async () => {
        window.asked++;
        throw new Error('KataGo did not answer.');
      };
      const { usual } = JSON.parse(study.code.coachChoices());
      window.coach = new Coach(study.code, kifu.current, { bot: { level: usual, style: 'natural', mode: 'LIVE_FEEDBACK' }, colour: 2 });
      coach.turn(kifu.current);
      coach.hint();
    });
    await phone.until(() => window.asked === 1 && !coach.state.prompt);
    await page.evaluate(() => coach.hint());
    await phone.until(() => window.asked === 2 && !coach.state.prompt);
  },

  'a tool that a card over the board opens is on the screen': async (phone) => {
    const { page } = phone;
    await answered(phone);
    /* the card's button, which knows nothing of the page */
    await page.evaluate(async () => {
      await lizzie.study.load();
      lizzie.study.code.studyOpen('study.fox');
    });
    await page.locator('#tool input').waitFor({ timeout: 2000 });
    await page.evaluate(() => lizzie.study.open('study.reel'));
    await phone.until(() => document.querySelector('#tool-head h1').textContent === 'Highlights');
    await page.evaluate(() => lizzie.desk.closeTool());
    await phone.until(() => document.getElementById('tool').hidden);
  },
};
