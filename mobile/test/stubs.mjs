/** Just enough of a browser for the modules that touch one. */
const kept = new Map();
globalThis.localStorage ??= { getItem: (k) => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, v) };
globalThis.document ??= { baseURI: 'http://localhost/' };

export const flat = (n, v = 0) => new Float32Array(n).fill(v);

/**
 * A network that knows a few positions by the moves that led there: book("40,20") gives
 * [Black's lead, {point: share, -1: pass}, ownership of every point].
 */
export const engine = (book, seen = []) => async (position, options) => {
  const n = position.size ** 2;
  const key = position.moves.map((m) => m.point).join();
  seen.push(key);
  const [lead, shares, owner = 0] = book(key, position, options);
  const policy = flat(n + 1);
  for (const [p, v] of Object.entries(shares)) policy[Number(p) < 0 ? n : p] = v;
  return { policy, blackLead: lead, blackWin: 1 / (1 + Math.exp(-lead / 4)), scoreDeviation: 5, ownership: flat(n, owner) };
};
