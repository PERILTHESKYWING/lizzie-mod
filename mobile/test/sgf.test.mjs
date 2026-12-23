import assert from 'node:assert/strict';
import { test } from 'node:test';
import { parse, write } from '../web/js/sgf.js';

test('a record survives writing and reading', () => {
  const g = { size: 19, opp: '4d', me: 2, won: 1, margin: null, moves: [72, 288, 300, -1, -1], at: '2026-12-23' };
  const back = parse(write(g));
  assert.deepEqual(back.moves, g.moves);
  assert.equal(back.names[1], '4d');
  assert.equal(back.names[2], 'Me');
  assert.equal(back.result, 'W+R');
  assert.equal(back.komi, 7.5);
});

test('handicap stones are written', () => {
  const text = write({ size: 19, opp: '9d', me: 2, won: 0, margin: 3.5, komi: 0.5, give: 2, set: [72, 288], moves: [60], at: '2026-12-23' });
  assert.match(text, /HA\[2\]AB\[pd\]\[dp\]/);
  assert.match(text, /;W\[/);
});

test('variations and odd brackets do not confuse the main line', () => {
  const g = parse('(;GM[1]SZ[9]C[a \\] bracket];B[ee](;W[ce];B[gg])(;W[aa]))');
  assert.deepEqual(g.moves, [40, 38, 60]);
});

test('the analysis of LizzieYzy is read from both sides', () => {
  const g = parse('(;SZ[19]KM[7.5]LZ[KataGo 53.0 1.2k -0.5 8.1 0.0 rootVisits=1200\n'
    + 'move Q16 visits 800 winrate 4700 prior 2100 scoreMean -0.50 order 0 pv Q16 D4 D16 info '
    + 'move R3 visits 300 winrate 4500 prior 900 scoreMean -1.40 order 1 pv R3 D4]'
    + ';B[pd]LZ[KataGo 47.0 900 0.4 8.1 0.0\nmove D4 visits 800 winrate 5300 prior 3000 scoreMean 0.40 order 0 pv D4 Q3])');
  /* before Black's move: Black has 47% and is half a point behind */
  assert.deepEqual(g.looks[0], [0.47, -0.5]);
  assert.deepEqual(g.best[0].map((m) => m.slice(0, 2)), [[72, 0], [320, 0.9]]);
  assert.deepEqual(g.best[0][0][3], [288, 60]);
  /* White to move has 53% and leads by 0.4 */
  assert.deepEqual(g.looks[1], [0.47, -0.4]);
});

test('files that cannot be used say why', () => {
  assert.throws(() => parse('hello'), /not a game record/);
  assert.throws(() => parse('(;SZ[7];B[aa])'), /boards of/);
  assert.throws(() => parse('(;SZ[19]AB[aa][bb];W[cc])'), /handicap/);
});
