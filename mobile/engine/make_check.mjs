/**
 * Writes web/engine/seen.js: what the networks see in the position of web/engine/check.js, from
 * lznet.wasm. Run it when a network changes; test/net.test.mjs says when that was forgotten.
 */
import fs from 'node:fs';
import { CHECK, noted } from '../web/engine/check.js';
import { Nets } from '../web/engine/net.js';

const at = (path) => new URL(path, import.meta.url);
const FILES = { kata: 'katago', human: 'humanv0' };

const seen = {};
for (const [id, file] of Object.entries(FILES)) {
  const nets = await Nets.create(fs.readFileSync(at('../web/engine/lznet.wasm')));
  const net = nets.load(fs.readFileSync(at(`../web/engine/${file}.lznet`)));
  seen[id] = noted(nets.evaluate(net, CHECK[id].position(), { profile: CHECK[id].profile }));
}
const lines = Object.entries(seen).map(([id, s]) => `  ${id}: {
    win: ${s.win}, lead: ${s.lead}, policy: ${JSON.stringify(s.policy)},
    own: [
${Array.from({ length: 19 }, (_, y) => `      ${s.own.slice(y * 19, y * 19 + 19).join(', ')},`).join('\n')}
    ],
  },`);
fs.writeFileSync(at('../web/engine/seen.js'), `/** Written by engine/make_check.mjs. */\nexport const SEEN = {\n${lines.join('\n')}\n};\n`);
