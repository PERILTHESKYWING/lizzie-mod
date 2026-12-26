/** A position whose values are known, to find out whether a graphics chip computes what it should. */
import { Board } from '../js/board.js';
import { Position } from '../js/position.js';
import { SEEN } from './seen.js';

/** The middle of a game on 19x19. */
const MOVES = [
  300, 53, 307, 317, 59, 320, 301, 319, 299, 321, 318, 337, 298, 316, 297, 315, 91, 92, 111, 73,
  129, 186, 52, 72, 71, 33, 109, 32, 268, 263, 225, 302, 42, 173, 135, 230, 262, 244, 243, 206,
  226, 224, 223, 205, 264, 207, 245, 184, 50, 48, 174, 154, 155, 134, 116, 115, 96, 193, 194, 192,
];

export const position = () => MOVES.reduce((at, point) => at.play(point), new Position(new Board(19)));

/** Who each network is told to be. */
const PROFILES = { kata: null, human: 'rank_3d' };

export const CHECK = Object.fromEntries(Object.entries(PROFILES).map(([id, profile]) => [id, { profile, position, ...SEEN[id] }]));

/** What is written down of a look, see engine/make_check.mjs. */
export const noted = (value) => ({
  win: Number(value.blackWin.toFixed(4)),
  lead: Number(value.blackLead.toFixed(2)),
  policy: [...value.policy.keys()].sort((a, b) => value.policy[b] - value.policy[a]).slice(0, 8).map((i) => [i, Number(value.policy[i].toFixed(4))]),
  own: Array.from(value.ownership, (v) => Math.round(v * 100)),
});

/** Whether a look says what is known, but for the last digits of 16-bit numbers. */
export function agrees(value, { win, lead, policy, own }) {
  const near = (a, b, off) => Math.abs(a - b) < off;
  return near(value.blackWin, win, 0.02) && near(value.blackLead, lead, 0.5)
    && policy.every(([i, odds]) => near(value.policy[i], odds, 0.03))
    && own.reduce((sum, v, p) => sum + Math.abs(v / 100 - value.ownership[p]), 0) / own.length < 0.02;
}
