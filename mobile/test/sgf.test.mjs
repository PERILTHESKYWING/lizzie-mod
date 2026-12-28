import assert from 'node:assert/strict';
import { test } from 'node:test';
import { BLACK, PASS, WHITE } from '../web/js/board.js';
import { Kifu } from '../web/js/kifu.js';
import { decode, nameOf, parse, pointOf, write } from '../web/js/sgf.js';

const main = (k) => k.mainLine().filter((n) => n.move).map((n) => n.move.point);

test('names of points skip I and count from below', () => {
  assert.equal(nameOf(0, 19), 'A19');
  assert.equal(nameOf(8, 9), 'J9');
  assert.equal(nameOf(PASS, 19), 'pass');
  assert.equal(pointOf('Q16', 19), 72);
  assert.equal(pointOf('Z99', 19), null);
});

test('a record with branches, comments, marks and names survives writing and reading', () => {
  const k = new Kifu({ size: 13, komi: 6.5, rules: 'Japanese', info: { black: 'A ]\\ b', white: '李', blackRank: '3d', result: 'W+R' } });
  k.play(40);
  k.current.comment = 'Good [move]\nreally \\ good';
  k.current.marks = { 5: { shape: 'TR' }, 6: { label: 'A:1' } };
  k.play(41);
  k.current = k.root.main;
  k.play(60);
  k.play(PASS);
  const back = parse(write(k));
  assert.deepEqual(main(back), [40, 41]);
  assert.deepEqual(back.root.main.next[1].next[0].move.point, PASS);
  assert.equal(back.root.main.comment, k.root.main.comment);
  assert.deepEqual(back.root.main.marks, k.root.main.marks);
  assert.deepEqual([back.size, back.komi, back.territory], [13, 6.5, true]);
  assert.deepEqual([back.info.black, back.info.white, back.info.blackRank, back.info.result], ['A ]\\ b', '李', '3d', 'W+R']);
  assert.equal(write(back), write(k));
});

test('handicap and set-up stones keep who plays next', () => {
  const k = parse(write(Kifu.handicap(19, 3, { komi: 0.5 })));
  assert.equal(k.root.toMove, WHITE);
  assert.equal(k.info.handicap, 3);
  const later = parse('(;SZ[9];B[ee];AB[aa][bb]AW[cc]PL[B];W[dd])');
  assert.equal(later.root.main.main.board.stones[10], BLACK);
  assert.equal(later.root.main.main.main.move.colour, WHITE);
  assert.equal(parse(write(later)).root.main.main.board.stones[20], WHITE);
});

test('odd brackets, lower-case property names and rectangles', () => {
  assert.deepEqual(main(parse('(;GM[1]SZ[9]C[a \\] bracket];B[ee](;W[ce];B[gg])(;W[aa]))')), [40, 38, 60]);
  assert.deepEqual(main(parse('junk (;GaMe[1]SiZe[9];Black[ee];White[ce])')), [40, 38]);
  assert.equal(parse('(;SZ[9]AB[aa:bb])').root.board.stones.filter(Boolean).length, 4);
});

test('what the app does not know is not lost', () => {
  assert.match(write(parse('(;SZ[9]XY[1][2];B[ee]BL[30])')), /XY\[1\]\[2\];B\[ee\]BL\[30\]/);
});

test('the analysis of LizzieYzy is read from both sides', () => {
  const k = parse('(;SZ[19]KM[7.5]LZ[KataGo 53.0 1.2k -0.5 8.1 0.0 rootVisits=1200\n'
    + 'move Q16 visits 800 winrate 4700 prior 2100 scoreMean -0.50 order 0 pv Q16 D4 D16 info '
    + 'move R3 visits 300 winrate 4500 prior 900 scoreMean -1.40 order 1 pv R3 D4]'
    + ';B[pd]LZ[KataGo 47.0 900 0.4 8.1 0.0\nmove D4 visits 800 winrate 5300 prior 3000 scoreMean 0.40 order 0 pv D4 Q3])');
  const a = k.root.analysis;
  assert.deepEqual([a.visits, a.winrate, a.score], [1200, 47, -0.5]);
  assert.deepEqual(a.moves.map((m) => [m.point, m.visits, m.winrate, m.score]), [[72, 800, 47, -0.5], [320, 300, 45, -1.4]]);
  assert.deepEqual(a.moves[0].pv, [72, 288, 60]);
  /* White to move has 53% and leads by 0.4 */
  const b = k.root.main.analysis;
  assert.deepEqual([b.winrate, b.score, b.moves[0].winrate], [47, -0.4, 53]);
});

test('the analysis comes back as it was written', () => {
  const k = new Kifu({ size: 19 });
  k.play(72);
  k.current.analysis = { visits: 120, winrate: 38.2, score: -2.35, ownership: null, moves: [
    { point: 288, visits: 80, winrate: 61.8, score: 2.35, prior: 0.4321, pv: [288, 60, 300] },
    { point: PASS, visits: 1, winrate: 3, score: -20, prior: 0.001, pv: [PASS] }] };
  const a = parse(write(k)).root.main.analysis;
  assert.deepEqual(a, { ...k.current.analysis, winrate: a.winrate });
  assert.ok(Math.abs(a.winrate - 38.2) < 0.06);
});

