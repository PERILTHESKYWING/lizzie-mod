import assert from 'node:assert/strict';
import test from 'node:test';
import { bring } from '../web/js/bring.js';

const file = (name, content) => new File([content], name);

/** What the computer makes of the messages, see GamesForPhone.bring. */
function computer() {
  const said = [];
  const files = [];
  return {
    said, files,
    ask: async (question) => {
      said.push(question);
      for (const [name, content, more] of question.files) {
        const text = Buffer.from(content, 'base64');
        if (more) files.at(-1)[1] = Buffer.concat([files.at(-1)[1], text]);
        else files.push([name, text]);
      }
    },
  };
}

test('small kifus go together and large ones in parts', async () => {
  const pc = computer();
  const large = '(;AB[aa]C[你好])'.repeat(300);
  const told = [];
  await bring([file('a.sgf', '(;B[aa])'), file('大.sgf', large), file('empty.sgf', ''), file('b.sgf', '(;B[bb])')], pc.ask, (part) => told.push(part), 1000);
  assert.deepEqual(pc.files.map(([name, text]) => [name, text.toString()]), [
    ['a.sgf', '(;B[aa])'], ['大.sgf', large], ['empty.sgf', ''], ['b.sgf', '(;B[bb])'],
  ]);
  assert.ok(pc.said.length > 5);
  assert.deepEqual(pc.said.map((q) => q.first), pc.said.map((_, i) => i === 0));
  assert.deepEqual(pc.said.map((q) => q.last), pc.said.map((_, i) => i === pc.said.length - 1));
  for (const q of pc.said) assert.ok(JSON.stringify(q).length < 1500);
  assert.ok(told.every((part, i) => part >= (told[i - 1] || 0) && part <= 1));
});

test('nothing more is sent once the computer refuses', async () => {
  let asked = 0;
  await assert.rejects(bring([file('a.sgf', 'x'.repeat(5000))], async () => {
    asked++;
    throw new Error('too much');
  }, () => {}, 1000), /too much/);
  assert.equal(asked, 1);
});
