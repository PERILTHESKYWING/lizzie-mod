import assert from 'node:assert/strict';
import { beforeEach, test } from 'node:test';

/** As much of a browser's data base as the store uses; `phone` says what goes wrong with it. */
const phone = { shelves: new Map(), refuses: false, full: false, open: [] };
const later = (f) => setTimeout(f, 0);

class Base {
  constructor() {
    this.dead = false;
    phone.open.push(this);
  }

  close() {}

  transaction(shelf) {
    if (this.dead) throw Object.assign(new Error('Connection to Indexed Database server lost. Refresh the page to try again'), { name: 'UnknownError' });
    if (!phone.shelves.has(shelf)) phone.shelves.set(shelf, new Map());
    const all = phone.shelves.get(shelf);
    const change = { error: null };
    change.objectStore = () => {
      const ask = {};
      const does = (result, writes) => {
        later(() => {
          if (writes && phone.full) {
            change.error = Object.assign(new Error('full'), { name: 'QuotaExceededError' });
            change.onabort();
            return;
          }
          if (writes) writes();
          ask.result = result();
          change.oncomplete();
        });
        return ask;
      };
      return {
        get: (id) => does(() => all.get(id)),
        getAll: () => does(() => [...all.values()]),
        put: (game) => does(() => game.id, () => all.set(game.id, game)),
        delete: (id) => does(() => undefined, () => all.delete(id)),
      };
    };
    return change;
  }
}
globalThis.indexedDB = {
  open() {
    const ask = {};
    later(() => {
      if (phone.refuses) ask.onerror();
      else {
        ask.result = new Base();
        ask.onsuccess();
      }
    });
    return ask;
  },
};
const store = await import('../web/js/store.js');
const game = (id, changed, sgf = '(;)') => ({ id, changed, sgf });
const ids = async () => (await store.games()).map((g) => g.id);

beforeEach(async () => {
  Object.assign(phone, { refuses: false, full: false });
  for (const g of await store.games()) await store.remove(g.id);
});

test('games are kept, found again and deleted, the latest first', async () => {
  assert.equal(await store.save(game('a', 1)), true);
  await store.save(game('b', 2));
  assert.deepEqual(await ids(), ['b', 'a']);
  assert.equal((await store.load('a')).changed, 1);
  await store.remove('a');
  assert.equal(await store.load('a'), null);
  assert.deepEqual(await ids(), ['b']);
});

test('after the phone has let go of the app in the background, games are saved as before', async () => {
  await store.save(game('a', 1));
  phone.open.forEach((base) => { base.dead = true; });
  assert.equal(await store.save(game('a', 2)), true);
  assert.equal(phone.shelves.get('games').get('a').changed, 2);
  phone.open.forEach((base) => { base.dead = true; });
  assert.deepEqual(await ids(), ['a']);
});

test('a phone that is not ready at the start is asked again', async () => {
  phone.open.at(-1).onclose();
  phone.refuses = true;
  assert.equal(await store.save(game('new', 5)), false);
  assert.deepEqual(await ids(), ['new'], 'it is there as long as the app is open');
  phone.refuses = false;
  phone.shelves.get('games').set('old', game('old', 1));
  assert.deepEqual(await ids(), ['new', 'old']);
});

test('a full phone says so, and the game goes on from its latest state', async () => {
  await store.save(game('a', 1, 'before'));
  phone.full = true;
  await assert.rejects(store.save(game('a', 2, 'after')), /full/);
  assert.equal((await store.load('a')).sgf, 'after');
  assert.deepEqual((await store.games()).map((g) => g.sgf), ['after']);
});
