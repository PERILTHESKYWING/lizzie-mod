/** What is yours on this phone: games as SGF text, and the files of the training tools. */

let opened = null;
/** The games saved since the start: all there is where the browser keeps nothing, such as a private window. */
const memory = new Map();

function db() {
  opened ||= new Promise((yes) => {
    /* the next one who asks tries anew: at the start of the app iOS is not always ready */
    const none = () => {
      opened = null;
      yes(null);
    };
    let ask;
    try {
      ask = indexedDB.open('lizzie', 2);
    } catch {
      /* after this function has given `opened` its value */
      queueMicrotask(none);
      return;
    }
    ask.onupgradeneeded = (e) => {
      if (e.oldVersion < 1) ask.result.createObjectStore('games', { keyPath: 'id' });
      if (e.oldVersion < 2) ask.result.createObjectStore('files', { keyPath: 'path' });
    };
    ask.onsuccess = () => {
      const base = ask.result;
      /* a newer app in another tab may need the place */
      base.onversionchange = () => {
        base.close();
        opened = null;
      };
      base.onclose = () => {
        opened = null;
      };
      yes(base);
    };
    ask.onerror = none;
    ask.onblocked = none;
  });
  return opened;
}

async function run(mode, work, shelf = 'games', again = true) {
  const base = await db();
  if (!base) return null;
  try {
    return await new Promise((yes, no) => {
      const change = base.transaction(shelf, mode);
      const ask = work(change.objectStore(shelf));
      change.oncomplete = () => yes(ask.result);
      change.onerror = change.onabort = () => no(change.error);
    });
  } catch (error) {
    if (!again || (error && error.name === 'QuotaExceededError')) throw error;
    /* iOS lets go of an app that is put aside, and what was opened before is dead when you come back */
    opened = null;
    base.close();
    return run(mode, work, shelf, false);
  }
}

/** game: {id, sgf, title, moves, result, changed, match, at}. Resolves with whether the phone keeps it. */
export async function save(game) {
  memory.set(game.id, game);
  return (await run('readwrite', (s) => s.put(game))) !== null;
}

export async function load(id) {
  return newer(await run('readonly', (s) => s.get(id)), memory.get(id)) || null;
}

/** The phone may have refused the last change of a game. */
const newer = (kept, saved) => (kept && !(saved && saved.changed > kept.changed) ? kept : saved);

/** Every game, the latest first. */
export async function games() {
  const all = new Map(memory);
  for (const g of (await run('readonly', (s) => s.getAll())) || []) all.set(g.id, newer(g, all.get(g.id)));
  return [...all.values()].sort((a, b) => b.changed - a.changed);
}

export async function remove(id) {
  memory.delete(id);
  await run('readwrite', (s) => s.delete(id));
}

/** The files of the training tools: [{path, text}]; null when they cannot be read now, which is not the same as none. */
export const files = () => run('readonly', (s) => s.getAll(), 'files').catch(() => null);
export const keepFile = (path, text) => run('readwrite', (s) => s.put({ path, text }), 'files');
export const dropFile = (path) => run('readwrite', (s) => s.delete(path), 'files');

/** Asks the phone not to throw the games away when it runs short of space. */
export function keep() {
  if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
}
