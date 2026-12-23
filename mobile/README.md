# Zheng: the phone app

A small web app for getting stronger at Go in spare minutes. One person's tool: no store, no
account, no server. It opens in the phone's browser, installs with **Add to Home Screen** (iPhone)
or **Install app** (Android), and then works without a network.

- **Train**: twelve questions a sitting. *Read* (life and death with every answer worked out),
  *Choose* (where to play next in a pro game, with what each move costs), *Count* (who is ahead).
  What you miss comes back after 1, 3, 7, 16 and 35 days, turned and in the other colour.
- **Play**: KataGo's human-like network at your rank, on the phone. Two wins of three climb a rung
  of the ladder (征) on the home screen; three losses in a row step down. Past 9 dan you give stones.
  After the game the moves that cost most are asked again, and return in training.
- **You**: graphs, games, adding a game file (with LizzieYzy's analysis if it has one), backup.

## Layout

| Folder | What is in it |
| --- | --- |
| `web/` | the app as served: plain ES modules, no framework, no build step |
| `web/js/stage.js` | the one WebGL board; every screen is a camera position over it |
| `web/engine/` | the network runner: `net.js`, `worker.js`, compiled `lznet*.wasm` |
| `web/data/` | questions: `read.json`, `choose.json`, `count.json` |
| `engine/` | C source of the runner, the network converter, build scripts |
| `packs/` | how the questions were made: `problems.py`, `positions.py` (KataGo and Python 3) |
| `test/` | `npm --prefix mobile test` (needs Node 22, no packages) |

## The engine

`engine/lznet.c` runs KataGo networks (versions 8 to 15) on one phone core with WebAssembly SIMD:
int8 weights, Winograd convolutions, no threads and no GPU. `lzfeatures.c` builds KataGo's input
planes. The HumanSL network shrinks from 99 MB to 29 MB and gives KataGo's own answers:
`test/net.test.mjs` compares 60 positions recorded with `kata-raw-human-nn`.

One look at a position takes about a third of a second on a slow computer core. The opponent needs
two to four looks per move; nothing runs in between, and the worker is closed after 90 idle seconds.

```sh
mobile/engine/fetch_net.sh        # download, check and convert the network (needs numpy)
cd mobile/web && python3 -m http.server   # then open http://localhost:8000
mobile/engine/build.sh            # only after changing the C code (needs: pip install ziglang)
mobile/build.sh /tmp/site         # the finished app in a folder, ready for any web server
```

`.github/workflows/mobile-app.yml` tests every change and publishes `main` to GitHub Pages once
Pages is switched on (Settings > Pages > Source: GitHub Actions). Service workers need https.

## Battery rules

- Nothing is drawn unless something changed: no idle animation, no timers, no polling.
- The sound device sleeps 20 seconds after the last stone.
- WebGL asks for the low-power GPU; at most three pixels per point.

## Credits

- Life-and-death problems: Go Game Guru's Weekly Go Problems by David Ormerod and An Younggil 8p,
  [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/); `web/data/read.json` is a
  converted copy under the same licence.
- Professional games: Andries Brouwer's collection, https://homepages.cwi.nl/~aeb/go/games/.
- Networks and training method: [KataGo](https://github.com/lightvector/KataGo) by David J. Wu.
- Fonts: Dela Gothic One and Zen Kaku Gothic New, SIL Open Font License (texts in `web/fonts/`).
