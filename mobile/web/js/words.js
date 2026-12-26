import { WORDS } from '../logic/words.js';

/** The desktop's words for a key; {0} and the like stand for the values. */
export function words(key, ...values) {
  const text = WORDS[key];
  if (text === undefined) throw new Error(`No words for ${key}`);
  if (!values.length) return text;
  return text.replace(/'([^']*)'|\{(\d+)[^}]*\}/g, (_, quoted, i) => (i === undefined ? quoted || "'" : String(values[i])));
}
