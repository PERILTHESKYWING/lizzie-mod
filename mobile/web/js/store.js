/** What is yours on this phone: games as SGF text, and the files of the training tools. */

let opened = null;
/** Used where the browser keeps nothing, such as a private window. */
const memory = new Map();

function db() {
  opened ||= new Promise((yes) => {
    let ask;
    try {
      ask = indexedDB.open('lizzie', 2);
    } catch {
      yes(null);
      return;
    }
    ask.onupgradeneeded = (e) => {
      if (e.oldVersion < 1) ask.result.createObjectStore('games', { keyPath: 'id' });
      if (e.oldVersion < 2) ask.result.createObjectStore('files', { keyPath: 'path' });
    };
    ask.onsuccess = () => {
      /* a newer app in another tab may need the place */
      ask.result.onversionchange = () => {
        ask.result.close();
        opened = null;
      };
      yes(ask.result);
    };
    ask.onerror = () => yes(null);
    ask.onblocked = () => yes(null);
  });
  return opened;
}

async function run(mode, work, shelf = 'games') {
  const base = await db();
  if (!base) return null;
  return new Promise((yes, no) => {
    const change = base.transaction(shelf, mode);
    const ask = work(change.objectStore(shelf));
    change.oncomplete = () => yes(ask.result);
    change.onerror = change.onabort = () => no(change.error);
  });
}

/** game: {id, sgf, title, moves, result, changed, match, at} */
export async function save(game) {
  memory.set(game.id, game);
  await run('readwrite', (s) => s.put(game));
}

export async function load(id) {
  return (await run('readonly', (s) => s.get(id))) || memory.get(id) || null;
}

/** Every game, the latest first. */
export async function games() {
  const all = (await run('readonly', (s) => s.getAll())) || [...memory.values()];
  return all.sort((a, b) => b.changed - a.changed);
}

export async function remove(id) {
  memory.delete(id);
  await run('readwrite', (s) => s.delete(id));
}

/** The files of the training tools: [{path, text}]. */
export const files = async () => (await run('readonly', (s) => s.getAll(), 'files').catch(() => null)) || [];
export const keepFile = (path, text) => run('readwrite', (s) => s.put({ path, text }), 'files');
export const dropFile = (path) => run('readwrite', (s) => s.delete(path), 'files');

/** Asks the phone not to throw the games away when it runs short of space. */
export function keep() {
  if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
}
