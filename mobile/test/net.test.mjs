/**
 * Our engine against KataGo itself: looks recorded with `kata-raw-human-nn` (9x9, 13x13 and 19x19) and
 * `kata-raw-nn`. Needs the networks in web/engine (engine/fetch_net.sh); without them these are skipped.
 */
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { test } from 'node:test';
import { Board } from '../web/js/board.js';
import { Position } from '../web/js/position.js';
import { CHECK, agrees } from '../web/engine/check.js';
import { Nets, relaxedSimd } from '../web/engine/net.js';

const at = (path) => new URL(path, import.meta.url);
const read = (name) => JSON.parse(fs.readFileSync(at(`data/${name}.json`)));
const human = read('raw-human-nn');
const kata = read('raw-nn');
const { moves } = human;

for (const [file, golden] of [['humanv0', human], ['katago', kata]]) {
  const path = at(`../web/engine/${file}.lznet`);
  const skip = fs.existsSync(path) ? false : 'no network file; run engine/fetch_net.sh';
  for (const wasm of ['lznet.wasm', ...(relaxedSimd() ? ['lznet-relaxed.wasm'] : [])]) {
    test(`${file} in ${wasm} sees what KataGo sees`, { skip }, async () => {
      const nets = await Nets.create(fs.readFileSync(at(`../web/engine/${wasm}`)));
      const net = nets.load(fs.readFileSync(path));
      const worst = { policy: 0, win: 0, lead: 0, own: 0 };
      for (const c of golden.cases) {
        let position = new Position(new Board(c.size), { territory: !!c.territory });
        for (const m of moves[c.size].slice(0, c.n)) position = position.play(m);
        const e = nets.evaluate(net, position, { profile: c.profile, symmetry: c.symmetry });
        const area = c.size * c.size;
        const name = `${c.size}x${c.size} move ${c.n} ${c.profile || ''} symmetry ${c.symmetry}`;
        const off = {
          policy: Math.max(...c.policy.map(([p, v]) => Math.abs(v - e.policy[p < 0 ? area : p]))),
          win: Math.abs(c.win - e.blackWin),
          lead: Math.abs(c.lead - e.blackLead),
          own: c.own.reduce((s, v, p) => s + Math.abs(v / 9 - e.ownership[p]), 0) / area,
        };
        for (const k of Object.keys(off)) worst[k] = Math.max(worst[k], off[k]);
        if (process.env.VERBOSE) console.log(name, JSON.stringify(off));
        assert.ok(off.policy < 0.05, `${name}: policy off by ${off.policy}`);
        assert.ok(off.win < 0.03, `${name}: win chance off by ${off.win}`);
        assert.ok(off.own < 0.06, `${name}: ownership off by ${off.own}`);
      }
      console.log(file, wasm, JSON.stringify(worst));
    });
  }
}

for (const [id, file] of [['human', 'humanv0'], ['kata', 'katago']]) {
  const path = at(`../web/engine/${file}.lznet`);
  test(`a graphics chip is asked for what ${file} sees`, { skip: fs.existsSync(path) ? false : 'no network file; run engine/fetch_net.sh' }, async () => {
    const nets = await Nets.create(fs.readFileSync(at('../web/engine/lznet.wasm')));
    const seen = nets.evaluate(nets.load(fs.readFileSync(path)), CHECK[id].position(), { profile: CHECK[id].profile });
    assert.ok(agrees(seen, CHECK[id]), 'run node engine/make_check.mjs');
    assert.ok(!agrees({ ...seen, blackLead: seen.blackLead + 1 }, CHECK[id]));
    assert.ok(!agrees({ ...seen, policy: seen.policy.map(() => 1 / 362) }, CHECK[id]));
    assert.ok(!agrees({ ...seen, ownership: seen.ownership.map((v) => -v) }, CHECK[id]));
    assert.ok(!agrees({ ...seen, blackWin: NaN }, CHECK[id]));
  });
}
