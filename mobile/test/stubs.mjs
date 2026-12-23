/** Just enough of a browser for the modules that keep state. */
const kept = new Map();
globalThis.localStorage ??= {
  getItem: (k) => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, v), removeItem: (k) => kept.delete(k),
};
globalThis.addEventListener ??= () => {};
globalThis.document ??= { baseURI: 'http://localhost/' };
