import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Exchange } from '../web/js/exchange.js';

const storage = (kept = {}) => ({ getItem: (k) => kept[k] ?? null, setItem: (k, v) => { kept[k] = v; } });
const wait = (ms) => new Promise((yes) => setTimeout(yes, ms));

/** The tools' code: the answers given on this phone, and the figures the computer sent last. */
function tools(...answers) {
  const code = {
    answers, packed: null,
    progressAnswers: () => answers.length,
    progressSince: (from) => JSON.stringify(answers.slice(from)),
    progressTakeAnswers: (lines) => {
      for (const line of JSON.parse(lines)) if (!answers.includes(line)) answers.push(line);
    },
    progressDays: () => '["2026-12-25"]',
    progressReady: () => !!code.packed,
    progressTake: (packed) => { code.packed = JSON.parse(packed); },
  };
  return code;
}

/** A computer with answers of its own, which packs its figures whenever something changed. */
function computer(...own) {
  const pc = {
    linked: true, pairing: { fingerprint: 'aa' }, own, asked: [], busy: 0, meanwhile: () => {},
    async ask(question) {
      pc.asked.push(question);
      pc.meanwhile();
      const fresh = own.slice(question.from);
      for (const line of question.answers) if (!own.includes(line)) own.push(line);
      const mark = `m${own.length}`;
      const packed = question.do === 'progress' && question.have !== mark ? { mark, packed: { of: own.length } } : {};
      return { answers: fresh, count: own.length, busy: pc.busy-- > 0, ...packed };
    },
  };
  return pc;
}
const between = (pc, code, options = {}) => new Exchange({ pc, tools: () => code, storage: storage(), look: 1, pause: 1, ...options });

test('training counts on both, and nothing is sent twice', async () => {
  const pc = computer('pc1', 'pc2');
  const code = tools('phone1');
  const exchange = between(pc, code);
  await exchange.run();
  assert.deepEqual(code.answers, ['phone1', 'pc1', 'pc2']);
  assert.deepEqual(pc.own, ['pc1', 'pc2', 'phone1']);
  assert.equal(code.packed.of, 3);
  await exchange.run();
  assert.deepEqual(pc.asked[1].answers, []);
  assert.equal(pc.asked[1].from, 3);
  assert.equal(pc.asked[1].have, 'm3');
});

test('an answer given while the computer thinks goes with the next question', async () => {
  const pc = computer('pc1');
  const code = tools('phone1');
  pc.meanwhile = () => {
    pc.meanwhile = () => {};
    code.answers.push('phone2');
  };
  const exchange = between(pc, code);
  await exchange.run();
  await exchange.run();
  assert.ok(pc.own.includes('phone2'));
  assert.equal(new Set(pc.own).size, pc.own.length);
});

test('it looks again while the computer works, and rests when it is done', async () => {
  const pc = computer();
  pc.busy = 3;
  await between(pc, tools()).run(true);
  assert.deepEqual(pc.asked.map((q) => q.update), [true, false, false, false]);
  await wait(10);
  assert.equal(pc.asked.length, 4);
});

test('closing Progress ends the looking', async () => {
  const pc = computer();
  pc.busy = 1000;
  const exchange = between(pc, tools());
  pc.meanwhile = () => pc.asked.length === 3 && exchange.stop();
  await exchange.run();
  assert.equal(pc.asked.length, 3);
});

test('training with Progress closed reaches the computer in one go', async () => {
  const pc = computer();
  const code = tools('phone1');
  const exchange = between(pc, code, { pause: 5 });
  exchange.soon();
  code.answers.push('phone2');
  exchange.soon();
  await wait(40);
  assert.deepEqual(pc.asked.map((q) => [q.do, q.answers]), [['answers', ['phone1', 'phone2']]]);
  assert.equal(code.packed, null);
});

test('without the computer nothing is asked, and nothing is lost', async () => {
  const pc = computer();
  const code = tools('phone1');
  const exchange = between(pc, code, { pause: 2 });
  pc.linked = false;
  exchange.soon();
  await wait(15);
  assert.equal(pc.asked.length, 0);
  pc.linked = true;
  await exchange.run();
  assert.deepEqual(pc.own, ['phone1']);
});

test('another computer gets everything from the start', async () => {
  const kept = storage();
  const code = tools('phone1');
  await between(computer('pc1'), code, { storage: kept }).run();
  const other = computer();
  other.pairing = { fingerprint: 'bb' };
  await between(other, code, { storage: kept }).run();
  assert.deepEqual(other.own, ['phone1', 'pc1']);
  assert.equal(other.asked[0].have, '');
});

test('many answers go in several parts', async () => {
  const pc = computer();
  const code = tools(...Array.from({ length: 4500 }, (_, i) => `a${i}`));
  await between(pc, code).run();
  assert.equal(pc.own.length, 4500);
  assert.ok(pc.asked.every((q) => q.answers.length <= 2000));
});
