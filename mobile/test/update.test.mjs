import assert from 'node:assert/strict';
import test from 'node:test';
import { Updates } from '../web/js/update.js';

/** A phone with a service worker; `next` is the version the site has now. */
function phone({ controller = {}, next = null, idle = true, now = 100 } = {}) {
  const worker = new EventTarget();
  const registration = {
    installing: null, waiting: null, asked: 0,
    async update() {
      this.asked++;
      this.installing = next;
    },
  };
  Object.assign(worker, { controller, register: async () => registration });
  const p = { worker, registration, reloads: 0, told: 0 };
  p.updates = new Updates({ worker, reload: () => p.reloads++, idle: () => idle, tell: () => p.told++, now: () => p.time });
  p.time = now;
  p.arrive = () => worker.dispatchEvent(new Event('controllerchange'));
  return p;
}

function version() {
  const v = new EventTarget();
  v.state = 'installing';
  v.become = (state) => {
    v.state = state;
    v.dispatchEvent(new Event('statechange'));
  };
  return v;
}

test('a version that arrives right after the start is shown at once', async () => {
  const p = phone();
  await p.updates.start('sw.js');
  p.arrive();
  assert.equal(p.reloads, 1);
});

test('while you are busy it asks, and shows it when you come back or look for it', async () => {
  for (const busy of [{ idle: false }, { now: 60_000 }]) {
    const p = phone(busy);
    await p.updates.start('sw.js');
    p.arrive();
    assert.equal(p.reloads, 0);
    assert.equal(p.told, 1);
    assert.equal(await p.updates.check(), true);
    assert.equal(p.reloads, 1);
    p.updates.back();
    assert.equal(p.reloads, 2);
  }
});

test('an app that stays open looks again when you come back, not every time', async () => {
  const p = phone({ now: 1_000_000 });
  await p.updates.start('sw.js');
  p.updates.back();
  p.time += 60_000;
  p.updates.back();
  assert.equal(p.registration.asked, 1);
  p.time += 600_000;
  p.updates.back();
  assert.equal(p.registration.asked, 2);
});

test('the first visit does not start twice', async () => {
  const p = phone({ controller: null });
  await p.updates.start('sw.js');
  p.arrive();
  assert.equal(p.reloads, 0);
  p.arrive();
  assert.equal(p.reloads, 1);
});

test('Check for updates says when there is nothing new', async () => {
  const p = phone();
  assert.equal(await p.updates.check(), false);
  await p.updates.start('sw.js');
  assert.equal(await p.updates.check(), false);
  assert.equal(p.registration.asked, 1);
  assert.equal(p.reloads, 0);
});

test('Check for updates waits for the new version to load', async () => {
  const next = version();
  const p = phone({ next, now: 60_000 });
  await p.updates.start('sw.js');
  const checked = p.updates.check();
  await new Promise((go) => setImmediate(go));
  assert.equal(p.reloads, 0);
  /* you asked for it, so nothing asks you */
  p.arrive();
  assert.equal(p.told, 0);
  next.become('activated');
  assert.equal(await checked, true);
  assert.equal(p.reloads, 1);
  const broken = version();
  const q = phone({ next: broken });
  await q.updates.start('sw.js');
  const failed = q.updates.check();
  await new Promise((go) => setImmediate(go));
  broken.become('redundant');
  await assert.rejects(failed, /could not be loaded/);
});
