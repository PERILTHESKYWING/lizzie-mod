# Lizzie on a phone

LizzieYzy's own screen, laid out for a phone: board with candidates, winrate graph, move list,
variation tree, comments, problem moves, the menu bar and both toolbars. A small web app for one
person: no store, no account, no server. It opens in the phone's browser, installs with **Add to Home
Screen** (iPhone) or **Install app** (Android), and then works without a connection.

**The rule for changes: this is Lizzie, not an app of its own.** Colours, words, thresholds and
drawing follow the desktop (`BoardRenderer`, `WinrateGraph`, `VariationTree`, `MoveListFrame`), and the
training tools are the desktop's own code (see below); where the phone needs something else, it is the
layout. No intro, no decorative animation; only the boss fights have films, on the computer and here alike.

## Layout

| File | What is in it |
| --- | --- |
| `web/js/app.js` | the open game, menus and toolbars; ties the rest together |
| `web/js/goban.js`, `graph.js`, `tree.js`, `panels.js` | what is drawn |
| `web/js/kifu.js`, `sgf.js`, `position.js`, `board.js` | game records with branches, SGF with Lizzie's `LZ` analysis, rules |
| `web/js/mcts.js`, `analysis.js`, `engine.js` | the search, Analyze and Auto analysis, the workers that run the networks |
| `web/js/match.js`, `bot.js`, `coach.js` | games against KataGo and the human-like network, the AI Coach beside them |
| `web/js/tool.js`, `study.js`, `grill.js`, `practice.js`, `ask.js` | the training tools' place on the screen, and what they ask of the engine |
| `web/js/bosses.js` | the boss fights over the whole screen: the desktop's `BossRoom`, its pictures fetched when it is opened first |
| `web/js/tsumego.js`, `tsumego-worker.js` | the exact life-and-death solver, in a worker |
| `web/js/pc.js`, `meeting.js`, `pair.js`, `outbox.js` | the computer that thinks for the phone: the line to it, how it is asked to call, the code, games on their way there |
| `web/js/store.js`, `settings.js`, `fox.js` | games on the phone, settings, Fox's public game pages |
| `web/engine/` | the network runner: `net.js`, `worker.js`, compiled `lznet*.wasm` |
| `engine/` | C source of the runner, the network converter, build scripts |
| `logic/` | makes the training tools of the desktop's Java |
| `make_images.py` | makes `web/themes` and `web/icons` from the desktop's pictures |
| `test/` | `npm --prefix mobile test` (needs Node 22, no packages; the networks and the training tools made before), `test/phone/open.mjs` (needs a browser and Playwright) |

## The training tools