test('an engine name with spaces does not shift the numbers', () => {
  const a = parse('(;SZ[19]LZ[Whole-game deep analysis 53.0 500 -0.5 8 0\nmove Q16 visits 5 winrate 4700 order 0 pv Q16])').root.analysis;
  assert.deepEqual([a.visits, a.winrate], [500, 47]);
});

test('Fox: handicap stones written as moves, missing komi, and dan in Chinese', () => {
  const h = parse('(;GM[1]SZ[19]BR[3段]WR[2级]KM[0]HA[0]RU[Chinese]AP[foxwq];B[pd];B[dp];B[pp];W[dd];B[cf])');
  assert.equal(h.info.handicap, 3);
  assert.deepEqual(main(h), [60, 97]);
  assert.deepEqual([h.root.toMove, h.komi, h.info.blackRank, h.info.whiteRank], [WHITE, 0, '3d', '2k']);
  assert.equal(parse('(;SZ[19]KM[0]RU[Japanese]AP[foxwq];B[pd];W[dp])').komi, 6.5);
  assert.equal(parse('(;SZ[19]KM[375]RU[Chinese]AP[foxwq];B[pd];W[dp])').komi, 7.5);
});

test('the komi is in points, however it was written', () => {
  const komi = (of) => parse(`(;SZ[19]${of};B[pd])`).komi;
  /* games of Fox as they are today */
  assert.equal(komi('KM[650]HA[0]RU[Japanese]AP[GNU Go:3.8]AP[foxwq]'), 6.5);
  assert.equal(komi('KM[375]HA[0]RU[Chinese]AP[GNU Go:3.8]AP[foxwq]'), 7.5);
  assert.equal(komi('KM[50]HA[2]RU[Japanese]AP[foxwq]'), 0.5);
  assert.equal(komi('KM[0]HA[1]RU[Chinese]AP[foxwq]'), 0, 'Black begins and gives nothing for it');
  assert.match(write(parse('(;GM[1]SZ[19]KM[0]HA[1]RU[Chinese]AP[foxwq];B[pd])')), /KM\[0\].*HA\[1\]/, 'and that stays in the record');
  /* and other programs */
  assert.equal(komi('KM[650]RU[Japanese]'), 6.5);
  assert.equal(komi('KM[3.75]RU[Chinese]'), 7.5);
  assert.equal(komi('KM[2.75]RU[Chinese]'), 5.5);
  assert.equal(komi('KM[375]RU[Chinese]'), 7.5);
  assert.equal(komi('KM[-6.5]'), -6.5);
  assert.equal(komi('KM[6.5]'), 6.5);
});

test('who plays first in a position of black stones only is kept', () => {
  const k = parse('(;SZ[9]AB[aa][bb][cc]PL[B])');
  assert.equal(k.root.toMove, BLACK);
  assert.equal(parse(write(k)).root.toMove, BLACK);
  assert.equal(parse('(;SZ[9]AB[aa][bb][cc])').root.toMove, WHITE);
});

test('a line broken in the file is no line of the text', () => {
  assert.equal(parse('(;SZ[9]C[one \\\ntwo\nthree \\\r\nfour\\\\])').root.comment, 'one two\nthree four\\');
});

test('event and name of a game are both kept', () => {
  const k = parse('(;SZ[9]EV[Meijin]GN[Game 3])');
  assert.equal(k.info.event, 'Meijin');
  assert.match(write(parse(write(k))), /EV\[Meijin\].*GN\[Game 3\]/);
  assert.equal(parse('(;SZ[9]GN[Game 3])').info.event, 'Game 3');
});

test('results from before a move was changed on the computer do not count', () => {
  const k = parse('(;SZ[19]LZ[KataGo 53.0 500 -0.5 8.1 0.0 rootVisits=500 stale=1\nmove Q16 visits 500 winrate 4700 order 0 pv Q16];B[pd]LZ[KataGo 47.0 900 0.4 8.1 0.0])');
  assert.equal(k.root.analysis, null);
  assert.equal(k.root.main.analysis.visits, 900);
});

test('files in the letters of China, Taiwan, Japan and Korea', () => {
  const file = (before, name, after = ']SZ[9])') => decode(new Uint8Array([...Buffer.from(before), ...name, ...Buffer.from(after)]).buffer);
  /* 李, 李, 日 and 한 */
  assert.match(file('(;PB[', [0xc0, 0xee]), /李/);
  assert.match(file('(;CA[Big5]PB[', [0xa7, 0xf5]), /李/);
  assert.match(file('(;CA[Shift_JIS]PB[', [0x93, 0xfa]), /日/);
  assert.match(file('(;CA[EUC-KR]PB[', [0xc7, 0xd1]), /한/);
  assert.match(file('(;CA[UTF-8]PB[', Buffer.from('李')), /李/);
});

test('files that cannot be used say why', () => {
  assert.throws(() => parse('hello'), /not a game record/);
  assert.throws(() => parse('(;SZ[7];B[aa])'), /9x9, 13x13 and 19x19/);
});

test('a long game with a branch at every move is no problem', () => {
  const k = new Kifu({ size: 19 });
  for (let i = 0; i < 340; i++) {
    const at = k.current;
    k.add(at, (i * 7 + 1) % 361);
    k.current = at.next[0] || at;
    k.add(at, (i * 7 + 3) % 361);
  }
  assert.equal([...parse(write(k)).all()].length, [...k.all()].length);
});
