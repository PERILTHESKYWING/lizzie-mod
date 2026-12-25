import assert from 'node:assert/strict';
import test from 'node:test';
import { Updates } from '../web/js/update.js';

/** A phone with version 1 of the app; `site` is the version the site has, `next` what the browser loads of it. */
function phone({ controller = {}, site = '1', next = null, answer = false } = {}) {
  const worker = new EventTarget();
  const registration = {
    installing: null, waiting: null, asked: 0,
    async update() {
      this.asked++;
      this.installing = next;
    },
  };
  Object.assign(worker, { controller, register: async () => registration });
  const p = { worker, registration, site, answer, reloads: 0, told: 0, time: 1_000_000 };
  p.updates = new Updates({
    worker, version: '1', reload: () => p.reloads++, now: () => p.time,
    newest: async () => {
      if (p.site === null) throw new TypeError('no connection');
      return p.site;
    },
    tell: async () => {
      p.told++;
      return p.answer;
    },
  });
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

const soon = () => new Promise((go) => setImmediate(go));

test('a new version asks as soon as the app opens, before it is loaded', async () => {
  const p = phone({ site: '2' });
  await p.updates.start('sw.js');
  assert.equal(p.told, 1);
  assert.equal(p.reloads, 0);
  assert.equal(p.registration.asked, 1, 'it is loading meanwhile');
  p.arrive();
  await soon();
  assert.equal(p.told, 1, 'and asks once');
  assert.equal(p.reloads, 0);
});

test('one that the browser finds by itself asks too, and never shows itself unasked', async () => {
  const p = phone();
  await p.updates.start('sw.js');
  assert.equal(p.told, 0);
  p.arrive();
  await soon();
  assert.equal(p.told, 1);
  assert.equal(p.reloads, 0);
});

test('after Later the new version is there when you come back', async () => {
  const p = phone({ site: '2' });
  await p.updates.start('sw.js');
  await p.updates.back();
  assert.equal(p.reloads, 0, 'it is not loaded yet');
  p.arrive();
  await p.updates.back();
  assert.equal(p.reloads, 1);
});

test('a question you have not answered stays when you leave the app and come back', async () => {
  const p = phone({ site: '2' });
  p.updates.tell = () => new Promise(() => {});
  p.updates.start('sw.js');
  await soon();
  p.arrive();
  await p.updates.back();
  assert.equal(p.reloads, 0);
});

test('coming back looks for a new version, once a minute at most', async () => {
  const p = phone();
  await p.updates.start('sw.js');
  p.site = '2';
  p.time += 30_000;
  await p.updates.back();
  assert.equal(p.told, 0);
  p.time += 31_000;
  await p.updates.back();
  assert.equal(p.told, 1);
});

test('loading that failed is tried again when you come back', async () => {
  const p = phone({ site: '2' });
  await p.updates.start('sw.js');
  p.time += 61_000;
  await p.updates.back();
  assert.equal(p.registration.asked, 2);
  assert.equal(p.told, 1);
});

test('without a connection nothing asks', async () => {
  const p = phone({ site: null });
  await p.updates.start('sw.js');
  assert.equal(p.told, 0);
});

test('the first visit does not ask', async () => {
  const p = phone({ controller: null });
  await p.updates.start('sw.js');
  p.arrive();
  await soon();
  assert.equal(p.told, 0);
  p.arrive();
  await soon();
  assert.equal(p.told, 1);
});

test('Check for updates says when there is nothing new', async () => {
  const p = phone();
  assert.equal(await p.updates.check(), false);
  await p.updates.start('sw.js');
  assert.equal(await p.updates.check(), false);
  assert.equal(p.registration.asked, 1);
  assert.equal(p.reloads, 0);
});

test('Update waits for the new version to load', async () => {
  const next = version();
  const p = phone({ next });
  await p.updates.start('sw.js');
  const checked = p.updates.check();
  await soon();
  assert.equal(p.reloads, 0);
  /* you asked for it, so nothing asks you */
  p.arrive();
  await soon();
  assert.equal(p.told, 0);
  next.become('activated');
  assert.equal(await checked, true);
  assert.equal(p.reloads, 1);
  const broken = version();
  const q = phone({ next: broken });
  await q.updates.start('sw.js');
  const failed = q.updates.check();
  await soon();
  broken.become('redundant');
  await assert.rejects(failed, /could not be loaded/);
});

test('a version that was loaded already is shown without waiting', async () => {
  const p = phone({ site: '2' });
  await p.updates.start('sw.js');
  assert.equal(await p.updates.check(), true);
  assert.equal(p.reloads, 1);
});