Grill Me, the Train menu, Practice, My Fox games, the ghost, the AI Coach, Player strength and the tsumego solver are not
written again: `logic/build.sh` takes the desktop's classes and turns them into JavaScript
with [TeaVM](https://teavm.org) (`web/logic/logic.js` and `tsumego.js`, not in the repository), so a feature or a fix on
the desktop is one here and both always say the same. Nothing is listed by hand:

- `logic/classes.mjs` finds the classes: what `phoneapp/Logic` opens, and whatever those use.
- `logic/gather.mjs` finds the words, pictures and fonts in what these classes say between quotes, and writes the Train
  menu down from the desktop's `StudyItems`.
- `logic/why.mjs` says in a few lines what of a new class does not work on a phone, and who asked for it.
- `logic/touched.mjs` tells the workflow whether a pull request has anything to do with the phone.
- `test/phone/play.mjs` uses the board, the menus and the dialogs the way a finger does, with a made-up KataGo; `open.mjs`
  runs it too, and `node mobile/test/phone/play.mjs undo` runs only the checks with that in their name.
- `test/phone/open.mjs` opens every tool, drill and page at the size of two iPhones and rolls through them. It fails when
  one breaks or stays empty, or when words are cut off, lie on each other or are too small; with a folder behind it, it
  leaves pictures there. `test/pages.test.mjs` names what a desktop page of Progress paints and the phone's does not.

How to build something so that it is on both is in docs/MOD_NOTES.md, "One feature, built once".

- `logic/src/page` is a small `java.awt` and `javax.swing` over the elements of a web page: every component is an
  element, one that paints has a canvas. It has what the tools use and no more; the compiler names what is missing.
- `logic/src/featurecat/lizzie` holds the few classes the phone has in its own way: `gui/PhoneBoard` and `PhoneDesk` (the
  game and the window as the tools see them), `gui/PhoneCoach`, `PhoneReviewer` and `analysis/PhoneOpponent` (the coach's
  game without the desktop's engine processes), `gui/PracticeWindow`, `gui/StrengthTool` (Player strength for one game and
  one player; the library with everybody stays on the computer), and stand-ins for parts of Lizzie that are not here. A file
  there takes the place of the desktop's file of that name.
- `phoneapp/Logic` is what the page calls (`@JSExport`), `phoneapp/JsNode` how the tools see the page's game record.
- Nothing may wait: a tool that asks gets its answer in a callback. That is why parts of the desktop's coach that only
  think (`OpponentPick`, `JudgedMoves`, `HumanSlAnswers`) are classes of their own.
- The tools' files (`/study/...`) are kept in the browser's database by `store.js`; the settings in `localStorage`.
- `ask.js` answers the tools: from the computer when it is there, else with the phone's networks and fewer visits.

Progress is the desktop's too, but its games and their grades are on the computer:

- The computer works everything out and packs what the pages need (`progress/Pocket`, about 200 KB for 180 games);
  `gui/PhoneProgress` keeps the last package, so Progress opens without the computer.
- The Games page is the desktop's own, which lays itself out for a narrow window. The other `gui/Phone*Page` lay out the
  desktop's pages one card below the other, from the same parts. For that `logic/build.sh`
  opens the desktop's classes up (`Progress*.java` lose their `private` and the pages their `final`): a part renamed on
  the desktop has to be renamed there, too, and the compiler says so.
- `exchange.js` sends the training of the phone to the computer and brings the computer's here, so it counts on both. It
  asks how the computer is doing every 2.5 s while that works and Progress is open, and not at all otherwise.
- `progress.js` is the screen around the pages: Update, what the computer is doing, and what stands there before the
  first package.

Quiet music, the tsumego creator and the problem hunt are on the computer only.

```sh
mobile/logic/build.sh             # needs a JDK 21 and Maven; --words only the texts and pictures
```

## The engine

`engine/lznet.c` runs KataGo networks (versions 8 to 15) on one phone core with WebAssembly SIMD: int8
weights, Winograd convolutions. `lzfeatures.c` builds KataGo's input planes. Two networks, 27 and
29 MB each, are loaded when first needed and kept on the phone: `kata1-b18c384nbt-s9996604416` for
analysis and `b18c384nbt-humanv0` for the human-like opponent. `test/net.test.mjs` compares both with
KataGo's own answers (`kata-raw-nn`, `kata-raw-human-nn`).

`mcts.js` searches like KataGo (PUCT with its exploration constants, score utility, order by lower
confidence bound). Several workers look at one position each; Settings, Engine power sets how many.

Where the browser has WebGPU (Safari from iOS 26), `web/engine/gpu.js` runs the bulk of the network on the phone's
graphics chip, eight positions together, and lznet only what comes before and after (`ChipNet` in `net.js`). `engine.js`
decides, and Settings, About says which one works and how fast:

- A chip first has to see in one known position what lznet sees there (`check.js`, `seen.js`; run
  `node mobile/engine/make_check.mjs` when a network changes), with 16-bit numbers or else with 32-bit ones, and in
  less than 300 ms a look. Otherwise the processor does the work, as before.
- `chip.js` remembers that on the phone. A page that takes too much memory is closed without a word, so every try is
  written down first, and after two that never ended the chip is left alone. Raise `RUNNER` there when `gpu.js` changes.
- It works a quarter, half or all of the time (Engine power Low, Normal, High) and rests in between.
- A chip that is taken away, as phones do with apps in the background, is asked again; what was asked is not lost.
- One slice of the work is on the chip and one waits, never more, each in one compute pass: Safari on iOS can stop answering
  without an error when it gets more (https://bugs.webkit.org/show_bug.cgi?id=311598). A chip that is silent for 12 s
  counts as taken away.

Chromium runs it without a graphics card, slowly, with `--enable-unsafe-webgpu --use-webgpu-adapter=swiftshader`.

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

While a computer with Lizzie is on, its KataGo does the work: Settings → Phone there shows a code, Settings → Use my PC here
scans it (`lib/jsqr.js`). `pc.js` opens a WebRTC data channel straight to the address in the code; the other end is
`featurecat.lizzie.phone` (see docs/MOD_NOTES.md). One JSON text per question, `{id, do, ...}`:

| `do` | What it asks | Answer |
| --- | --- | --- |
| `hello` | with `key`, first on every connection | `name`, `port`, `addresses` (kept, as they change) |
| `wake` | start the engine (only older phones ask; now it is a `search` of the empty 19x19 board, which no engine breaks on) | when it is ready |
| `search` | a position with `visits`; also `ownership`, `policy`, `profile`, `only` or `without` some moves | `winrate`, `lead`, `moves` (and what was asked for), for the side to move |
| `look` | what `profile` (`rank_5k`) would play (only older phones ask) | `policy`, `lead`, `ownership` |
| `turn` | the coach's opponent is to move: `level`, `handicap` | KataGo's own answer, shortened |
| `review` | the coach looks at a position: `profile`, `visits`, `seconds`, `ahead` | the same |
| `player` | `name` on Fox | `uid`, empty when nobody has that name |
| `save` | `game`, `day`, `title`, `sgf` | when it is written |
| `progress` | `answers` given here, `from` which of its own to send, `have` the mark of the package kept here, `update` to fetch and grade | `answers`, `count`, `more`, `busy`, `words`, `missing` (`nobody`, `ungraded`), and `packed` with its `mark` when there is a new one |
| `games` | the page of the player's games: `have` as above, and `act` for what was pressed there (`undo`, `date`, `side`, `alsoMe`, `noneOfThem`, `addFox`, `removeFox`, `removeFolder`, `take`, `opponents`, `depth`; `bring` with `files` of a name, a part in base64 and whether the file goes on) | `busy`, `adding`, `opponents`, and `games` with their `mark` when there is something new |
| `answers` | the same exchange of training without the package | `answers`, `count`, `more` |
| `players`, `person` | the list of players; one of them (`who`) | rows; the player with games and level |
| `record` | `game` by its number | `sgf` |
| `grade`, `stop` | grade the games of `who`; stop grading | at once, `progress` tells how it goes |
| `me`, `hang`, `takeDown` | "This is me" for `name`; hang the plate of `name`; take down `who`'s | at once |

Texts over 60,000 letters go in pieces, both ways: `+` and a part, the last one `.` and the rest.

An answer with `error` says what went wrong. Without the computer the phone uses its own networks; when it comes back,
an analysis that is still on moves over to it, of the board as of a whole game, and looks deeper there. Whoever presses
Analyze or Auto analysis has the computer looked for at once. Games wait in `outbox.js` until they were taken.

How the two find each other. Nothing is pressed or set up for it on the computer, which only has to be on and awake (on
Windows a helper without a window answers while Lizzie is closed, `gui/PhoneHelper`):

1. The phone knocks at the addresses in the code. At home, or where the router opened the port (UPnP) or Tailscale runs,
   that is all.
2. If that does not open within 0.7 s, `meeting.js` leaves a note at three public MQTT brokers, where the computer listens:
   the phone's ICE name, password and places. The computer answers with its own places and knocks at the phone's. Windows
   makes a rule against everything that comes in to Lizzie when its question about the network is closed or refused, and
   only an administrator can take it back; but every firewall and router lets in the answer to a packet that went out first.
3. If no straight way opens within 2.5 s of the answer, the talk goes through the meeting point (`Meeting.talk`).

Notes and talk are closed with AES-256-GCM under keys made from the secret in the code, and the topic is a hash of it, so a
broker sees neither whose they are nor what they say. What worked last time is tried first (`called` in the pairing).
The other side is `phone/MeetingPoints.java` and `phone/Reception.java`; both must know the same brokers.

## Battery

- Analyze stops by itself at the visits set for a move, and nothing runs while the app is hidden.
- The workers end after a minute without work; the sound device sleeps after 20 seconds.
- Nothing is drawn unless something changed.

## Fox

`h5.foxwq.com` answers a browser on any site, the lookup of a nickname does not: the computer does it. Without it the
phone needs the number of the account (the desktop's Fox Kifu window shows it behind the name) or a share link.

## Credits

[KataGo](https://github.com/lightvector/KataGo) by David J. Wu: networks and method. Font on the
candidates: Open Sans SemiBold, cut to the characters used, from `src/main/resources/fonts`.
[TeaVM](https://teavm.org) (Apache 2.0) turns the training tools into JavaScript; their fonts are the desktop's.
[jsQR](https://github.com/cozmo/jsQR) by Cosmo Wolfe (Apache 2.0) reads the code.
