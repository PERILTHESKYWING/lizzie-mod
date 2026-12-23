/**
 * Our engine against KataGo itself: 60 looks recorded with `kata-raw-human-nn` on 9x9, 13x13 and
 * 19x19. Needs web/engine/humanv0.lznet (engine/fetch_net.sh); without it these tests are skipped.
 */
import './stubs.mjs';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { test } from 'node:test';
import { Game } from '../web/js/board.js';
import { Nets, relaxedSimd } from '../web/engine/net.js';

const at = (path) => new URL(path, import.meta.url);
const file = at('../web/engine/humanv0.lznet');
const skip = fs.existsSync(file) ? false : 'no network file; run engine/fetch_net.sh';
const golden = JSON.parse(fs.readFileSync(at('data/raw-human-nn.json')));

for (const wasm of ['lznet.wasm', ...(relaxedSimd() ? ['lznet-relaxed.wasm'] : [])]) {
  test(`${wasm} sees what KataGo sees`, { skip }, async () => {
    const nets = await Nets.create(fs.readFileSync(at(`../web/engine/${wasm}`)));
    const net = nets.load(fs.readFileSync(file));
    const worst = { policy: 0, win: 0, lead: 0, own: 0 };
    for (const c of golden.cases) {
      const game = new Game(c.size, { komi: 7.5 });
      for (const m of golden.moves[c.size].slice(0, c.n)) assert.notEqual(game.play(m), null);
      const e = nets.evaluate(net, game, {
        profile: c.profile, territory: !!c.territory, symmetry: c.symmetry,
      });
      const area = c.size * c.size;
      const name = `${c.size}x${c.size} move ${c.n} ${c.profile} symmetry ${c.symmetry}`;
      const off = {
        policy: Math.max(...c.policy.map(([p, v]) => Math.abs(v - e.policy[p < 0 ? area : p]))),
        win: Math.abs(c.win - e.blackWin),
        lead: Math.abs(c.lead - e.blackLead),
        own: c.own.reduce((s, v, p) => s + Math.abs(v / 9 - e.ownership[p]), 0) / area,
      };
      for (const k of Object.keys(off)) worst[k] = Math.max(worst[k], off[k]);
      if (process.env.VERBOSE) console.log(name, JSON.stringify(off));
      assert.ok(off.policy < 0.05, `${name}: policy off by ${off.policy}`);
      /* the app plays area scoring; territory scoring also has games without a result */
      assert.ok(off.win < (c.territory ? 0.1 : 0.03), `${name}: win chance off by ${off.win}`);
      assert.ok(off.own < 0.06, `${name}: ownership off by ${off.own}`);
    }
    console.log(wasm, JSON.stringify(worst));
  });
}
