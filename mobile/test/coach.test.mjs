import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Coach, levelOf, nameOf } from '../web/js/coach.js';

const choices = { usual: 'DAN_3', levels: [
  { id: 'KYU_10', profile: 'rank_17k' }, { id: 'KYU_4', profile: 'rank_5k' }, { id: 'DAN_3', profile: 'rank_3d' }, { id: 'STRONG_DAN_3', profile: 'rank_3d' },
] };

test('ranks of games before the coach become its levels', () => {
  assert.equal(levelOf({ rank: '5k' }, choices), 'KYU_4');
  assert.equal(levelOf({ rank: '3d' }, choices), 'DAN_3');
  assert.equal(levelOf({ rank: '20k' }, choices), 'KYU_10');
  assert.equal(levelOf({}, choices), 'DAN_3');
  assert.equal(levelOf({ level: 'STRONG_DAN_3', rank: '5k' }, choices), 'STRONG_DAN_3');
});

test('an opponent has a short name', () => {
  assert.deepEqual(['10 kyu', '3 dan', 'Strong 10 dan'].map((kataGo) => nameOf({ kataGo })), ['HumanSL 10k', 'HumanSL 3d', 'HumanSL 10d+']);
});

test('it tells the desktop\'s coach who plays, and how the game ends', async () => {
  const heard = [];
  const code = new Proxy({}, { get: (_, name) => (...values) => heard.push([name, ...values]) });
  const c = new Coach(code, 'root', { bot: { level: 'DAN_3', style: 'solid', mode: 'LIVE_FEEDBACK' }, colour: 2, handicap: 0, komi: 6.5 }, { kept: 'x' });
  assert.deepEqual(JSON.parse(heard[0][3]), { black: true, level: 'DAN_3', style: 'solid', ghost: '', mode: 'LIVE_FEEDBACK', handicap: 0, komi: 6.5, from: 0 });
  assert.equal(heard[0][4], 'x');
  for (const r of ['B+R', 'W+3.5', '0', 'Void']) c.over(r);
  assert.deepEqual(heard.slice(1).map(([, ...v]) => v), [[1, -1], [2, 3.5], [0, -1], [-1, -1]]);
});

test('a reply that does not come is an error in words', async () => {
  let yes;
  const c = new Coach({ coachBegin() {}, coachReply: (_, answer) => (yes = answer) }, null, { bot: {}, colour: 1 });
  const reply = c.reply('node');
  yes('{"point":3,"resign":false,"pause":900}', null);
  assert.equal((await reply).point, 3);
  const none = c.reply('node');
  yes(null, 'The network file could not be loaded.');
  await assert.rejects(none, /network file/);
});
