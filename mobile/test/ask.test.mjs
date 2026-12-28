import { engine } from './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Asker, NO_HUMAN } from '../web/js/ask.js';

/** Black has the lead of the last point played, 0 at the start; people like 40, KataGo likes 50. */
const leads = { 40: -20, 50: 3, 41: 0 };
const lead = (key) => leads[key.split(',').pop()] ?? 0;
const kata = () => engine((key) => [lead(key), { 50: 0.8, 40: 0.1, 41: 0.05 }]);
const people = (asked = []) => engine((key, at, options) => {
  asked.push(options.profile);
  return [0, { 40: 0.7, 41: 0.29, 3: 0.01 }];
});
const gone = { wake: async () => false };
const query = (more) => ({ boardXSize: 9, boardYSize: 9, rules: 'chinese', komi: 7.5, moves: [], initialPlayer: 'B', maxVisits: 80, ...more });
const coach = (what, more = {}) => query({ overrideSettings: { humanSLProfile: 'rank_3d' }, coach: { do: what, ...more } });
const byMove = (found) => Object.fromEntries(found.moveInfos.map((m) => [m.move, m]));

test('a search of the phone answers in the words of KataGo', async () => {
  const asker = new Asker({ pc: gone, look: kata(), people: people(), lanes: () => 1 });
  const found = await asker.ask(query({ includePolicy: true }));
  assert.equal(found.moveInfos[0].move, 'F4');
  assert.ok(found.rootInfo.visits >= 5);
  assert.equal(found.policy.length, 82);
  assert.equal(found.policy[0], -1);
});

test('the graphics chip has time for more looks', async () => {
  const looks = async (maxVisits, quick) => {
    const asker = new Asker({ pc: gone, look: kata(), people: people(), lanes: () => 1, quick: () => quick });
    return (await asker.ask(query({ maxVisits }))).rootInfo.visits;
  };
  assert.deepEqual([await looks(160, false), await looks(160, true), await looks(1000, true), await looks(1, true)], [10, 40, 64, 1]);
});

test('a question about half the board takes no more looks than another one', async () => {
  const asker = new Asker({ pc: gone, look: kata(), people: people(), lanes: () => 1, quick: () => false });
  const among = async (moves) => (await asker.ask(query({ allowMoves: [{ player: 'B', moves, untilDepth: 1 }] }))).rootInfo.visits;
  const half = [...'ABCDE'].flatMap((x) => Array.from({ length: 9 }, (_, y) => `${x}${y + 1}`));
  assert.deepEqual([await among(['A1']), await among(half)], [5, 5]);
});

test('the turn of the AI has the odds of its rank and what its likely moves are worth', async () => {
  const asked = [];
  const asker = new Asker({ pc: gone, look: kata(), people: people(asked), lanes: () => 1 });
  const found = await asker.ask(coach('turn', { level: 'DAN_3' }));
  assert.deepEqual(asked, ['rank_3d']);
  const moves = byMove(found);
  assert.deepEqual(Object.keys(moves).sort(), ['E5', 'F4', 'F5']);
  assert.deepEqual([moves.F4.order, moves.E5.scoreLead, moves.F4.scoreLead], [0, -20, 3]);
  assert.ok(moves.E5.utility < moves.F5.utility);
  assert.ok(Math.abs(moves.E5.humanPrior - 0.7) < 1e-6);
});

test('the turn of White sees the leads from its own side', async () => {
  const asker = new Asker({ pc: gone, look: kata(), people: people(), lanes: () => 1 });
  const { E5, F4 } = byMove(await asker.ask({ ...coach('turn'), moves: [['B', 'A9']] }));
  assert.deepEqual([E5.scoreLead, F4.scoreLead, E5.order], [20, -3, 0]);
});

test('after a pass, passing costs what the board as it stands says', async () => {
  const asker = new Asker({ pc: gone, look: engine((key) => [lead(key), { 50: 1 }, 0.9]), people: people(), lanes: () => 1 });
  const { pass } = byMove(await asker.ask({ ...coach('turn'), moves: [['B', 'A9'], ['W', 'pass']] }));
  assert.equal(pass.scoreLead, 81 - 7.5);
});

test('a review says what is best and what people of the rank play', async () => {
  const asker = new Asker({ pc: gone, look: kata(), people: people(), lanes: () => 1 });
  const found = await asker.ask({ ...coach('review', { seconds: 1.5 }), maxVisits: 400 });
  assert.equal(found.moveInfos[0].move, 'F4');
  assert.equal(found.rootInfo.humanScoreStdev, 5);
  assert.ok(found.humanPolicy[40] > 0.6);
});

test('the computer gets the coach\'s questions, and the phone answers when it does not know them', async () => {
  const asked = [];
  let knows = true;
  const pc = { wake: async () => true, human: true, ask: async (q) => {
    asked.push(q);
    if (!knows) throw new Error('This Lizzie does not know that question yet.');
    return { rootInfo: {}, moveInfos: [], humanPolicy: [1] };
  } };
  const asker = new Asker({ pc, look: kata(), people: people(), lanes: () => 1 });
  assert.deepEqual((await asker.ask(coach('turn', { level: 'DAN_3', handicap: 2 }))).humanPolicy, [1]);
  assert.deepEqual(asked[0], { do: 'turn', level: 'DAN_3', handicap: 2, size: 9, territory: false, black: [], white: [], komi: 7.5, first: 1, moves: [] });
  await asker.ask({ ...coach('review', { seconds: 1 }), maxVisits: 400 });
  assert.deepEqual([asked[1].do, asked[1].visits, asked[1].profile, asked[1].seconds], ['review', 400, 'rank_3d', 1]);
  knows = false;
  assert.equal((await asker.ask(coach('turn', { level: 'DAN_3' }))).moveInfos.length, 3);
});

test('without the human network over there the phone says what people play', async () => {
  const pc = { wake: async () => true, human: false, ask: async () => assert.fail('asked') };
  const asker = new Asker({ pc, look: kata(), people: people(), lanes: () => 1 });
  const found = await asker.ask(query({ overrideSettings: { humanSLProfile: 'rank_3d' } }));
  assert.ok(found.humanPolicy[40] > 0.6);
  assert.equal(NO_HUMAN, 'no human network');
});
