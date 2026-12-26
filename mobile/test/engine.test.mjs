import assert from 'node:assert/strict';
import { afterEach, beforeEach, mock, test } from 'node:test';
import { Board } from '../web/js/board.js';
import { Chip } from '../web/js/chip.js';
import { Position } from '../web/js/position.js';

/* what the engine finds in a browser */
globalThis.document = { baseURI: 'https://lizzie.test/' };
const net = new TextEncoder().encode('LZN1');
globalThis.caches = { open: async () => ({ match: async () => new Response(net), put: async () => {} }) };
Object.defineProperty(globalThis, 'navigator', { value: { gpu: {} }, configurable: true });

/** Workers of the test: what each was told, and what it says by itself. */
let workers;
let phone;
globalThis.Worker = class {
  constructor() {
    Object.assign(this, { told: [], ended: false });
    workers.push(this);
  }

  postMessage(data) {
    this.told.push(data);
    const answer = data.net ? phone.starts(data) : phone.looks(data);
    if (answer) queueMicrotask(() => this.ended || this.onmessage({ data: answer }));
  }

  say(data) {
    this.onmessage({ data });
  }

  terminate() {
    this.ended = true;
  }
};
const { Engine } = await import('../web/js/engine.js');

const box = () => {
  const kept = new Map();
  return { getItem: (k) => kept.get(k) || null, setItem: (k, v) => kept.set(k, v) };
};
const values = ({ jobs }) => ({ values: jobs.map((j) => j.options.name) });
const settle = async () => {
  for (let i = 0; i < 30; i++) await Promise.resolve();
};
/** Lets time pass, and what comes of it happen. */
const pass = async (ms) => {
  await settle();
  mock.timers.tick(ms);
  await settle();
};
const at = (size = 9) => new Position(new Board(size));

let engine;
let store;
beforeEach(() => {
  mock.timers.enable({ apis: ['setTimeout'] });
  workers = [];
  phone = { starts: ({ chip }) => ({ ready: chip ? { speed: 20 } : {} }), looks: values };
  store = box();
  engine = new Engine('kata');
  engine.chip = new Chip('kata', { store });
});
afterEach(() => {
  engine.stop();
  mock.timers.reset();
});

/** Starts the engine and waits for it; reading the network file takes real time. */
async function started() {
  await engine.start();
}

test('the graphics chip looks at what was asked at the same time together, one size of board at a time', async () => {
  await started();
  assert.equal(engine.lanes, 8);
  const all = Promise.all([9, 9, 19, 9].map((size, name) => engine.look(at(size), { name })));
  for (let i = 0; i < 4; i++) await pass(100);
  assert.deepEqual(await all, [0, 1, 2, 3]);
  assert.equal(workers.length, 1);
  assert.deepEqual(workers[0].told.slice(1).map((m) => m.jobs.map((j) => j.options.name)), [[0, 1, 3], [2]]);
});

test('a chip that cannot do it leaves the work to as many workers as the engine power says', async () => {
  phone.starts = ({ chip }) => (chip ? { failed: 'its answers are wrong' } : { ready: {} });
  engine.power(2);
  await started();
  assert.deepEqual(workers.map((w) => w.ended), [true, false, false]);
  assert.equal(engine.lanes, 2);
  assert.equal(engine.chip.why, 'its answers are wrong');
  engine.stop();
  await started();
  assert.equal(workers.length, 5, 'and is not asked again');
});

test('when nothing starts, the chip is not to blame', async () => {
  phone.starts = () => ({ failed: 'no connection' });
  await assert.rejects(engine.start(), /no connection/);
  assert.equal(engine.chip.usable, true);
  assert.equal(engine.chip.known.tries, 0);
});

test('a chip that was taken away is asked again, and what was asked is not lost', async () => {
  await started();
  phone.looks = () => ({ error: 'lost' });
  const look = engine.look(at(), { name: 'here' });
  await pass(0);
  phone.looks = values;
  await engine.start();
  await pass(0);
  assert.equal(await look, 'here');
  assert.equal(engine.onChip, true);
});

test('a chip that goes away again and again is given up', async () => {
  await started();
  phone.looks = ({ jobs }) => (engine.onChip ? { error: 'lost' } : { values: jobs.map(() => 'processor') });
  const look = engine.look(at());
  for (let i = 0; i < 4; i++) {
    await pass(0);
    await engine.start();
  }
  await pass(0);
  assert.equal(await look, 'processor');
  assert.equal(engine.chip.why, 'lost');
});

test('a chip that says nothing any more is given another chance, but not while the app is put aside', async () => {
  await started();
  phone.looks = () => null;
  const look = engine.look(at(), { name: 'late' });
  await pass(0);
  engine.hold(true);
  await pass(200_000);
  assert.equal(workers.length, 1);
  engine.hold(false);
  await pass(11_000);
  assert.equal(workers.length, 1);
  phone.looks = values;
  await pass(1_000);
  await engine.start();
  await pass(0);
  assert.equal(await look, 'late');
  assert.equal(workers.length, 2);
});

test('the chip rests between its looks, the longer the lower the engine power', async () => {
  let clock = 1000;
  mock.method(performance, 'now', () => clock);
  try {
    await started();
    phone.looks = () => null;
    const [first, second] = [engine.look(at(), { name: 1 }), engine.look(at(19), { name: 2 })];
    await pass(0);
    const [w] = workers;
    clock += 90;
    w.say({ values: [1] });
    await settle();
    await pass(269);
    assert.equal(w.told.length, 2, 'a quarter of the time on Low');
    await pass(1);
    assert.equal(w.told.length, 3);
    w.say({ values: [2] });
    assert.deepEqual(await Promise.all([first, second]), [1, 2]);
  } finally {
    performance.now.mock.restore();
  }
});

test('the human-like network has one worker at any engine power', async () => {
  const human = new Engine('human');
  human.power(4);
  await human.start();
  assert.equal(workers.length, 1);
  assert.equal(human.lanes, 1);
  human.stop();
});

test('a page that was closed twice while the chip started leaves it alone', () => {
  new Chip('kata', { store }).begins();
  assert.equal(new Chip('kata', { store }).usable, true);
  new Chip('kata', { store }).begins();
  assert.equal(new Chip('kata', { store }).usable, false);
  assert.equal(new Chip('human', { store }).usable, true, 'the other network is smaller or larger');
  assert.equal(new Chip('kata', { store, runner: 99 }).usable, true, 'a better runner tries again');
});

test('leaving the app while the chip starts does not count against it', async () => {
  phone.starts = () => null;
  engine.start().catch(() => {});
  while (!workers.length) await new Promise((go) => setImmediate(go));
  assert.equal(engine.chip.known.tries, 1);
  engine.hold(true);
  assert.equal(engine.chip.known.tries, 0);
  engine.hold(false);
  assert.equal(engine.chip.known.tries, 1);
  workers[0].say({ ready: { speed: 30 } });
  await engine.start();
  assert.equal(engine.chip.known.tries, 0);
  engine.stop();
  engine.hold(true);
  engine.hold(false);
  assert.equal(engine.speed, 120, 'with the rests on Low');
});
