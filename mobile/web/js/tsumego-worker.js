/** The exact life-and-death solver, away from the page: see Tsumego.java in mobile/logic. */
import { solve } from '../logic/tsumego.js';
import { WORDS } from '../logic/words.js';

self.lizzieWords = WORDS;

self.onmessage = ({ data: { size, stones, black } }) => {
  try {
    postMessage(JSON.parse(solve(size, size, stones, black)));
  } catch (error) {
    postMessage({ error: String((error && error.message) || error) });
  }
};
