# Lizzie on a phone

LizzieYzy's own screen, laid out for a phone: board with candidates, winrate graph, move list,
variation tree, comments, problem moves, the menu bar and both toolbars. A small web app for one
person: no store, no account, no server. It opens in the phone's browser, installs with **Add to Home
Screen** (iPhone) or **Install app** (Android), and then works without a connection.

**The rule for changes: this is Lizzie, not an app of its own.** Colours, words, thresholds and
drawing follow the desktop (`BoardRenderer`, `WinrateGraph`, `VariationTree`, `MoveListFrame`); where
the phone needs something else, it is the layout. No intro, no decorative animation.

## Layout

| File | What is in it |
| --- | --- |
| `web/js/app.js` | the open game, menus and toolbars; ties the rest together |
| `web/js/goban.js`, `graph.js`, `tree.js`, `panels.js` | what is drawn |
| `web/js/kifu.js`, `sgf.js`, `position.js`, `board.js` | game records with branches, SGF with Lizzie's `LZ` analysis, rules |
| `web/js/mcts.js`, `analysis.js`, `engine.js` | the search, Analyze and Auto analysis, the workers that run the networks |
| `web/js/match.js`, `bot.js` | games against KataGo and the human-like network |
| `web/js/pc.js`, `pair.js`, `outbox.js` | the computer that thinks for the phone: the line to it, the code, games on their way there |
| `web/js/store.js`, `settings.js`, `fox.js` | games on the phone, settings, Fox's public game pages |
| `web/engine/` | the network runner: `net.js`, `worker.js`, compiled `lznet*.wasm` |
| `engine/` | C source of the runner, the network converter, build scripts |
| `make_images.py` | makes `web/themes` and `web/icons` from the desktop's pictures |
| `test/` | `npm --prefix mobile test` (needs Node 22, no packages) |

## The engine

`engine/lznet.c` runs KataGo networks (versions 8 to 15) on one phone core with WebAssembly SIMD: int8
weights, Winograd convolutions, no GPU. `lzfeatures.c` builds KataGo's input planes. Two networks, 27 and
29 MB each, are loaded when first needed and kept on the phone: `kata1-b18c384nbt-s9996604416` for
analysis and `b18c384nbt-humanv0` for the human-like opponent. `test/net.test.mjs` compares both with
KataGo's own answers (`kata-raw-nn`, `kata-raw-human-nn`).

`mcts.js` searches like KataGo (PUCT with its exploration constants, score utility, order by lower
confidence bound). Several workers look at one position each; Settings, Engine power sets how many.
On 21 positions judged by a deep search, 8 visits of b18 lost 0.4 points a move, 90 visits of the small
b10 network 1.4: that is why the phone carries the big one.

Under territory scoring KataGo counts a point for every stone played, under Chinese rules White gets a
point for every handicap stone; `Position.extra` keeps both.

```sh
mobile/engine/fetch_net.sh        # download, check and convert the networks (needs numpy)
cd mobile/web && python3 -m http.server   # then open http://localhost:8000
mobile/engine/build.sh            # only after changing the C code (needs: pip install ziglang)
mobile/build.sh /tmp/site         # the finished app in a folder, ready for any web server
```

`.github/workflows/mobile-app.yml` tests every change and publishes `main` to GitHub Pages once Pages is
switched on (Settings > Pages > Source: GitHub Actions). Service workers need https.

## The computer

With Lizzie open on a computer, its KataGo does the work: Settings → Phone there shows a code, Settings → Use my PC here
scans it (`lib/jsqr.js`). `pc.js` opens a WebRTC data channel straight to the address in the code; the other end is
`featurecat.lizzie.phone` (see docs/MOD_NOTES.md). One JSON text per question, `{id, do, ...}`:

| `do` | What it asks | Answer |
| --- | --- | --- |
| `hello` | with `key`, first on every connection | `name`, `port`, `addresses` (kept, as they change) |
| `wake` | start the engine | when it is ready |
| `search` | a position with `visits`; also `ownership`, `policy`, `profile`, `only` or `without` some moves | `winrate`, `lead`, `moves` (and what was asked for), for the side to move |
| `look` | what `profile` (`rank_5k`) would play | `policy`, `lead`, `ownership` |
| `save` | `game`, `day`, `title`, `sgf` | when it is written |

An answer with `error` says what went wrong. Without the computer the phone uses its own networks; when it comes back,
an analysis that is still on moves over to it. Games wait in `outbox.js` until they were taken.

- Same Wi-Fi: Windows asks once whether Lizzie may be reached; it must be allowed for private networks.
- Away from home: the router has to let the port in (UPnP), or both devices run Tailscale. The window on the computer says
  which of these works. The computer must be on and awake.

## Battery

- Analyze stops by itself at the visits set for a move, and nothing runs while the app is hidden.
- The workers end after a minute without work; the sound device sleeps after 20 seconds.
- Nothing is drawn unless something changed.

## Fox

`h5.foxwq.com` answers a browser on any site, the lookup of a nickname does not. So the phone needs the
number of the account (the desktop's Fox Kifu window shows it behind the name) or a share link.

## Credits

[KataGo](https://github.com/lightvector/KataGo) by David J. Wu: networks and method. Font on the
candidates: Open Sans SemiBold, cut to the characters used, from `src/main/resources/fonts`.
[jsQR](https://github.com/cozmo/jsQR) by Cosmo Wolfe (Apache 2.0) reads the code.
