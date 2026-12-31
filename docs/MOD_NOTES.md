# Mod notes (for coding agents)

Facts about this fork that are not obvious from the code. Read with [AGENTS.md](../AGENTS.md).

## Repositories and releases

- `origin` = PERILTHESKYWING/lizzie-mod (this fork). `upstream` = wimi321/lizzieyzy-next: **never push there**.
- `.github/workflows/sync-upstream.yml` merges upstream daily via `scripts/sync_upstream.py`. Only
  translation bundles, `CLAUDE.md` and `scripts/architecture_budget.json` conflicts are resolved
  automatically; anything else (or workflow changes) opens an issue instead. The original's papers and
  pictures stay out: `OWN_FILES` there (README, CHANGELOG, CONTRIBUTING ...) are never touched, and a document or
  picture the mod does not have is dropped. XIAO (2026-12-29): "remove the meaningless notes from the original one".
- Help → Update mod installs the jar that `publish-mod-jar.yml` builds from **`main`** on every push.
  Code that is not on `main` never reaches the user. The app reads the release `mod-latest` for it: keep that tag and its
  file names. It is not a download for people.
- Downloads for people: `downloads.yml` packs Windows, Mac and Linux once a day when the program changed and puts them on
  the release marked latest under the fixed names in `scripts/downloads.py`, which the buttons of `README.md` link to
  (`test_downloads.py` compares them). On a pull request it builds and publishes nothing. The Mac app is opened on real
  Macs there (`try_mac_download.sh`; both chips, macOS 15 or newer because of KataGo's Metal build). It is not notarized
  (needs a paid Apple account), so the front page shows "Open Anyway". The "Any PC" packages get a b18 network
  (`cpu_network.sh`): without a graphics card the default transformer manages 2 visits a second, b18 about 10.
  Some nights GitHub has no free Mac and gives the job up after 15 minutes ("not acquired by Runner", 2026-12-29 and
  30); that held back every download. So a missing part is taken over from the last release, whose text says what each
  file was made from (`<!-- made ... -->`, read by `plan`), and the later runs of the day (four in all) pack only what is
  missing. A scheduled run is red only when a download has waited for more than 3 days.
- Front page: words a beginner at English knows, short sentences, a picture for every step, the same facts in the alt text. The
  pictures are drawn by `node docs/readme/make.mjs` from `words.mjs` and the screens in `docs/readme/source`; it fails
  when words get smaller than 13 px on a phone. Sizes of the downloads are written there too.

## Pull requests

- Branch from `origin/main`, open a **draft** PR, wait until every check has finished, then mark it
  ready (`POST /repos/{owner}/{repo}/pulls/{n}/ccr/ready_for_review`).
- **Right before marking ready, merge `origin/main` into the branch** (`git fetch origin main && git
  merge origin/main`), push, and let CI finish again if anything came in. Conflicts are cheapest
  while you still know the change.
- **Never stack PRs** (base = another PR's branch): if the lower one merges first, merging the upper
  one lands in a dead branch instead of `main` (this happened with the Fox PR).
- **Do not add entries to `CHANGELOG.md` in a PR** (this overrides AGENTS.md here): add the entry as
  a new file `changelog.d/<branch name after claude/>-<topic>.md`, one new file per PR, never one from
  an earlier PR (see `changelog.d/README.md`). Almost every PR used to add a line at the top of
  `## Unreleased`, so every merge made the other open PRs conflict.
- **Do not edit `scripts/architecture_budget.json` in a PR and do not run `--tighten`** (this
  overrides AGENTS.md here). A PR only has to fit main's numbers. Two PRs that each tightened made
  each other conflict, and once merged a PR's lower number failed the next PR (main went red that
  way on 2026-12-11). Raise a number only on purpose, with the reason in the PR description.
  (`max_unlisted_file_lines` is not tightened: keep new files well under it.)
- `.github/workflows/keep-prs-mergeable.yml` (`scripts/keep_prs_mergeable.py`) runs after every push
  to `main`, every 3 hours and when a PR is marked ready. It folds `changelog.d` into `CHANGELOG.md`
  and tightens the budgets on `main`, then merges `main` into open PRs: ready ones whenever `main`
  moved past them, drafts only when they conflict. In CHANGELOG, `changelog.d`, this file,
  `CLAUDE.md` and the translation bundles it resolves a conflict by keeping both sides, but only when
  both sides just added lines; it keeps main's budget numbers unless the branch raised one. It
  pushes `Merge main into <branch>` and starts `ci.yml` on the branch (only that workflow: the
  path-filtered PR workflows do not run on its commit). So **before every push run `git pull
  --no-rebase origin <your branch>`**, and never force-push over that commit. Merge a ready PR only
  once the restarted CI is green.
- A `merge-conflict` label with a bot comment means it could not resolve the conflict (code, lines
  both sides changed, or `main` brought workflow changes that the workflow token may not push):
  merge `origin/main` and fix it by hand. The label goes at its next run (the next merge into `main`,
  or within 3 hours); your own pushes do not start it. A PR that merges cleanly but is behind a
  workflow change on `main` is just left as it is. An optional `PR_SYNC_TOKEN` secret (fine-grained,
  this repository only, Contents + Workflows write) lets it push workflow changes too, and its
  pushes start every PR workflow directly.
- Conflict hotspots, files most PRs touch (of 54 PR merges from 2026-11-20 to 2026-12-11):
  CHANGELOG 49, budget file 25, each translation bundle 19, this file 18, `LizzieFrame` 15, `Menu`
  11, `BoardRenderer` 9, `Lizzie` 7, `TopHeaderPanel` 6, `Utils` 6. In them: put new code in a new
  class and call it with one line; add translation keys and notes here next to related ones, not
  at the end of the file where every other PR appends; never reformat or reorder lines you did not
  change. Conflicts cannot be made impossible (two PRs can change the same line), only rare.
- CI sometimes fails on Maven Central `429 Too Many Requests` before any test runs: re-run the job.

## One feature, built once

XIAO (2026-12-26): "make the phone version update with the pc version so i dont have to spend 2 times the tokens to
build one feature". The phone app (`mobile/`) is made of the desktop's own classes, so **never write a phone version of a
feature and never tick "phone" off as later work**: build it once, in one of these places, and the merge to `main` brings
it to the PC (Update mod) and to the phone (its update pop-up) alike.

- A tool for the game on the board: a `StudyTool` that sees the window only through `StudyDesk`, opened by a method of
  `StudyHome`, with one line in `gui/StudyItems`. Both Train menus are made of that list.
- A drill: a `Drill` on `PracticeDesk`, with one line in `StudyHome.practiceWindow`.
- A page of Progress: a `ProgressPage` that lays itself out from `width` down to 340 px (`ProgressGamesPage` shows how:
  under `SLIM` it stacks), with a `ProgressNav.Place` and one line in the phone's `PhoneProgress.page`. Data that only the PC
  has is packed as in `gui/PocketGames`. The older pages have a phone layout of their own (`Phone*Page` in `mobile/logic`):
  something new on one of them is a method the desktop's `paint` calls and one call of it in the phone's `lay`.
- Anything else on the main window (board, toolbars, Grill Me's and the AI Coach's panels, settings): the phone has its own
  screen in `mobile/web/js`. Put what the feature works out into a class without `Lizzie.*` and call it from both
  (`phoneapp/Logic` is what the page can call). Whether the phone needs it at all is a question of its own.

What such a class uses comes along by itself: other classes, words (`DisplayStrings_en_US`), pictures and fonts, found from
their names in the code. It must do without `Lizzie.*`, `LizzieFrame`, threads that wait and `phone/`. The Phone app
workflow runs in every pull request that touches one of these classes; it says which class does not work on a phone and
who asked for it, opens every tool, drill and page at two phone sizes and fails when words are cut off, overlap or are
too small (pictures of all of it: the run's `phone-pictures`). So a green check is all the phone needs from a desktop
feature. At home (about two minutes): `sh mobile/logic/build.sh && npm --prefix mobile test && node mobile/test/phone/open.mjs`.

## Budgets and rules in practice

- `scripts/check_architecture_budget.py` counts **every line** of a budgeted file (comments and blank
  lines too), but `Lizzie.config/frame/board` references in **code only**. Offset new lines in hot
  spots by deleting commented-out dead code or `// TODO Auto-generated method stub` lines; offset
  references by passing dependencies in or folding repeated lookups into a local.
- Main's budgets are tightened automatically after each merge, so they equal the current counts: a
  PR cannot grow a budgeted file, only offset (see above), unless it raises the number on purpose.
- New user-visible strings go into all 8 bundles at the same position, translated.

## Local testing in a cloud container

- Use `LC_ALL=C.UTF-8`. `WorkDirectoryResolverTest` has two cases that fail only as root (pass in CI).
- Java there may not reach some hosts directly (`UnknownHostException`); fetch API samples with curl
  or Python instead. Xvfb emulates the GPU on the CPU, so video-memory gains do not show in timings.
- Smoothness was measured with a UI event-dispatch timer (frame times), JFR, and a fake KataGo that
  streams heavy `kata-analyze` output; set `auto-quick-analyze-on-load=false` in the test config or
  analysis stops at random. Compare against `main` in the same harness, several runs.

## Where the mod's features live

- Realistic themes: `theme/BundledThemes`, `gui/ThemedStones`, `gui/AreaScaler` (exact downscaling).
- 仙境 look (View → Appearance, `xianjing-style` in the ui config): a green valley in warm morning mist behind the
  window: rounded hills, a river, tiny pines. XIAO on the way there: the old white-and-blue lake was "cartoonish"
  (2026-12-23); black ink cliffs were "a bit too dark and looks like some haunted mountains" (2026-12-24); the app looked
  "lifeless", "like just a bunch of wood" (same day). So: nothing near black, no jagged rock or bare tree, nothing brown
  but the board, no big white or blue. `gui/XianjingStyle` holds the palette (paper, green lacquer, celadon, leaf green,
  gold, coral), the painting `assets/xianjing/misty-peaks.jpg` covered to the whole window so panels and toolbar strips
  show one picture, `frameBoard`, and `overrideTheme` from `Config.readThemeVaule`; `gui/XianjingToggle` is the menu
  switch. Built on the dark Apple-style chrome (`Config` turns `isAppleStyle` on with it, so configs saved with the light
  version come up dark). Every hook returns the caller's own colour while off. A window with its own palette takes the
  room's colours through `XianjingStyle.pick(own, room)`, and `room(colour)` turns the dark chrome's slate greys and teals
  into green lacquer and celadon. Since the same day the painting also stands behind the main window in every other look
  (XIAO: not a bunch of wood, "especially the background in the whole app"): `XianjingStyle.showsValley()` is true when
  neither the theme nor the player chose a background (`Theme.usesStockBackground`, `theme/StockBackground`: the bundled
  themes' plain grey and the brushed metal count as nobody's choice), and the side panels, graph, table, explorer and
  study tools take the green; toolbars, dialogs, candidate colours and the board's frame only change with `isOn()`. The
  picture is decoded on its own thread at start-up and scaled bilinear, as every step of resizing covers it anew. Raw
  pictures, the grading script (`calm.py`) and the palette are in the project files (`misty-mountains/`).
- Rendering: `gui/FrameBuffers` (partial buffer copies), `gui/ScreenFrame` (frame in a VolatileImage,
  changed regions uploaded), `gui/DirtyRepaint` (repaint decision; overlay-only repaints just show the
  frame), `gui/ImageBuffers`, `LizzieFrame.refreshAfterNavigation` (throttled side panels).
- Analysis cache: `analysis/AnalysisDiskCache` (append-only file, one owner thread, key = SHA-256 of
  stones + side to move + last 8 moves within a komi/rules/network namespace, value = the SGF `LZ`
  text) and `gui/AnalysisCacheController` (fills a game on load before quick analysis looks for
  missing nodes; saves on game switch, quick-analysis completion and exit). The namespace uses the
  game's own rules and the rule settings, not the rules KataGo reports: with a game opened at
  start-up that report sometimes never comes (the startup rules query gets superseded).
- Continue analysis: `analysis/ContinueAnalysisPlan` (main-line positions with no result, a stale one
  or under half the median visits; depth = median, 500..1,000,000) run as a whole-game deep analysis session on
  just those positions (`WholeGameAnalysisPlan.forPositions` still guards the whole main line);
  `gui/ContinueAnalysisAction`, dialog continue mode in `WholeGameAnalysisDialog`. Alt+B, toolbar,
  Analyze menu. `rules/InsertedMoveAnalysis` gives the nodes that `LizzieFrame.insertMove` replays
  their analysis back (stale = `isChanged` where the position or prisoners changed; nothing but the
  comment where the side to move flipped). XIAO (2026-12-11): Continue must redo everything from
  the change onward, so stale results count as missing there and in whole-game analysis
  (`BoardData.hasFreshPrimaryAnalysis`, deep pass only: the 32-visit quick pass leaves stale results so
  a stopped run still knows what is left); only the moves before the change keep their results.
  The stale mark is saved as a `stale=1` header token in `LZ`/`LZ2` (`SgfAnalysisPayloadWriter`).
  `LZ` header names are written without spaces (`rules/SgfAnalysisHeader`): "Whole-game deep
  analysis" in a header made every move reopen at 50% with PDA 1.5 (graph flat, live analysis
  replacing the results); old files are joined back on reading. Re-analyse only redoes stale or
  short moves; with none it asks, and yes marks the main line stale (`analysis/ReanalysisPlan`). Running analysis stops on
  a change of the rules in use only (`analysis/AnalysisRulesSignature`), not of any rule setting.
  Chinese name is 补全分析/補全分析: 继续分析 was already the live-analysis button and Resume.
- Graph and candidate visuals: `gui/CandidateGlow` (glow on each candidate's disc in its own hue,
  strength by visit share, best move full; halo clipped off neighbouring stones. XIAO rejected a wide
  single-colour policy aura under candidates: keep it on the point), `gui/CandidateLabels` (fewer number rows on small boards), `gui/WinrateGraphMotion`
  (marker glide, draw-in, playhead only while gliding), `gui/WinrateGraphStyle` (curve strokes, fill,
  label backdrops on the background layer with the curves cleared under them), `gui/WinrateMistakeDots`;
  switches in `gui/VisualEffectsMenuItems`. Frames run on one-shot Swing timers only while something
  moves. Graph hit tests need blank pixels on the curve layer and no guide line at a still current move.
- Sound: `util/SoundMixer` (one line shared by all sounds, fixed fill, survives device errors). The
  maintainer's Windows PC/speakers go quiet after about a second without sound and cut off the
  attack of the next click (Windows itself playing Stone.wav after silence sounds just as muffled).
  So the line plays a 25 Hz hum (`KEEP_AWAKE_DBFS`, -48) from start-up (`warmUp`) and for 1 min
  after the last sound; any mouse movement in the app (AWT listener from `Utils.installSoundWake`)
  restarts it (`wake`, throttled) so it runs ahead of the next stone. Measured on that PC with a browser test
  page: silence, -84 and -66 dBFS failed; -54 and -42 dBFS worked. Do not lower the level below -54,
  and do not go back to closing the line between sounds (PR #42) or to a stream of zeros (PR #40):
  neither helped.
- Start-up: `analysis/EngineLaunchPrewarm` replays the autoload engine's previous launch (stored
  in `<workdir>/engine-launch.json`) from `Lizzie.main`; `Leelaz` adopts it at `startOrAdopt` only
  when argv, folder and env delta are identical.
- Unzipped networks: `analysis/UnpackedNetworkCache` (hooked into `EngineLaunchPrewarm` for both the
  pre-start and the normal start, and into `AnalysisEngine` and `HumanSlAnalysisRunner`) swaps
  `-model`/`-human-model` `.bin.gz` for a copy in `<workdir>/network-cache` whose length and CRC-32
  match the gzip trailer (about 0.6 s faster per b18 start on Eigen). The prewarm store keeps the
  settings argv, not the swapped one. Only CUDA, OpenCL and Eigen (read from `katago version`, run
  outside the cache lock with output to a file): TensorRT checks its plan cache against the SHA-256
  of the network file. Copy paths are ASCII (Windows ANSI argv) and relative only when the engine
  folder is its own real path; through a link they are absolute (Linux/macOS resolve `..` from the
  link target, Windows from the link path). Wrapper launchers (`CommandLaunchHelper.isIndirectLauncher`)
  are skipped. `apply` returns a callback for the started process: a non-zero exit within 10 s
  turns copies off for that program for the session. `startOrAdopt` hands the diagnostics capture
  the launch as really started (the adopted pre-start's swapped argv included).
- Windows JVM: `update/LowPauseGc` adds generational ZGC to the launcher config once.
  `update/StartupClassCache` (run after it, same thread) dumps the runtime's base CDS archives
  (jlink runtime ships none, so `-XX:+AutoCreateSharedArchive` needs them; ZGC maps
  `classes_nocoops.jsa`) and adds AutoCreateSharedArchive with `$APPDIR\lizzie-classes.jsa`.
- AI Coach buddy Clawd: `gui/ClawdSprite` (pixel art, poses), `gui/ClawdMotion` (moods and reactions
  as pure timelines), `gui/CoachClawd` (component: one single-shot timer that wakes only when the pose
  changes), `gui/ClawdSetting` (`ai-coach-clawd` in the ui config; switch in the coach setup).
- The AI Coach's opponent (`docs/ai-coach.md` has the measurements): `training/CoachLevel` + `HumanSlPlaySettings` (each
  level plays the HumanSL profile of its own Fox rank with a light PiKL; measured on 380 real Fox games, so do not go
  back to weaker profiles sharpened by a low temperature, nor cut the rare bad moves of kyu levels: real kyu players make
  them), `analysis/OpponentTurn` (one search per move, human network at the root only: exploring with it inside the tree
  made a move several times slower), `opponent/` (playing styles, no `Lizzie.*`: a style only says how much it likes each
  move, `StyleWeights` keeps good moves and mistakes at the rank's odds so the strength stays; a new style is one class
  plus one line in `OpponentStyles`), `training/Lesson` (how many of the rank find a good move and what missing it costs:
  the Teacher style looks for such positions, the coach panel calls them hard spots). XIAO (2026-12-23): "humansl is
  lacking a lot".
- Clawd on the main window's toolbar (`perch-clawd` in the ui config; View → Appearance switch, right-click hides):
  `gui/ClawdPerch` (component on basePanel layer 5, one single-shot timer, judges a single forward step after 350 ms of
  no stepping, waits up to 2.5 s for analysis, big reactions at most one per 3 s), `gui/PerchWatch` (pure: blunder >= 15
  points, only move >= 10 points ahead, capture >= 3 stones, pass, game end), `gui/PerchMotion` (every act as a pure
  timeline; pastimes after 20 s idle, one per 40-90 s; dozes after 4 min), `gui/ClawdKit` (props drawn as char grids),
  `gui/PerchSpace` (rightmost free stretch among the strips' controls). Critic rounds: the seal is cut with 上 (a frame
  read as a target), and the cloud is only drawn once he stands on it (cut off by the floor it read as a dotted outline).
- Live games: `gui/YikeLiveDialog` + `gui/LiveMatch`/`LiveMatchRenderer`/`LiveUi` (cards);
  Fox: `fox/FoxWatchProtocol`, `FoxLiveWatcher`, `FoxWatchedGame`, `gui/FoxLiveDialog`.
- Fox live uses Fox's own anonymous share-page protocol (`wss://wss.foxwq.com`). The live-game list
  needs a login: do not try to get around that. Test fixtures in `src/test/resources/fox` were encoded
  with protobufjs from the share page's schema; keep requests byte-identical to them.
- Grill Me (training on the game's own blunders): scoring, picking and round state in `training/Grill*`
  (pure, tested); the round on the board in `gui/GrillMeController` behind `GrillMeHost`
  (`LiveGrillMeHost` for the app); `gui/GrillMePanel` docks right like the AI Coach
  (`DockedSidePanels`); Clawd's moods and reactions there come from `gui/GrillClawdCues` through `CoachClawd.show`.
  Toolbars saved before it existed do not show its button; the link under the
  blunder list (`GrillMeLink`) is always there. Screens are checked with a headless render harness
  plus critic agents, against the taste rules (no gradients, glows or pulses).
  The panel stands on a painted backdrop (`GrillScenery`, `assets/grill-me/misty-pines.jpg`: green hills in warm mist and
  two cranes in a river, which stay in view under the cards) with flat green cards in `XianjingStyle`'s colours, Alegreya
  Sans (OFL, `fonts/`, via `GrillMeStyle.font`) and drawn icons only (XIAO: emoji icons look AI-made; no small words).
  Text never lies on the painting: it is on a card or on the solid band across the top (`paintHeader`). Until 2026-12-23
  it was a bright fairyland with white cards, Fredoka, stars and confetti: XIAO called that cartoonish, so a verdict is
  now a coloured edge on its card, a perfect answer draws an ensō round its badge, and a round earns up to three white
  stones.
  Settings live in `GrillMeSettings` (`grill-me-hints` off by default, `grill-me-clawd`
  apart from the coach's `ai-coach-clawd`, `grill-me-popups`, `grill-me-roast`). The pop-up is
  `GrillPopup`: a dark card in the layered pane at layer 14 that never takes the mouse; its lines
  are in `GrillQuips` (keys `GrillMe.quips.*`, `|`-separated). With Clawd on, it covers the board
  and plays a `ClawdScene` (pure timelines: SLASH, PEEK_UP, PEEK_SIDE, KNOCK, PLAY_STONE; props
  such as the pixel sword in `ClawdProps`), repainting only what changes; the header Clawd hides
  meanwhile. XIAO asked for these "fourth wall" scenes instead of a title, flame and signs in the
  header (2026-12-10). A PLAY_STONE request plays as one of five ways (`ClawdStoneScenes`: toss,
  PLACE_BY_HAND from across the board, CATAPULT from the far bottom corner, CLOUD_DROP, DUNK),
  picked by `GrillPopup` among the ones whose `fits` holds for the point, never the last one
  (`playing()` is the way chosen; `content().scene()` stays PLAY_STONE). All land at
  `ClawdScene.LAND`; catapult, cloud and reaching arm are cell art in `ClawdRigs`. XIAO
  (2026-12-10): one stone animation gets boring, and each must make sense for the point.
  Points on the board come from the grid `GrillBoardMarks.paint` last saw. See
  follow-up plays the best move's PV as numbered stones (`GrillMeController.followUp`). Fights
  (`training/GrillFight`, no model of its own): a move belongs to the fight when it is within 2
  lines of its `Area` (points played plus every group they touch) or is a trip away that the
  engine's line answers on the spot and then comes back (ko threats); it goes on only while every
  well-searched move elsewhere loses 3% (1.5 points when decided). XIAO (2026-12-10): a far tenuki
  can belong to the fight, so judge connection, not distance; 4 moves was too few, play the whole
  variation out (now 12).
- Study tools (Train menu, `gui/StudyMenu`): `study/` (no `Lizzie.*`) holds one shared KataGo analysis engine with the human
  network next to its own (`StudyEngine`: starts at the first question, 12 at once, stops after 4 min idle; the board's
  engine is never touched; started by `analysis/StudyLaunch`, since the AI Coach's own way of starting it, one position at
  a time and 19x19 only, breaks KataGo without a word at the first question about another board: on 2026-12-27 the phone's
  first question did just that; an engine that answers nobody while a question runs out of time is replaced), immutable
  queries (`StudyQuery`), `HumanLens` (what a rank or `proyear_` plays; kept in
  `<workdir>/study/human-views.jsonl`) and `GameMoves` (main-line moves with their loss from the game's own analysis).
  `gui/StudyHome` is all `LizzieFrame` holds: `StudyPanel` (docked column, one `StudyTool` at a time) and the tools, which
  see the window only through `StudyDesk`. Look: `StudyUi` (Barlow Semi Condensed, OFL, few large sizes, the wood tone as
  the only accent), `StudyButton`/`StudyColumn`/`StudyMoveRow`; motion only through `StudyMotion`, one shot at a time.
- How hard was it? (`gui/HowHardTool`, `study/GameStudy`, `study/Difficulty`): a mistake (2+ points in an undecided game)
  is a Slip when 45% of the player's rank find a move within 1 point of the best, Stretch from 12%, else Beyond, and
  Unclear when the network's favourite has under 6%. A Find is a move the rank plays under 5% of the time that beats its
  usual move by 2+ points. "To 2d" lists up to 5 moves where the next rank plays something else (20%+) worth 2+ points.
- How big is it? (Train menu, `gui/WorthTool`, `study/Worth`, `study/Tenuki`, `study/Region`): the player answers first,
  then the numbers show. An area's size is the ownership difference between the player moving first there and the opponent
  moving first (deiri, as players count), sente when leaving the move unanswered costs 1+ point; candidates are the
  search's moves plus what either side's raw policy wants, since a search alone spends every visit on one or two areas.
  "Can I tenuki?" compares the best answer near the last move with the best move elsewhere and plays out what happens
  after leaving it. `study/PointLoss` finds where a mistake's points went (ownership after the best move against after the
  move played), drawn by `gui/StudyBoard`, the one layer every study tool draws over the board: areas are green or red
  with a dark edge and chosen tags light text on a dark plate, since the wood accent is lost on a wooden board.
- What would they play? (Train menu, `gui/AgesTool`): the human network's first choices on the board's position as
  `proyear_1850/1935/1990/2015/2023` or as `rank_15k` to `rank_9d` (`HumanLens`), checked once with KataGo; a chosen
  player's moves are drawn with their share, and "Play on as ..." follows its favourite moves for 12 plies.
- Next critical moment (Train menu, Alt+Down / Alt+Up; `study/CriticalMoments`, `StudyHome.critical`): the next main-line
  position whose best move is 3+ points and 5%+ better than the second and is not one KataGo's instinct plays 70% of the
  time (taking back a stone). Think first (`gui/ThinkFirst`, `think-first` in the ui config): the engine's moves stay
  hidden for 5 s in every new position, through `WholeGameAnalysisResultView.isHidden` like Grill Me. `gui/StudyCaption`
  is one line at the foot of the board (`StudyHome.say`), for things a tool says once; it never takes the mouse.
- Practice window (Train menu, `gui/PracticeWindow`): its own board (`PracticeBoard`) with a column of drills (`gui/Drill`,
  one at a time; the window's list in `StudyHome.practiceWindow`), headless questions in `practice/`. Games come from
  `GameShelf`: the Opening Explorer's library, or 61 of Shusaku's (`resources/practice/classics.txt`) without one. Read
  ahead (`ReadingFinder`: moves played close together in a real game, then captured stone / liberties / alive or dead /
  next move) grows with `Staircase`; count, sente or gote and weakest group (`QuestionDrill`, `Questions`) ask KataGo and
  only take positions where the answer is clear. Every answer of every drill goes into one append-only
  `<workdir>/study/answers.jsonl` (`study/AnswerLog`); numbers about progress are counted from there.
- My Fox games (Train menu, `gui/MyGamesTool`/`MyGamesHome`, `mygames/`): the player writes their Fox name once
  (`study-fox-name`); finished games arrive through the explorer's Fox import (public, no login), are analysed by the study
  engine (120 visits a move, `GameAnalysis`; it waits while the board is taken or live) and kept in `<workdir>/study/fox`.
  A card (`gui/StudyCard`) says when one is ready; its button starts Grill Me on the game's biggest mistakes only.
- Old mistakes (practice window's first drill, `gui/ComebackDrill`, `comeback/`): the biggest mistakes of the player's Fox
  games come back 7, 30 and 90 days later, five a day, turned and with the colours swapped (`StudyQuery.turned`) so the
  position has to be read again; after a right answer the board cuts to the old game. A miss starts the waiting over.
- The phone app (`mobile/`, its own README; published to GitHub Pages by every merge to `main` that touches it) can use
  this computer: Settings → Phone (`gui/PhoneHome`, `gui/PhoneDialog`; `phone-link`, `phone-link-away`, `phone-link-always` in
  the ui config) shows a code, and then the phone's analysis, its bots and its saved games come here. `phone/` has no `Lizzie.*`: a
  web page on https may open nothing but a WebRTC data channel to a computer without a certificate, so `PhoneLink` is the
  computer's end of one in plain Java on one UDP port with one owner thread: `Stun` (answers only who knows the code's
  password), `Dtls` (the JDK's, with the certificate of `PhoneIdentity`, whose fingerprint is in the code), `Sctp` (one
  channel agreed on beforehand). The phone writes the SDP answer itself from the code.
  `PhoneIdentity` lives in the system's credential store (`analysis/remote/PhoneVault`), never in the config; a locked
  store is never written over. `HomeRouter` asks the router by UPnP to let the port in from outside for an hour, again
  every 30 minutes; without that, or when the provider shares one address among homes, Tailscale on both devices works
  (its address is in the code too). `PhoneQuestions` asks the study tools' engine (`StudyEngine`), never the board's, and
  checks every position first, since KataGo stops at some it cannot make sense of. `PhoneGames` writes SGF files to
  `<workdir>/phone-games`: the id at a file's end finds it again, and deleting on the phone leaves the file. New
  questions go into `PhoneQuestions` with an answer for phones that know less: phone and computer update apart.
  Without the computer the phone's own chip runs the networks (`mobile/web/engine/gpu.js`, WebGPU), or its processor; what
  it is at when the computer comes goes over (`Analysis.arrived`). What the phone does here is in `logs/app.log`: `phone/`
  logs under `LogCategories.REMOTE`, as INFO of a class's own name is not written there.
- The phone works whenever the computer is on (XIAO, 2026-12-29: "it only works when pc is open and lizzie on pc is open
  too, which is very troublesome. make it so all updates, progress, ai can run as long as pc is on"). `gui/PhoneHelper` is
  Lizzie without a window (`--phone-helper <workdir>`): Windows starts it at sign-in (`update/AtSignIn`, the user's own Run
  key, no administrator), Lizzie starts it when it is missing (`gui/PhoneTurn`). It is the same exe on purpose: Windows'
  firewall has its rule for it already, another program would bring up the question again. Who answers is settled by file
  locks in `<workdir>/phone-helper` (`phone/Turns`), which the system lets go of however a process ends: the helper waits
  while a window is open and gives way within half a second (the phone is back after about 3). It lives for one turn and
  then starts the next one, so settings and version are always those of the day, and it reads the config only while no
  window is open. `gui/PhoneService` holds what it does; whatever new thing the phone may ask of `LiveStudyDesk.home` goes
  in there, too, and must not need `Lizzie.frame`.
- The helper's Java is small (`update/BackgroundLizzie`: serial collector, about 100 MB) through `_JAVA_OPTIONS`, as the
  launcher takes its options from the window's config. The process Windows starts has no such environment, so it starts a
  small one and is ended hard by it: a normal exit would write `lizzie-classes.jsa` with the helper's few classes, and the
  window would start slower. New builds: `gui/QuietModUpdate` looks once an hour and when a phone comes, and restarts the
  helper when the phone was quiet for 2 minutes; a build that does not start is taken back, one the user went back from
  (`mod-update-skip.txt`) stays away. Looking into opponents waits until nobody touched the computer for 5 minutes and no
  game or film fills the screen (`util/ThisPc`). Before Lizzie becomes a version that may not know the helper (Restore, the
  full installer) the Run entry goes, or that version would open a window at every sign-in. Its log is
  `<workdir>/phone-helper/logs/app.log`. To try it without the packaged app: `-Dlizzie.background=true`.
- The phone gets in without any click on the computer (XIAO, 2026-12-27: "the phone cant connect ... i closed a popup for
  the first time on the pc, can u make it NEVER happen again", "i dont want to have to click anything on pc"). Closing
  Windows' question about the network leaves a rule that blocks everything coming in to the exe (for UDP and TCP, by its
  path), and XIAO's account is no administrator, so Lizzie can never take it back. So never rely on packets that come in
  first. A phone that does not get in leaves a note at a public MQTT broker (`MeetingPoints`: three of them, over TLS, one
  owner thread); `Reception` (on the link's thread) answers with this computer's places and knocks at the phone's from the
  link's own port (`Stun.knock`), and the answer to that comes in whatever the rules say (measured on XIAO's PC inside
  Lizzie's exe with both rules on: 6 of 6). `Outside` asks a public STUN server how the port looks from the internet. The
  phone's address at home is hidden behind a `.local` name; when Windows does not know it and both are behind the same
  public address, the computer knocks at each neighbour of its own network. Where no way opens, the talk goes through the
  broker (`Talk` is what both ways share). Everything there is closed (`Seal`, AES-256-GCM, keys from the code's secret,
  fresh ones for each talk) under a topic that is a hash. `phone-link-away` off means: no public server is asked for our
  address, nothing outside the home is knocked at, no talk through a broker. Tests go to a broker of their own (`FakeBroker`,
  `PhoneHost.alone`), never to the public ones.
- The phone's training tools are the desktop's own classes, compiled to JavaScript (`mobile/logic`, see `mobile/README.md`
  and "One feature, built once" above). `mobile/logic/classes.mjs` finds them, starting from `phoneapp/Logic`; a file in
  `mobile/logic/src/featurecat` takes the place of the desktop's file of that name, and what is missing of Swing goes into
  `mobile/logic/src/page`. What only thinks in the AI Coach was split off for it:
  `analysis/OpponentPick` (the move, from one answer of KataGo), `analysis/HumanSlAnswers`, `gui/JudgedMoves` (the ratings;
  `MoveReviewer` asks for them), `gui/CoachGame` (what `CoachPanelState` reads of a game). `phone/CoachQuestions` asks
  KataGo for the phone's coach with the settings of its level.
- Progress on the phone (XIAO, 2026-12-25): this computer stays the one that has the games. `gui/ProgressForPhone` (one
  thread of its own, a `ProgressFeed` of its own that rests after 10 minutes without a question, texts and plates as in
  the window) answers what `PhoneQuestions` passes on; `progress/Pocket` and `PocketPlayer` pack a player's progress as
  the pages need it. Opening Progress on the phone only reads; fetching and grading start when Update or Grade is pressed
  there. Training goes both ways (`AnswerLog.since`/`take`, by the line's number, each answer once). The Games page is the
  desktop's own on both: `gui/GamesForPhone` packs it (`PocketGames`) and does what is pressed on the phone, kifus arrive
  in parts (`mobile/web/js/bring.js`), and a change made from the phone does not make the PC read its library again. The
  older pages extend the desktop's `Progress*Page` classes: after renaming or moving something in them, the Phone app
  workflow says what `mobile/logic/src/featurecat/lizzie/gui/Phone*Page.java` still calls by the old name, or does not
  show. `StudyHome` and `StudyDesk` are compiled for the phone and must not import `phone/`; `LiveStudyDesk.home` puts
  them together.
- Grill Me's first answers go into the drills' answer log too (`GrillMeHost.answered`, `gui/GrillRecord`, kind "grill").
- Ask why (Train menu, `gui/AskTool`): a click on the board plays that move for KataGo (`ask/WhyNot`: points lost, the
  answer, groups that live or die, areas that change hands with their points) without a language model. Lines stop where
  the search goes on elsewhere (`study/LocalLine`). With the AI Commentary's model set up, a question in words goes
  through `ask/AskAi`: the model names moves to try, KataGo tries them, and only sentences tied to a tried line are shown
  (`NothingShown` otherwise); each sentence plays its line.
- Proverbs (Train menu, `gui/ProverbTool`, `proverbs/`): 20 sayings, each a pure test on the shape of a mistake (`Shape`,
  `Proverb.of`), so nothing is claimed that is not on the board; at most 5 a game. Opening a row plays the mistake and the
  answer that punishes it (`GameMoves.line`, cut by `LocalLine`). `ProverbBook` (`<workdir>/study/proverbs.jsonl`) counts
  in how many games each came up.
- Highlights (Train menu, `gui/HighlightsTool`, `highlights/`): `Reel` picks a game's 3 to 5 big moments (`Moment`), `Scene`s
  follow one another as a film (`gui/ReelPainter`, zoomed on the fight, a frame with the better move after each mistake)
  that plays in the panel; Copy film puts it on the clipboard as an animated GIF (`GifWriter`, no library; `DesktopOutlet`
  offers the file and the picture), Save film asks where.
- Boss fights (Train menu, toolbar's Fights; `gui/StudyHome.bossRoom`; XIAO, 2026-12-27: "there should be boss fights, all must make
  sense, good ui design, beautiful animations, even cutscenes"). `boss/` has the rules (no Swing, no `Lizzie.*`, no waiting): eight guards on
  Lanke Mountain (`Boss`), one mountain is one rank (`Climb`, counted from the answer log, kind "boss"), the summit opens when the seven were
  beaten. A `BoardFight` starts at a `Challenge` (a position of a real game) and its `Terms` say what wins: Tiger (save your group), Dragon (kill
  theirs), Monkey, Tortoise, Rival (a game you lost, from before the move that lost it: `RivalFinder`), `Mirror` (your ghost's habits),
  Immortal (`ImmortalStones`: 9 stones at 3 dan, one fewer each rank). `TailFight` is the Fox: nine moves people of your rank fall for, a third of
  them honest (`TrickFinder`, first the player's own old mistakes). The bar only moves when the player's stone lands, "open" is what the boss just
  gave away; a verdict is looked at again with 4 times the visits. In a fight for a group both sides are only asked about moves within 3 lines of it
  (`Near`, not while a ko is on): asked about the whole board, KataGo left the group for something bigger and then said it lived, so the boss played
  in other corners and the bar rose for blunders (a strong player as critic, 2026-12-28). So the bar says what happens if the boss attacks now. The
  player has to get their way with three quarters of the stones (`Reading.life`), for 3 of their moves (`Terms.hold`). What was tried before: the life
  that is left if the player looks away once after KataGo's best move jumped between 8% and 85% with every threat. The boss plays like its rank
  (`Replies`), never like KataGo but on the high summits; Tiger and Dragon draw from the search's moves at the group, and no guard makes a blunder of
  8+ points that under 30% of the rank make. The card (`BossWords.blow`) never praises a mistake nor scolds the best move.
- Starts of the boss fights: `ChallengePool` looks for them in the player's own games while the mountain is open (`ChallengeFinder`: a group whose
  life hangs on who moves first and the game on it, and not when over 60% of the rank find the first move; even quiet games for Tortoise and Monkey), next to those in `resources/boss/challenges.jsonl`,
  `rematches.jsonl` and `tricks.jsonl` (from Shusaku's games and games of the human network; `ChallengeFarm`, `BossBench` in the tests make and
  play-test more with a real KataGo): a start's `chance` is how many of 100 players of the rank win it, by four games of the human network; over 72 of them
  it won 74% of the fights for a group and 44% of those for points. The pool hands out the most even ones first.
- The boss's picture is the bar (`BossFigure.Mood`): the Dragon lies in the river, the Tiger comes nearer on its path, the Fox has as many tails as
  offers are left, the Tortoise is ahead on its bridge until you caught up, the Monkey steps back, and round Rival, Mirror and Immortal rises the
  mist that takes them at the end (`GuardFigure.Shows`; each has an act of its own at the first meeting, `GuardFilms.Entrance`). `BossFilm` is a cutscene as a pure function of its moment (skipped by a click that never plays a stone);
  `BossTales` says who has which. Mist does the moving (`BossMist`, `TigerFigure.bank`): nothing cut out ever slides or walks. In a film
  something on the board has to happen: the dead group turns into the dragon and swims home, the last stones come down as they were played.
  Paintings and cut-out figures (`assets/boss/`) come from an open image model on a CPU; prompts and
  scripts are in the project files (`boss-fights/art/`: `cut3.py` for pale figures, `mist.py` for the mist; `put.sh` says how each was made).
- Quiet music (Train menu and Settings, off by default; `music/`, `gui/StudyMusic`): plucked strings made as they play
  (`Composer` picks notes from the game's tension, `Pluck` a Karplus-Strong string, `Room` a small echo); it keeps its mood
  while an answer is hidden. It is silent while the app is not in front. XIAO (2026-12-31): "the silent gaps in the sound are
  too much and long" (it was silent 61% of the time, up to 7 s in a row), so low strings go on under the melody and through
  its breath; `MusicTest` allows no second without a note. It has its own audio line, not `SoundMixer`'s, so the stone
  clicks keep their timing, with the same 25 Hz hum under it so XIAO's speakers do not cut off the next note.
  Without a sound device it asks again once a minute.
- Settings → Play sound (`gui/SoundSwitch`, `play-sound`) is the switch for everything that can be heard; whatever new thing
  makes a sound asks it. XIAO (2026-12-31): "the sound still lays when i deselect it and even after restart": it silenced the
  stones only and the music went on. `gui/SoundMenu` has the music's own switch right under it; ticking the music while all
  sounds are off brings them back, and switching all sounds off unticks the music, so no row ever hides what will be heard.
- Puzzles, Three minutes, Guess the move (practice window; `practice/Puzzle*`, `gui/PuzzleDrill`, `RushDrill`,
  `GuessDrill`): a puzzle is a position of a real game with one good move (the next one 3+ points worse, or 2+ when 10%+
  of the win hangs on it) that KataGo's instinct and the human network at some rank miss; its rating is the rank where
  half find it (1d = 2000, 75 a rank), and the player's own rating moves with every first try (`PuzzleRating`).
  `PuzzleFinder` searches a second time without the best move where that one took every visit, or the clearest puzzles
  look like ones where nothing else was tried. `PuzzlePool` mines more from the player's games in the background,
  one per game and right move, next to those in `resources/practice/puzzles.jsonl` (added there, they join the pools
  players already have): games the human network played with itself at 9k to 7d and Shusaku's
  games, checked with b18 at 400 visits (no other real players' games in the repository). On the practice board a circle
  in a stone is the last move, a red ring what the player tried, a green ring what is right.
- Guess the next move (Train menu, `gui/GuessTool`): in a live or an opened game the engine's moves stay hidden, a click
  is the guess, and when the move comes both are compared with KataGo. While a live game is on the board `gui/LiveAlerts`
  shows a card at a decisive moment (`study/LiveMoment`: one good move, or the last move lost 4+ points; never before
  move 20), at most every 8 moves, and marks the task bar; "Not in this game" ends it.
- Your ghost (Train menu, `gui/GhostTool`, `gui/GhostHome`, `ghost/`): no network is trained. `PlayerHabits` learns the
  player's openings (position by position), corner patterns and shapes from their games, with their opponents as the
  measure of what is usual, and changes the odds the human network gives each move at their rank (`Ghost.guess`).
  Always judged on games it never saw (log-loss of the player's moves; 2026-12-31): from 9 dan up only the positions
  help (16 professionals +0.0072 ± 0.0025, a Fox 9 dan +0.0055 ± 0.0023; shapes nothing, corners -0.0032), so such a
  ghost keeps to its openings (`GhostMaker`); from 8 kyu to 4 dan all three help, together +0.068 ± 0.031. Later in the
  game habits add little, so do not promise more than "openings and shapes". A move is a Habit when the ghost plays the
  same 2+ point mistake, Better or Worse when it differs from the ghost's choice by 2+ points (`GhostStudy`). In the AI
  Coach it is one more `OpponentStyle` (`GhostStyle`), offered once a ghost was made. The game on the board is never
  learnt from. The player's own ghost learns from `MyGames.all`: up to 2,000 games, the older ones fetched one a second
  and kept unanalysed (`MyGame.State.OLDER`). A finished game against it goes into the answer log (kind "ghost").
- The ghost is as strong as its player (XIAO, 2026-12-31: "exactly at the same strength as the copied player", "able to
  learn from more than 500 games"). `GhostTrial` takes one move of a real game: what the player's move lost, and what the
  ghost would lose on average at 15 lambdas, thought with one search and judged by another (judged by its own search
  every choice looks good). `GhostMatch` finds the lambda with equal losses, for opening, middle game and endgame each,
  since at one lambda for all a professional's ghost lost twice as much in the opening and less in the endgame
  (`training/Reading`); a player who loses more than their rank played blindly gets the next lower rank. `GhostMeter` does
  that with the study engine while the tool is open (100 moves for a first number, up to 1,000 of the newest 100 games)
  and keeps each move in `<workdir>/study/ghosts/<name>.jsonl`. Until 100 are known the ghost is its rank and the
  settings say "about". "+1" is 11% fewer points lost (2,542 Fox players in `data/strength_calibration`). The phone has
  no meter (too many searches for a battery): there a ghost keeps the strength of its rank.
- Tried for the ghost and left out, each on games it never saw (XIAO: "test every idea seperately to delete the ones that
  dont work"): a player's taste between equally good moves by named shapes, and by what the network sees (+0.0007 ±
  0.0005); the points a player pays for what they like (3,000 moves of ten professionals: -0.008 ± 0.003; what a move
  costs matters, +0.021 ± 0.005, but to all of them alike, and the lambda has that already).
- Houses (Progress → Houses; `house/`, `gui/ProgressHousesPage`, `HouseMap`, `HouseScale`, `HouseCrest`; XIAO, 2026-12-31: "like in fiction,
  harry potter type, so different players belong to different houses by measuring their playing style"): Wind goes far
  from the last stones, Fire stays close, Forest builds high, Mountain low (Sun Tzu's banner; tiger, dragon and tortoise
  are Titles already). `Manner` reads both numbers from the first 100 moves of a record, without KataGo (100 for
  everybody, as Fox records may be cut there). Of the habits tried these two came back most surely in other games of the
  same player (reliability with 100 games: 0.74 and 0.84 for professionals, 0.97 both for kyu players); a taste between
  equally good moves did not. Reach follows the rank (10 kyu -0.94, professionals -0.45) and fashion changes every year, so a player
  is measured against `Usual` for their level and against the others in the library in the same years. The level is the
  rank written in that very record (`Usual` was measured by those), not today's estimate: with one level for all their
  games, somebody who got stronger changed houses for it, and professionals taken for 9 dan amateurs all went to Wind.
  Only a 9 dan outside of Fox can be either, so there the estimate decides and its doubt widens the house's. The next 100 games
  give the same house in 70% when `Sorting.isSure`, in 45% when not (chance: 25%). A style lasts about a year: the newest
  200 games decide, older blocks are the "houses over time". `HouseRegister` (`progress/houses.txt`) keeps the player in
  their house until the games speak against it, and lets them choose while two fit. Everybody else between two houses gets a
  pale crest, a ring for a dot and "Between Wind and Forest": never show such a house as a fact. The four crests lie in one sheet
  (`crests.jpg`, `crests-mask.png`, the order of `House`); prompts and scripts are in the project files
  (`progress-window/art/crests/`).
- Exact tsumego solver (`tsumego/`, headless, no `Lizzie.*`): `TsumegoPosition` (region = stones' box plus a margin only
  where the defender touches it; outside is attacker wall), `SearchBoard` (cropped padded board, Benson life, dead zones),
  `ProofSearch` (df-pn, weak proof numbers, ko threats as per-side counters in the key), `TsumegoSolver` (sweeps the ko
  threat balance -3..+3: clean kill, ko with threats needed, seki, life), `TsumegoReport` (wording). The main menu's
  Tsumego menu (`gui/TsumegoMenu`, also the toolbar's Tsumego button as a pop-up) holds Solve (`gui/TsumegoSolveDialog`,
  Shift+E, 30 s limit, main line as a branch), Create and Capture from screen. XIAO (2026-12-15) wanted solver and creator
  as features of their own, so the old tsumego frame (`TsumeGoFrame` + `rules/Tsumego`, fixed ko threats that scored
  approach kos (缓气劫) like clean kills) was removed; its `TsumeGoFrame.*` strings and `tsumeGo*` config keys stay unused
  for now (upstream sync). Big open shapes (15+ empty points) often stay unproven by df-pn alone.
  `TsumegoReferenceTest` checks the search against plain minimax on random small corners: keep it passing when adding
  pruning (a looser own-eye rule once skipped false eyes and connecting moves, giving false life).
- Ko threats in the solver: "unlimited" is `ProofSearch.MANY` (6) and counts down like any number. A counter that never
  went down made every retake repeat the position with the same counts, so superko stopped the side with threats from
  retaking and kos came out as clean kills. `TsumegoReferenceTest` compares `solve` with a fresh search per threat
  balance; `koSeen` is only trusted per table epoch (`TranspositionTable.nextEpoch`).
- Tsumego creator (`tsumego/TsumegoCreator`, Black always to play, kill or live): `CornerSeed` sketches, the creator
  keeps the best-looking of 24 that pass `contained` (the defender visibly shut in: an empty point next to two attacker
  stones, or one on the first line, counts as closed), solves it in the stones' box with the outside given to the
  attacker but opened one line behind every gap the defender can push into (`TsumegoCreator.region`,
  `TsumegoPosition.openedAt`: a critic found kills that only worked because the box closed a gap), rejects defenders
  thinner than 3x3 (edge snakes), picks the most tesuji-like answer (`MoveShape`), edits until the first move
  and every main-line answer are unique, trims, deepens, and writes SGF (`TsumegoSgf`). `ProblemPool` keeps 3 ready
  in `<workdir>/tsumego/pool` on a low-priority thread; `gui/TsumegoCreateDialog` hands one out or makes one with
  progress. `ShapeStyle` scores how much a shape looks like a real problem from `resources/tsumego/shape-style.txt`:
  colour-blind 3x3 neighbourhood log-odds (8 symmetries folded, line up to 3), counts only, trained on 627 5d+ boards
  read from XIAO's own 101weiqi list screenshots against the old solid-ring sketches and lightly broken real shapes.
  An edit may lower the score by at most `STYLE_SLACK`, a trim not at all; results below `MIN_STYLE` are dropped.
  The boards and the training scripts are in the project files (`tsumego-creator/`), never in this repository
  (101weiqi content).
- Big-problem hunt (Tsumego menu "Find big problems", `gui/TsumegoHuntDialog`, runs the settings' analysis engine plus
  the HumanSL model when installed): `tsumego/KataGoJudge` (analysis engine link: at most 32 queries in flight, answers
  read on their own thread, or both sides block once the pipes fill; several threads may ask at once, whichever waits reads
  and hands each answer to its caller, so `TrapHunt` checks `Settings.parallel` traps side by side and keeps a GPU busy), `TsumegoFrame`/`TsumegoJudge` (whole-board frame
  2 lines beyond the stones' box; komi gives the defender the region minus 0.6 x its room, so the win rate follows life
  and death: balancing the frame alone left a living defender 50 points behind, every move at 0%), `ShapeMiner` (walls
  of the user's own samples: the defender is the colour that cannot reach row/column 11 past the other's stones and
  closed gaps; its stones against the wall stay as the outline, the inside is played anew by KataGo's policy weighted
  to contact moves and where the sample's stones stood, until the corner is as full as the sample's), `ShapeRemix` (the
  other source, batches taking turns with mining, `HuntLibrary.Source`: a sample as drawn with 1-3 stones added, taken
  away or moved one point inside the room, kept while the defender stays a shut-in linked group; no raw-net screen as
  in mining, which dropped 21 of the 47 of 200 variants a search found unsettled, the ones the net misreads (so
  `TrapHunt.undecided` searches whether who moves first decides before any trap search: most variants are settled);
  GPU run 2's mined shapes were sparse with one-move answers. Trimming takes only strays from a changed
  sample, since cutting it to 12 stones undid its real shape. A find whose answer also solves its sample is
  the sample's own problem and is dropped, `TrapHunt.solvesOrigin`; saved problems are skipped when found again or
  mirrored, `HuntLibrary.key`), `TrapHunt` (skips
  positions whose defender is not visibly shut in, `TrapHunt.enclosed`, also after every edit and trim: the file has no
  frame, and the first GPU find was a group that could walk out; keeps positions where a 5d player's instinct, HumanSL `rank_5d` on the bare diagram, fails under search and one other move
  works; edits away second answers, trims stones the problem does without (strays always, others only down to 12 stones, the big samples' 10th percentile), searches again at 4x visits, builds the main line move by move (the defender resisting inside the problem; the line keeps only key moves, each the only one that works, as XIAO asked for every step, and needs 3 of them; where it ends too soon, `TrapHunt.deepen` edits the shape there as XIAO's method does at the first move, a stone for the other side or one of the solver's taken away, until one move works where two did or the reply that needed no answer becomes a threat; the short line had stopped 24 of 26, 11 of 12 and 5 of 5 confirmed problems on GPU runs 1-3; a near miss notes why its line ended, `LineEnd`; a step's unclear moves are searched again at 2x visits (`settleLine`): on real 101 5D-7D samples most lines ended at the first reply on an unclear move; one later key move must also be missed by the 5d instinct, `oneHiddenMove`: XIAO found a one-surprise find unoriginal, 2026-12-16), drops traps whose refutation KataGo's raw net sees after one reply (the instinct must still look
  right 2 plies into its refuting line; 3 of 10 earlier CPU finds were such one-look traps), refutes up to
  3 tempting moves), `HuntedSgf` (only the problem's own stones: XIAO found the whole-board frame in the files a pointless outside wall, so it stays a tool of the check; rank note), `HuntCli` (the hunt without the window, for runs on a GPU machine; `--calibrate SAMPLES` runs the hunt's checks on real problems instead, `SampleCalibration`, rows in `calibration.csv`, to set thresholds from XIAO's 5D-7D samples; GPU run 3 found 0 with 38 of 40 confirmed dropped as short, 31 of them one move, and labelled nearly all "beyond 9d"; a hunt skips positions it already checked, `TrapHunt.seen`, as run 3 met one shape 10 times; it also saves the problems dropped only
  for a short main line in `near/`, `TrapHunt.onNearMiss`, to check that rule: 24 of 26 on the first GPU run; each comment gives `readingDepth`,
  the moves of the answer's line played before the raw net sees it work), `HuntEngineCommand` (both start the
  engine with 16 searches at once, threads per search kept up to 4x the config's total and 128, e.g. 16x8 for 2x16, by
  `-override-config` under the key the config uses: KataGo 1.15 refuses `numSearchThreads` next to
  `numSearchThreadsPerAnalysisThread`; 8x4 left XIAO's GPU 44% busy, as each trap check waits on one search after another;
  configs are read as ISO-8859-1, any encoding; HuntCli `--threads AxB|keep`, `--loops N` for measuring), `HuntLibrary` (`LOOPS` 3 low-priority loops on one engine, since a batch waits for its slowest trap check,
  `<workdir>/tsumego/hunt/new`, keys of everything saved in `saved.txt` there (so a later run does not save it again), samples from `samples.txt` in that folder (Load samples writes it from text boards or SGF files and folders via
  `SampleFiles`: AB/AW of each game's first node within 10 lines of one corner, turned to the top right), never in this repository; new samples switch
  the walls at the next batch; once started, the hunt resumes a minute after the app opens until the user presses Stop,
  by a `running` mark in that folder, scheduled from `TsumegoMenu.of`). Measured: on the
  framed board HumanSL's amateur profiles are nearly flat (answer share 0.11 to 0.19 from 10k to 9d), on the bare
  diagram they sharpen with rank; with KataGo's own instinct as the trap the CPU hunt found about one problem an hour,
  with the 5d human's two in four minutes. On 80 of XIAO's 101weiqi problems b10c128 at 100 visits judged only 29%
  unsettled with the frame 2 lines away and 14% at 4, so real problems lean on a near frame; judge at 2.
- Hunt "as drawn" check (XIAO, 2026-12-17: GPU run 3's problems 2 was a ko, 6 an approach ko, 5 lived through a gap in
  the wall): `TrapHunt.worksAsDrawn` judges the answer again with the frame `WIDE_MARGIN` (4) lines away and ko threats for
  the other side (`TsumegoJudge.Problem.strict`; `TsumegoFrame` puts up to 3 blocks of the side without threats into the
  other's area, each living by a straight four alone; `TsumegoJudge.life` counts a block that does not live against its
  owner), and `KoCapture` finds a main line that takes a ko (kos the attacker can always restart pass the threat frame: under
  area scoring it fills its own fours for free once the rest is settled). XIAO (same day): kos and approach kos are fine
  when labelled, never several answers. So only the wide frame without threats must hold (`notAsDrawn` otherwise);
  `TrapHunt.koLevel` = the fewest threat blocks (1-3) that make the answer fail (1 ko, 2/3 approach ko one/two moves
  short), or 1 when the main line takes a ko; written in the root comment (`TsumegoHuntDialog.koNote`, `HuntCli.koName`).
  One answer: the plain judge counts a ko as working, so a second move giving a ko or kill still drops the problem. The frame gives the defender its share of the
  region as area, so the komi stays near 0: it was 70-150 and hit KataGo's 150 limit with threats, where the region no
  longer decided the game. CPU b10 at 1600 visits: 2 and 6 fail, 5 still passes (the small net misses the breakout); a weak
  wall rule (wall chains with 2 liberties) would also drop 20% of XIAO's samples. No rank note in saved files: XIAO rated
  "beyond 9d" finds about 1d.
- Hunt reading (XIAO's GPU calibration, 2026-12-17: the hunt's own rules passed 11 of 152 real 5D-7D samples; 33% looked
  settled, 41% had a second working first move, 53% a one-move main line): a search's root ownership averages every line it
  tried, so a hard kill found late reads near 0. `DeeperSearch` searches again with 4x, then 16x visits where a verdict stays
  open (`unsettled`, `settle`; CPU b10: 23 of 61 open real samples settled); screening a whole batch (`undecided`, the
  instinct check) stops at 4x (`screenVisits`): there the 16x step settled 5 more of 61 for four times the visits. `secondAnswers`
  drops a second move that only wins a ko while the answer holds against ko threats (strict frame at margin 2). Positions
  where the 5d instinct works go to `finish` too (`Stats.obvious`): the instinct is one more second answer for the edits,
  XIAO's own method (the tesuji first, then the shape that leaves only it). Where the instinct is the only working move,
  `naturalStart` keeps it as a problem whose hard move comes later (a third of the real samples start with the 5d's
  move), with a human model only. The main line goes on through steps where several moves work (another order, a second
  way to capture; it used to stop there) and `LineEnd.keys` holds the key moves (one working move at their step):
  `deepEnough` = 5 moves and `MIN_KEY_MOVES` (2); `laterRank` rates key moves only; `deepen` edits at the first choice.
  `SampleCalibration` writes `key_moves` and `later_rank` to measure these rules on real problems. The main line and
  `deepen` live in `MainLines` (TrapHunt was near the 2000-line limit for unlisted files).
- Hunt shapes with potential (XIAO, 2026-12-17: a person makes a 5d problem in at most three tries at a shape, because
  they see which shapes have something in them; the hunt drew every variant from any sample alike and dropped it after one
  look): `SeedPool` keeps a remixed variant that got to a tesuji (`SeedPool.ANSWERED`: a working move the 5d instinct does
  not play; up to near miss and found) as a shape to change further (`MAX_KEPT` 8 per sample, the furthest kept, still shut
  in), and draws a sample by (variants that got there + 1) / (variants judged + 2). Variants of kept shapes keep the
  sample as `origin`, so the copy rule still compares with the sample. `TrapHunt.onReached` gives each position's level
  once (a trap check runs on its own `Stats`, merged after; the level comes from its counts; the sample's own problem
  counts as no tesuji, or the pool would favour samples whose changes only give their own problem back); `HuntCli` prints
  `SeedPool.describe` after each batch (judged/answered/unique/confirmed/near/found for variants of samples and of kept
  shapes) to measure it on the GPU. A kept shape that gives a problem is retired and the problem is not kept (its
  changes would be the same problem: XIAO dislikes the same tesuji with another outside), and `HuntLibrary.save` keeps
  only the first problem from one sample with the same answer and first `SAME_START` (3) main-line moves
  (`variantKey`). The stage times (`undecidedMillis`, `instinctMillis`, `checkMillis`) end the CLI line.
- Other mod features: opening explorer (`explorer/`), Fox kifu import, KataGo model updates,
  re-analyse button, top toolbar choice (`gui/TopBarCustomization`), mod updater (`gui/ModUpdater`),
  delete all branches except main line (`rules/SideBranches` for the tree and the board step,
  `gui/DeleteSideBranchesAction` for the question; Edit menu and Ctrl+Delete; Undo delete restores).
- Player strength (Analyze menu and explorer ⋯ menu; since 2026-12-25 the Players page of Progress, XIAO: "merge pr 117 into the
  same style as progress"): `rating/` (no
  `Lizzie.*`) grades each explorer game with the strength model `XGBOOST20TUN` (distilled from 涨棋网/Zhangqi teacher grades
  at 500 visits, first 210 moves) through one KataGo analysis query per game (`GameEngine`, `GameRater`); a player's
  level is the one Progress shows (`LibraryLevels` hands the games to `SkillModel` for both; ± = 68% interval; ticking
  some collections only counts those games, so then it can differ). Who is who: `PlayerDirectory` joins names case- and
  space-blind, Fox nicknames from the explorer settings and `<workdir>/opening-explorer/fox-links.txt` (`explorer/FoxLinks`,
  written by Fox import), and the user's `player-names.txt` lines `A = B, C` in that folder (`rating/PlayerNames`). Grades live in its
  `ratings/xgboost20tun.jsonl` keyed by the record's digest; the deepest search wins (Quick 16, Fast 64, Normal 200,
  Precise 500 visits; `PlayerStrengthChoices` saves the visits, old files the place in the list of three) and a deeper
  run redoes shallower games. Fox games stored as 100-move prefixes are marked partial. Handicap,
  non-19x19 and games under 50 moves are not graded. Checked against GoRankData's KPMC 2025 Zhangqi grades (zq): at 48
  visits on CPU one game reads about 1 rank off either way (2 games, 4 sides); that grade has a column of its own on the
  page of a dan player (it means nothing for kyu players, whom the model never met) and is never averaged.
- Grading speed (XIAO, 2026-12-17: 4000 games at Normal showed 25 h, about 22 s a game, i.e. the GPU's ~1,900 visits/s
  for 200 visits x 211 positions; no setting makes that 1,000,000x). `RatingRun` keeps `IN_FLIGHT` (3) games in the
  engine (`GameEngine.submit`, answers read on their own thread) so it never idles between games; the engine runs one
  thread per position (`HuntEngineCommand.oneThreadPerSearch`, 2x16 becomes 128x1: every turn is a search of its own,
  and a shared search wastes visits); `rating/GradingOrder.byPlayer` takes one game of each player in turn so every
  player has a grade early. Measured on CPU b18 against 48 visits (KPMC R1, R2 and a Fox game, 6 sides): 16 visits
  within 0.05 rank on 4 sides, 0.45 and 1.16 low on 2 (mean 0.3 low); the raw network alone (1 visit + policy) 0.8 low
  on average and up to 2.2 off, and 0.6 below Zhangqi on all 14 KPMC sides; 4 symmetries or a raw look at the top 4
  moves did not fix it (it is noisy single evaluations inflating the losses), so there is no network-only depth.
- Players page (`gui/ProgressPlayersPage`, `ProgressPlayerPage`; the lists are worked out on `ProgressFeed`'s thread into one
  `ProgressPeople`): which collections count (ticks take effect at once, none ticked = all), depth and sort are kept in
  `<workdir>/opening-explorer/player-strength.json` (`PlayerStrengthChoices`); it ignores K's player/rank/year filter.
  Opened from K it takes K's collections. XIAO's "only 255 games" (2026-12-17): the first version captured K's filtered game
  list when it opened and an open window only came to the front. "Add kifus" imports into the shared library; imports take
  folders (`explorer/KifuFiles`, also K's chooser). Games indexed before records were stored (before PR #33) cannot be
  graded: importing the same files again stores their records (`OpeningDatabase.addGame` fill, and a kept duplicate takes
  a removed copy's record), and the page says so.
- Progress (its own toolbar button and Train menu, `gui/ProgressWindow`; XIAO, 2026-12-23: points, streaks, badges, averages,
  monthly reports and a wall of name plates, "all based on the skill estimate", with the misty mountains; 2026-12-25: "one
  of the main features", "like the vocabulary.com one" instead of leagues, "just competing with ones self", more graphs).
  `rating/SkillModel` is the estimate: a Kalman filter and smoother per player, all players solved
  against each other. Measured on 4,478 graded sides (`data/strength_calibration`) and 76 Fox games: the grading model
  only knows dan players, it reads 10 kyu as 1 dan and 1 kyu as 3 dan, so `reading`/`levelOf` translate; a rank covers a
  whole interval, so "3 dan" means 3.5; a small network reads everybody higher (`high`, from the ranks in the records); a
  new Fox rank counts as an observation; kyu players may move faster than dan players. Levels are never shown without
  "accurate to about". Kyu levels lean on the ranks in the records: with a player's own rank withheld one game misses a
  kyu player by 3 to 6 ranks and a dan player by 1.6 to 2.5 (plain grades 5 to 8 and 2 to 3), and 78 games with only the
  opponents' ranks put a Fox 4 kyu at 4.8 kyu, but without any rank at 2.7 dan. `SkillTrack.common` carries that doubt
  (the engine's, which more games do not cure), `Progress.ranked` words it, and no achievement for a level comes from it. Never score the
  model against a rank it was given.
  Any new window that shows a level takes it from `LibraryLevels`, never from a mean of the grades.
- Progress rules live in `progress/` (no `Lizzie.*`, tested). **Points and achievements start on the player's first day**
  (`Book`, `<workdir>/opening-explorer/progress/books/`): XIAO found it "wierd to just dump all my games in and get all the
  achievements in one go", so games from before that day set the level and fill the graphs but earn nothing (being grilled on
  their mistakes does). A game goes into the book once with the points it had then, and a step once reached stays, whatever
  the estimate says later; training is counted anew from the `AnswerLog`. `Bookkeeper` turns book and answers into a
  `Ledger`. `Points`: 1,500 for a game at your own level, 300 to 3,500 by how well it was played, 500 more for a win;
  `Training` says what each kind of answer earns (the same position again after a week only). `Title`: 20 ranks by all
  points, the animals of Go's own words, 0 to 10 million (about ten years). `Feat`: 36 achievements of four steps (badge,
  then three stars), the last meant to take months or years; a step brings 500 to 50,000 times its weight.
- There is no league and no table against others in Progress: `Records` (own best days, weeks, months) and the race on the
  front page (this week against last week and the best one) count points without the achievements' bonuses
  (`Ledger.Day.work`), or one bonus would decide a week. `ThenNow` sets the player beside themself some games ago; the wall
  shows their old plate too. Other people are raced on purpose only: a player page draws both levels in one graph, and
  `Rivals` are the plates the user hung with "Add players" (Fox names or a folder of kifus). `Averages`: a difference under
  1.8 standard errors is called luck, in words and in the picture. A tool without answers calls `StudyDesk.trained()`.
- What an update must keep (XIAO: "i already waited lone for the kifus to upload"): the library, `ratings/`,
  `player-names.txt`, `player-strength.json`, `progress/` (`books/`, `mine.json`, `folders.json`, `opponents.json`,
  `houses.txt`),
  `study/answers.jsonl`. `leagues.json` and `seals.json` of the first version are no longer read and are left where they are.
- Games come in on Progress's Games page (`gui/ProgressGamesPage`; XIAO, 2026-12-25: "make adding new games from either sgf
  or fox or files a lot more easier"): kifus, ZIPs and folders dropped anywhere on the window (`ProgressDrop`,
  `ProgressCorner`: each falls on the little board as a stone), Ctrl+V, the game on the board, and by themselves from the
  player's Fox names and from watched folders (`progress/WatchedFolders`), fetched and graded each time Progress opens
  (`ProgressFeed.look`); the older ungraded games wait for Update. A folder or ZIP becomes a collection of its own, the rest
  go to "My games". A long grading makes room for new games: `ProgressFeed.first` stops the run, takes them in and lets it go
  on. What cannot be known is asked in one line there (which name is you, which colour you had, the day) and never guessed: a
  game without a day counts for the level only. `Progress.unearn` takes a game's points back when its day is corrected or it
  is undone, with every step reached from that day on; the next account gives back what is still earned.
- Days and names from file names (`explorer/GameDates`, `GameNames`, for every import, K's too): the record's own date stays
  unless the file name has a sure one more than a day earlier (it was typed in later). Day or month first is settled by the
  whole import, then by the computer's country. A name without a year takes it from the folder, then from the file's own
  date. Names such as "Black" or "Player 1" are nobody. A wrong date is worse than none (none is asked for in one click):
  a year next to a score or a round ("2024 2-1 win") is no date. The same game with more moves replaces the shorter record,
  in the library (`OpeningDatabase.knownFrom` keeps names, day and Fox account) and in the book (`Bookkeeper.shorter`).
- "Know my opponents" on that page (off until switched on; Fast, 64 visits): `gui/OpponentScout`, one thread, fetches the 3
  newest Fox games of each opponent in the player's 200 newest Fox games and grades them one at a time, resting as long as
  each took, after 60 s in which nothing else needed the engine, and lets go at once when something does. XIAO: "it should
  only run in background". `progress/OpponentLog` remembers who was asked (again after 90 days). Their games are in the
  collection "Opponents on Fox"; the wall hangs at most 40 plates by itself, those met most, or it would fill with strangers.
- `gui/EarnedCard` slides into whichever window trains when an answer earns a step or a title (`Earnings` looks, on a
  worker thread, after every answer; `progress/Earned`): the pale badge turns over like a coin and its star lands.
- Progress window: `ProgressPage` (one painted page, no child components) with `ProgressLevelPage` (the front: `ProgressRidge`,
  the level as the nearest hill, lost in mist after today, every pine a game won; the week's race; what is nearly there),
  `ProgressTitlesPage` (`ProgressShapes`: the shape each title is named after, played out), `ProgressFeatsPage`,
  `ProgressGraphsPage` (`ProgressChart`, `ProgressAverages`), `ProgressMonthPage`/`ProgressFilm`, the two Players pages and
  `ProgressWallPage`/`ProgressPlates`. In every graph up is better (points lost hang below zero), under 5 graded games a
  player has a flat dashed line and no usual range, and the first screens of Overview (to the race) and Graphs (to "Then
  and now") fit in 1200x820 with a title bar; `ProgressStart` asks who you are, `ProgressFeed` fetches and grades, `ProgressSeen`
  remembers what was shown so things move only when they changed.
- Progress look: the first one (near-black room, wood, red seal characters) was "extremely ugly and lifeless ... just a bunch
  of wood" and its mountains "haunted" to XIAO (2026-12-24), though critics had liked it; the light one was "pretty well
  done" (2026-12-25). Light green hills in the
  morning, warm white cards on cream, a deep green list, colours in `ProgressStyle`; the only wood is the plates and the
  board. Badges and titles are enamel pins with a picture each (`ProgressPins`: one sheet `pins.jpg` +
  `pins-mask.png`, 9 columns of 320 px, order `Feat` then `Title`; a new one needs a new cell), small things are drawn by
  `ProgressArt`. Sources, prompts and scripts of the pictures are in the project files (`progress-window/art/pins/`); the
  last 20 pins came from an open image model on a cloud container's CPU, about 80 s each. Subset fonts `YujiSyuku-Plates` (plates), `MaShanZheng-Names` (names it lacks). Do not go
  back to dark or wooden surfaces, to one rising line without heights, or to comparing without luck. Texts must not touch
  at 980x660 in any language (`TextProbe`): under 860 px a page stacks cards or drops a column rather than cut a name.
- Handicap points come from `rules/HandicapPoints` (any board from 7x7), used by `Board.setupFixedHandicap` and the AI
  Coach's setup. Rule changes that make analysis stale go through `gui/AnalysisRulesChange.apply`.
- Mod updater: a downloaded jar waits next to the running one; `ModUpdater.launcherConfig` also finds a launcher config
  that already names the waiting jar, and its `.bak` always names the running jar. Start-up helpers that launch a JVM
  use `update/QuietProcess` (a real timeout: `waitFor` after reading the output never timed out).
- Yike live texts and "is this answer for the room we are in" are in `gui/YikeSyncStatus`; the browser hook reads the
  room from `window.__yikeUniteRoom`, as one page outlives several rooms.
- Default rules: `analysis/DefaultRules` (the startup rules `auto-load-kata-rules`/`kata-rules` plus
  `rule-preset`; Chinese adopted once via `default-rules-adopted`), set from the rules caption's
  Default rules submenu (`gui/RulesQuickMenu`, `gui/RulesQuickSwitch`) or the rules dialog's "also
  make these the default" box (`ManualRulesSelection.saveAsDefault`). Games without RU get them from
  `SessionRulesSynchronizer` (files) and `Board.defaultRulesForNewGame` (new games, only when the
  engine is told to clear; waits for rules already on their way). The rule set picked for a game
  (which tells apart Chinese and 2027 draw-to-White, alike at 7.5) is kept on its history
  (`BoardHistoryList.pickedRulePreset`), not in the config. The startup set goes out from the startup action itself
  (`Leelaz.confirmKataRulesAfterStartup`): while the lifecycle gate is closed only that action's
  commands get through, so never move it to a helper thread (that was the Tromp-Taylor bug: KataGo's
  gtp.cfg says `rules = tromp-taylor`).
- Edit undo: `rules/EditUndoHistory` (stacks of whole-game SGF + position path, 100 steps / 48M chars),
  used by `Board.saveListForEdit/cleanedit/reedit`; `gui/EditUndoAction` for the menus, the toolbar
  Undo button and Ctrl+Z / Ctrl+Y. Delete branch refuses the main line (`Board.deleteBranch`).
- Fonts by name: Java draws boxes for characters a named face (Segoe UI, Inter...) lacks; only
  logical fonts (Dialog...) fall back. `util/FallbackFonts.of` gives the named face with the
  system's fallback (what `AppleStyleSupport.workspaceFont` and the board names use). Build a
  font from a name with it, not `new Font(...)`, where users' text (names, comments) is shown.
- Texts come from `Lizzie.resourceBundle`, never from `ResourceBundle.getBundle(...)`: `Lizzie.main` sets the JVM locale to
  English, so a bundle looked up by itself is always English (`ChosenLanguageTest`). Pop-up menus of the dark panels are
  styled by `gui/DarkMenu`, rows of the online kifu lists by `gui/OnlineKifuList`.
- Windows of their own (dialogs) use the `JFont*` controls and `AppleStyleSupport.installTextFieldStyle` for formatted and
  password fields; `AppleStyleSupport` adds the padding to text buttons outside the main window only. Links are
  `gui/LinkLabel`. SGF text values go through `rules/SgfText.escape/unescape` (names, results), root details through
  `rules/RootGameDetails`.
- Toolbar buttons added to the defaults later go in `TopHeaderPanel.LATER_DEFAULT_KEYS`: a toolbar
  choice saved before them shows each once (`offered` in `top-toolbar.json`).
