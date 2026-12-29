# Changelog

All notable maintenance updates to this fork are documented here.

## Unreleased

- **Boss fights** (Train menu, or Fights on the toolbar; on the phone too): climb Lanke Mountain past eight guards, each with a fight
  of its own from a real game. Save your group from the Tiger, kill the Dragon, see through the Fox's nine offers, out-count the Tortoise and the
  Monkey, win back a game you lost from the Rival, beat your own habits in the Mirror, and hold your handicap stones against the Immortal. Every guard
  comes and leaves with a short film, and its picture shows how the fight stands. After a loss you see the move that decided it
  and can play on from there; after a win, the moves that won it. A won fight brings up to three stones: for winning, for taking nothing back, for no mistake. The guards play like people of your rank; beat all of them and the next mountain is a rank higher. Fights count in Progress.
- Bug hunt over the whole app and the phone app: 207 fixes.
  - Progress: After a crash while saving, Progress keeps every earlier training answer and grade, and the next answer is no longer lost.
  - Progress: Joining two of your names no longer resets your points, title and achievements in Progress.
  - Progress: The last seven days in Progress no longer show a rest day as missed when your row of days goes on.
  - Progress: Progress reads results written in traditional Chinese, Japanese and Korean, and "2又1/4子" is no longer a half-point win.
  - Progress: A kifu dated in the future no longer brings an achievement for climbing a rank.
  - Progress: Your list of player names is read however Notepad saved it, and joining two players no longer replaces a list that could not be read.
  - Progress: Progress no longer starts from zero when its file was locked by another program for a moment.
  - Progress: Players written with a comma ("Lee, Sedol") can be joined with another name and get their plate on the wall.
  - Progress: "Your best days" in Progress no longer lists days with 0 points.
  - Progress: Progress shows your new points and achievements as soon as you come back to its window after training.
  - Progress: Training the same position again a week later earns points at any time of that day.
  - Progress: Dropping a kifu while Progress grades many games no longer gives achievements from a half-finished level.
  - Progress: In Progress, choosing "All" on the overview shows the whole list of games instead of cutting it off.
  - Progress: In Progress, the Players page reacts at once (order, depth, collections, plates, names) while games are being graded, and ticking two collections quickly keeps both.
  - Progress: The Month page in Progress has room for months with many games: achievements no longer hang over the edge of the card.
  - Progress: Cards for new achievements no longer stop appearing after a training window was closed while the mouse was on one.
  - Progress: In Progress, the golden dot no longer announces achievements you have just watched arrive.
  - Progress: The list of names in Progress no longer jumps to the top while games are being fetched.
  - Progress: Pressing Esc in the player search of Progress clears the search instead of closing the window.
  - Progress: The Titles and Achievements pages of Progress no longer restart their animations every few seconds while games are graded.
  - Progress: The wall of name plates opens where your own plate hangs, and low kyu grades no longer overlap their own label.
  - Progress: In Progress, games and best weeks from earlier years now show the year.
  - Progress: The Players list in Progress no longer draws a rising or falling line from only two or three graded games.
  - Progress: Progress: on the overview a long opponent's name is cut instead of being written over the line next to it.
  - Progress: Progress: hanging a player on the wall shows the plate falling into place again, without a blink of the graph.
  - Progress: Progress says "1 game" and "1 day" where it said "1 games" and "1 days".
  - Progress: Progress no longer says "1 plate hung up" after that plate was taken down again.
  - Progress: In a new Progress window the page you clicked opens once you have said who you are.
  - Phone app: Fox games under Japanese rules open with 6.5 komi instead of 13, and games without komi stay without.
  - Phone app: Games are saved again after the app was in the background for a while; before, saving could fail until the app was closed.
  - Phone app: Undo works in a game against the AI after the app was closed in between, and no longer deletes the rest of an opened game.
  - Phone app: Game records keep who plays first, their name and Taiwanese, Japanese and Korean characters, and editing the info of a Korean-rules game no longer asks to clear its analysis.
  - Phone app: Numbers of the old komi no longer come back after Clear analysis or a change of komi.
  - Phone app: Deleting the last move of a game against the AI no longer leaves the game stuck.
  - Phone app: Tapping a move in Moves or Problem moves works while KataGo is analysing.
  - Phone app: Tapping a button twice by accident no longer places a stone on the board behind it.
  - Phone app: After going back in a game against the AI and playing differently, analysis and Grill Me look at the game you really played.
  - Phone app: Searching for another Fox player before the first list has come no longer mixes the games of both.
  - Phone app: Opening a file on an iPhone no longer sometimes does nothing after you picked it.
  - Phone app: Pressing Resign after the AI has already given up no longer turns your win into a loss.
  - Phone app: Leaving the komi of a new game empty gives the usual komi instead of none.
  - Phone app: The colours of moves on the board, in the graph and in the tree are the same as on the computer.
  - Phone app: The Fox game list says when there are no more games.
  - Phone app: The phone no longer loses your drill answers when its storage is not ready at the start.
  - Phone app: On the phone alone, "How big is it?", "Can I tenuki?" and "Sente or gote" now answer in seconds instead of minutes.
  - Phone app: On the phone, pressing Enter while writing a Chinese Fox name no longer searches for the unfinished name.
  - Phone app: Phone app: showing the tsumego solver's line on the board no longer replaces the moves of the game; it is added as a branch.
  - Phone app: Phone app: Player strength no longer gives levels for games with handicap or on small boards.
  - Phone app: Phone app: words of the last question or film no longer stay on the screen in the training tools.
  - Phone app: Phone app: "Show me" on the card about new Fox games opens the list.
  - Phone app: A game against the AI goes on when the app was closed while you were looking at an earlier move.
  - Phone app: After a change of the komi during a game, the AI Coach no longer calls a good move a blunder.
  - Phone app: In Grill Me the card about your answer fits on the screen of every iPhone, also turned.
  - Phone app: The Train menu fits on the screen, and menus and dialogs that go on below the edge show it.
  - Phone app: On 9x9 stones on the first line are no longer cut off and no longer cover the coordinates.
  - Phone app: Games of Fox with a handicap of 1 keep it when they are saved or shared.
  - Phone app: The screen no longer stays shifted after the keyboard was open.
  - Phone app: On the phone, too, games of other years say which year in Progress.
  - Phone app: The AI Coach's hint on the phone no longer waits forever when KataGo did not answer.
  - Phone app: The buttons of the Game over dialog are wide enough for their words.
  - Phone app: When you continue an opened game against the AI Coach, it no longer comments on moves from before.
  - Phone app: A game against the AI that got stuck on an error has a Try again button.
  - Phone app: Live analysis is on again when you go on with a game that has it, and off in one that has not.
  - Phone app: Taking back a stone you tried out after a game against the AI no longer erases the result and the last moves of the game.
  - Phone app: The menu bar fits on every phone, whatever its letters.
  - Phone app: After deleting all branches during a game against the AI, the AI plays on.
  - Sgf: Old game files with Chinese, Japanese or accented player names no longer show garbled names.
  - Sgf: Game files from other programs open completely: passes written as tt, setup stones given as rectangles, text-only pages, komi with a comma, files with several games (the first opens) and files that were cut off.
  - Sgf: Game files with an empty or wrong move number (MN) open.
  - Sgf: Game files that write their properties in small letters open with their moves.
  - Sgf: Comments wrapped by other programs no longer break in the middle of words.
  - Board: Rotating or flipping a game keeps its handicap stones, players, marks and analysis; exchanging black and white keeps everything but the analysis.
  - Board: Deleting, recolouring, moving or inserting a stone no longer mixes up variations, removes handicap stones or loses comments and analysis.
  - Board: Going to a move number lands on the right move in games with stones set up in the middle.
  - Board: Prisoners are counted right when a move removes the player's own stones, and passing into a recorded pass shows it at once.
  - Board: Move numbers stay right after setting a main branch or moving a variation up or down, and the mistake list follows at once.
  - Board: Undo and "try play" no longer make the app forget which file is open, and undoing during a trial no longer loses the real game.
  - Board: Closing the app while trying moves no longer loses the rest of the game.
  - Board: Stepping to another move or opening a game closes the score count instead of leaving old marks on the board.
  - Board: Playing the other colour on the point of the game's next move starts a variation instead of showing the wrong stone.
  - Board: Cancelling "delete branch" leaves you at the move you were looking at.
  - Board: Clearing the board (Ctrl+Home, Clear board) can be undone with Ctrl+Z.
  - Board: After Undo in a game with handicap stones, KataGo analyses the position on the board again; before, it had lost the handicap stones.
  - Board: The window no longer risks freezing while "delete all moves after this one?" is open.
  - Gib: GIB files open correctly over a small board, with their result and date, and a damaged one no longer clears the board or switches off analysis.
  - Save: Save no longer overwrites a file that failed to open, and remembers the file after undo, after trying moves out and for games opened from Open recent.
  - Save: Quick saves and the automatically kept game now work in an installed app, and after a crash the app goes on with the game you were in, not with an older one.
  - Save: Games against the engine are saved also when a player's name has characters Windows does not allow in file names, and never as an empty or different game.
  - Save: After Save as the window title shows the new file's name.
  - Analysis: Analysing several files in one go works through all of them again: a broken file is skipped, every game keeps its own komi, and stopping a batch no longer blocks other analysis until a restart.
  - Analysis: After cancelling a lightning analysis the engine on the board goes on thinking, its progress window no longer gets stuck just before the end, and pressing Ctrl+B again shows the running analysis instead of starting it twice.
  - Analysis: When several files are analysed in one go, each is analysed by its own rules, not by those of the file before it.
  - Analysis: Games with an unusual komi such as 7.3 can be analysed; the nearest whole or half komi is used.
  - Analysis: Stopping the automatic analysis of all branches leaves the board on the position it was at.
  - Analysis: Results of lightning, quick and whole-game analysis are remembered: opening the game again shows them without analysing it once more.
  - Analysis: Analysing several files in one go also works through all of them when the current engine is used for it.
  - Menu: Menus no longer show wrong keyboard shortcuts, and Alt+Q gives the main window its board back.
  - Menu: Clearing the markup on the board no longer deletes the event, place and other details of the game.
  - Menu: Right-click: removing one point from the points to analyse keeps the others, and Clear is there whenever a limit is set.
  - Menu: Game menu items for stopping or pausing a game are greyed out while no such game is running.
  - Menu: The toolbar's PDA field no longer takes values that KataGo refuses.
  - Menu: Continue game against AI is greyed out while there is no engine.
  - Menu: Alt+Q and Alt+A also work while the small board's own window is in front.
  - Menu: Removing one of several "analyse only" points keeps the others, and the entry that clears them is there again after a game against the engine.
  - Menu: Switching the territory display off no longer starts a paused analysis.
  - Menu: Menu items and keys that change the kifu, and deep analysis, no longer break a running engine game; they say that the game has to end first.
  - Menu: The menu shows Alt+R and Alt+T for stopping and pausing an engine game.
  - Menu: Opening the settings or other windows during a game between two engines no longer freezes that game.
  - Coach: Space, the toolbar and the menus no longer end or break an AI Coach game; what has to wait says so.
  - Coach: In AI Coach the clocks stop when the game ends and no longer swap while you look back through the moves, and Retry works from there.
  - Coach: A game played from a loaded kifu no longer changes that kifu's result, and the AI Coach panel notices when the AI passes.
  - Coach: Saving the settings during an AI Coach game or Grill Me no longer switches the side panels off for the next start.
  - Coach: A new AI Coach game after looking at a Japanese kifu starts with the right komi (7.5 under Chinese rules, not 6.5).
  - Coach: In AI Coach, Retry works again after the opponent's KataGo crashed or was too slow once.
  - Coach: The AI Coach's hint no longer waits forever when the engine did not answer.
  - Coach: Texts in the AI Coach panel (the result, who plays, where the win chance comes from) are no longer cut off.
  - Coach: Pressing N during an AI Coach game no longer ends it.
  - Coach: AI Coach can start from a set-up position such as a problem or handicap stones.
  - Coach: AI Coach: hints, rating names and the opponent's character are shown in full.
  - Coach: AI Coach: a new game after a problem or another game is played with the komi of your rules, not with komi 0.
  - Coach: AI Coach: the hint to open a game no longer lies on the board when a coach game starts.
  - Coach: AI Coach: the summary no longer says "1 key mistakes".
  - Coach: AI Coach setup: your colour comes back when you take the handicap away again.
  - Marks: Stones of a problem or a handicap can be marked with letters, numbers and shapes, and labels with : or ] show their whole text.
  - Open: The window title keeps the players' names when a file could not be opened.
  - Study: "Ask why" names the right stones on 9x9 and 13x13 boards.
  - Study: Changing your name in "My Fox games" works while games are still being analysed; the field no longer loses the cursor.
  - Study: My Fox games: tapping a game works on the first try while games are being analysed (phone app).
  - Study: Screen readers read the rows of the training tools as they are shown.
  - Input: In a game against the engine, Home, Delete, P pressed twice, the toolbar arrows or taking back a move while the engine thinks no longer leave the game stuck.
  - Input: Holding Z no longer changes whether Black's moves are shown.
  - Input: With "allow drag" on, a stone clicked during a game no longer hangs on the mouse after it.
  - Input: Letters and signs can be put on handicap stones and the stones of a problem, and removing the last one no longer leaves an empty mark in the saved file.
  - Input: Pasting or downloading a game during a game against the engine is refused with a message, like opening a file.
  - Input: Swapping the colours by keyboard no longer changes the order of the variations; Alt+Down and Alt+Up find critical moments in the separate board window too.
  - Engine-match: An engine match started from opening files no longer uses the game on the board in place of a file that could not be opened.
  - Score: Counting the score ends when you go to another move or open another game, instead of showing the old count over the new position.
  - Score: A game with another board size can be opened while the score is being counted.
  - Tencent: Games opened from the Tencent list are analysed with their own komi.
  - Tencent: The Tencent game list can go on after a page failed to load, and no longer stays busy for good after an empty answer.
  - Search: Function search: Enter now runs the best match of what you typed.
  - Search: The function search no longer runs items of a greyed-out menu, such as shutting an engine down during an engine game.
  - Help: The keyboard sheet (X) names the right keys for the raw network and the GTP console.
  - Game: Continuing a game against the AI in analyze mode works in a new installation: the AI plays its moves.
  - Game: A game continued against the AI in analysis mode (Alt+Enter, Game menu) no longer stands still: the AI plays its move.
  - Game: When the AI resigns, the game is over at once: you can look through it without pressing Stop game first.
  - Autoplay: Auto play with best moves stops after two passes, and its box in the auto play window shows the real setting.
  - Fox: Searching Fox or Tencent for a name that does not exist no longer leaves the last player's games under it.
  - Engine: Engines start fast again after one was stopped within ten seconds of its start (AI Coach setup closed, quick analysis done early).
  - Engine: The live analysis of a game with an unusual komi such as 7.3 uses the nearest komi KataGo takes instead of the komi of the game before.
  - Engine: End, "go to move" and quick steps over stones set up in the middle of a game no longer leave KataGo with another position or without analysis.
  - Engine: Opening or clearing a game while the engine is still busy with the one before no longer pops up "Failed to start the engine".
  - Engine: With a limit on visits or time, going back to an earlier move analyses it as going forward does.
  - Engine: Undo right after opening a game no longer pops up "Failed to start the engine".
  - Yike: While following a Yike live game you can go back and try moves without being thrown to the newest move or losing them, and the result shows when the game ends.
  - Comments: A comment stays with the move it was written for when you scroll or click to another move while writing; it used to overwrite that move's comment.
  - Comments: Keyboard shortcuts work again right after writing a comment.
  - Online: Opening an online link that is wrong or cannot be reached no longer empties the board; it says what went wrong.
  - Online: A wrong online link no longer disturbs the live game that is being followed.
  - Fox-live: Following a live Fox game stops when you open another game (which is no longer replaced when the room closes), shows the result, and take-backs keep your variations.
  - Fox-live: Following a Fox game no longer hangs at "Connecting" when Fox does not answer.
  - Ogs: OGS players are found whatever capitals are typed.
  - Practice: Practice: the same game no longer comes up twice in a row.
  - Practice: Practice no longer calls a move right that cannot be played at all (into an eye, or taking a ko back at once).
  - Practice: In Practice, KataGo no longer takes back a ko at once when it judges a move or a position.
  - Practice: Read ahead asks about life and death and the next move again after KataGo failed once.
  - Practice: Practice no longer keeps looking for ever when your own library has only a few games.
  - Practice: In Old mistakes the board goes back to the question when KataGo could not judge a move.
  - Practice: Three minutes ends with your score when no more puzzles can be found, instead of waiting for ever.
  - Practice: Guess the move counts every guess exactly once, never as worse when KataGo could not judge it, and finds the winner in Chinese results too.
  - Practice: The Practice window opens large in the middle of the screen instead of small in the corner.
  - Practice: An old mistake solved on the phone and the computer on the same day counts once, so it comes back when it should.
  - Sync: Board sync takes over another program's board again when it shows a different game than yours, went back a move or jumped ahead; it used to stay on the old position for good.
  - Sync: When board sync changes to another game, the side to move, the last move and the move number are the new game's, no longer sometimes the old one's.
  - Sync: Board sync tells you when its helper program is missing or was blocked, instead of doing nothing.
  - Sync: With two-way board sync, analysis goes on after a move that the other program refused.
  - Sync: Auto play for another program's board ends when the sync tool closes unexpectedly, instead of playing on alone.
  - Sync: With two-way board sync, variations you try from an earlier position or in trial play are no longer played on the other program's board.
  - Sync: Stopping board sync works without an engine too, and its overlay no longer stays on the screen when the sync tool breaks off.
  - Problems: Clicking a move in the problem list shows it also when a variation is on the board, and no longer leaves a running game against the engine.
  - Engines: Changing an engine's settings or switching engines no longer clears a 9x9 or 13x13 game or a problem from the board.
  - Engines: Deleting or changing an engine in the settings while it is running now really stops it; two engines with the same command and different names can play each other.
  - Engines: Closing the engine settings with the close box or Escape asks before unsaved edits are lost, and an engine command pasted in several lines works.
  - Toolbar: The arrow keys step on right after "Go to" a move number.
  - Settings: Cancel in the Settings window now really changes nothing: switching panels there used to stay even after Cancel.
  - Settings: Saving in the Settings window no longer closes the separate candidate list, and no longer turns 'last 5 move numbers' into only the last one.
  - Settings: The Settings window's Save no longer does nothing when a very long number was typed, keeps the 'System Default' font, and stays open while you pick a colour on Windows.
  - Settings: In Settings, Theme, 'Panel background blur' works again, and adding a mistake-colour row twice no longer throws away the whole table.
  - Settings: Cancel in the window for the panels puts the comment panel and the main window back as they were.
  - Settings: The Settings window tells you when your settings could not be saved, and why.
  - Settings: The window for the order of the numbers on candidates no longer keeps drawing after it was closed.
  - Settings: The number of moves you typed for avoiding an area is still there after a restart.
  - Settings: A layout of your own closes the floating boards it was saved without.
  - Settings: Number fields in the small settings windows no longer take letters, and a mistyped board size cannot freeze the app.
  - Settings: The app starts even when config.txt holds a value from another version that it cannot read.
  - Settings: Opening the Settings window many times no longer fills the memory or slows the app down.
  - Settings: The Theme page in the settings reacts at once, and its preview also shows pictures from other folders.
  - Engine-game: Engine games in genmove mode with very quick engines no longer stop with "Engine game failed to start" in the middle of a batch.
  - Engine-game: Engine game window: ticking "openings from SGF" after "continue from this position" now plays the chosen openings.
  - Engine-game: When an engine crashes during an engine game, the game now ends with a message instead of standing still for ever.
  - Engine-game: When an engine game fails to start, the analysis engine is started again by itself.
  - Engine-game: Engine batches: the results file no longer shows an Elo of -Infinity, swaps the two engines' resign settings or counts games without a winner in the error of the win rate.
  - Engine-game: After an engine game that could not start, the engine that did start can play the next game (it was refused with "Engine rules commands could not be identified").
  - Theme: A newer version of a bundled theme no longer throws away the colours and fonts you chose for it.
  - Theme: Adding a theme works with any name you type.
  - Explorer: The Opening Explorer's colour window takes the colour code you typed when you press OK.
  - L10n: The question about unknown game rules is spelled correctly in English.
- **The phone's analysis really runs on your computer now.** KataGo there broke at the phone's first question, so the phone
  went on by itself at its own slow speed. It also looks at up to eight positions at once now, which speeds up Auto analysis
  on the phone and the study tools in Lizzie, works on boards of every size, and is started again when it stops answering.
- Phone: an analysis that is running when your computer connects moves over to it, and Auto analysis says whether your PC
  or the phone does the work.
- **Your phone now reaches your computer without a click on the computer**, even when the question of Windows about the
  network was closed or refused. Lizzie calls the phone itself, at home and away, and when no direct way opens the two talk
  through a public relay that cannot read anything. The code you scanned stays valid. Update both: the phone app updates by
  itself, the computer with Help → Update mod.
- The phone app uses the phone's own graphics chip when your computer is off (iPhones from iOS 26), many times as fast as
  before where the chip is good at it. It first checks that the chip gives the right answers, rests in between so the
  phone stays cool (Settings, Engine power), and goes back to the processor on a phone that cannot do it. Settings, About
  says which of the two is at work and how fast.
- The phone app gets new features of the desktop by itself: tools of the Train menu, drills and pages of Progress are one
  and the same on both, and arrive on the phone with the same update.
- Progress on the phone has the Games page: add kifus from the phone's files, pasted or from its board, say which side was
  yours and when it was played, take the last addition back, add a Fox name, and see how far the grading of your opponents
  is. The games are kept on the computer.
- Progress: the Games page fits a narrow window.
- The phone app: a line with a year or other figures in a training tool no longer runs off the edge.
- Progress is on the phone: your level over time, titles, achievements, the graphs, the month with its film, every
  player and the name plates, laid out for a phone (Train menu and toolbar). Your computer has the games and works
  everything out; the phone keeps the last state, so it opens without the computer, too. Update has the computer fetch
  your new Fox games and grade them. Training on the phone counts on the computer and the other way round. Games open
  on the phone's board with a tap.
- Progress: no more fine stripes in the mist beside the hill at some display scalings.
- The phone app has the training tools of the desktop: Grill Me, the Train menu but for Progress and Quiet music (How
  hard was it, How big is it, Ask why, Proverbs, Highlights, What would they play, Guess the next move, Practice, My
  Fox games, Your ghost, critical moments, Think first), the AI Coach with its levels, styles, live ratings and
  report, the exact tsumego solver, and Player strength for the game on the board and for you. They are the desktop's
  own code, so both say the same. With your computer connected they think with its graphics card, and Fox names can be
  looked up from the phone.
- "How hard was it?" counted one mistake too few: the last one it listed was missing from the numbers above the list.
- The phone app asks every time there is a new version, when you open it and when you come back to it: Update shows it
  at once, Later keeps it for the next time you open the app. Before, it could change without a word or not look at all.
- Progress has a Games page for adding games. Drop kifus, ZIPs or whole folders anywhere on the window, paste them, or take the game on the board. Games from your Fox names and from folders you choose come in by themselves each time you open Progress.
- The day a game was played is read from its file name when the record has none, in almost any way of writing it (2025-03-04, 4.3.2025, Mar 4th 2025, 2025年3月4日, 250304, a folder per month), and so are the players. You can set or correct a game's date with a click. Only games from your first day with Progress onward earn points and achievements, whatever day you add them.
- "Know my opponents" on the Games page (off until you switch it on) fetches a few newest Fox games of the people you play and grades them, which makes your own level more certain. It works one game at a time while nothing else needs the engine, at the Fast depth unless you choose another.
- The phone app can use this computer. Settings → Phone shows a code; scan it in the phone app under Settings → Use my
  PC. From then on this computer's KataGo does the phone's analysis and plays its bots, and every game saved on the
  phone is also saved here as an SGF file, in a folder the window opens. It also works away from home when the router
  allows it or with Tailscale on both; the window says which. When the computer is off, the phone uses its own network
  and sends its games later.
- Progress has its own button in the main window and is a game against yourself now. Points come from your games and from every kind of training, and carry you through 20 titles named after the animals of Go, from the frog in the well to the axe that rotted while its owner watched a game. The leagues are gone.
- 36 achievements to earn again and again: the badge first, then three stars, the last of which take months or years. When training earns one, a card with the badge slides in.
- Points and achievements start on the day you first open Progress. Older games still set your level and fill the graphs, but a library loaded in one go no longer hands out everything at once.
- More to see: a front page with your level as a hill and this week racing last week and your best one, a Graphs page (level, points lost, points earned, games, training over 30 days to all time), you now beside you some time ago, and your own best days, weeks and months.
- Player strength is the Players page of Progress, in the same look. A player's level weighs every game with its opponent, its result and the ranks in the records instead of taking the plain average of the grades, which put kyu players at dan level. Open anybody to see their level over time next to yours; for dan players Zhangqi's own grade of each game stands in a column of its own.
- Name plates: "Add players" hangs a whole list of Fox names or a folder of kifus on the wall at once, and your own plate of a while ago hangs there too.
- Kifus, grades and names that are already in the library stay as they are.
- Lizzie on a phone: the Auto analysis button no longer covers the winrate and score on the graph while only a few moves are analysed.
- Lizzie on a phone: Settings has "Add to home screen", with the steps for the browser you are in.
- Lizzie on a phone: a new version now shows as soon as you open the app. If one arrives while you use it, a pop-up offers it, and Settings has "Check for updates".
- Lizzie on a phone: a game that began with a stone on the empty board is back on the board after a restart, too.
- Lizzie on a phone: a Delete button in the bottom bar takes the current move off the board (it asks when moves follow it).
- Lizzie on a phone: during a game against the AI, Pass and Resign are in the toolbar under the menus, and the bottom bar has Undo with the first and last move.
- The main window has a green valley in morning mist behind the board instead of plain grey, and its side
  panels, the opening explorer and the study tools are fresh green instead of black, in the light, soft and
  dark looks. A background colour or picture you chose yourself stays as it is.
- The celestial look (View → Appearance) is now a green valley in warm morning mist, instead of the
  bright white-and-blue lake: fresh green panels, paper-white text, gold and coral accents, calmer
  colours for candidate moves and the game tree. Windows that stayed white follow it too.
- Grill Me no longer looks like a cartoon: green cards over misty hills with two cranes in the river,
  quieter icons, a brush circle for a perfect answer and three white stones for a good round.
- Fixed in every dark look: the text of question boxes, the statistics legend and a note in Remote Compute
  were black on black.
- Lizzie on a phone, in `mobile/`: the same board, candidates with winrate, visits and score, winrate graph, move list, variation tree, comments, problem moves and menus, laid out for a phone. KataGo b18 runs on the phone itself, so it also works without a connection; so does the human-like opponent (20 kyu to 9 dan). It opens, pastes, saves and shares SGF files with their analysis, reads Fox games, and stops the engine by itself to spare the battery. It installs from the browser on iPhone and Android.
- Progress (Train menu → Progress): your level over time from your own graded games, with leagues,
  points, streaks, 24 enamel badges to earn, averages, monthly reports with a short film, and a wall
  of wooden name plates, all set in green morning hills. It reads your games from the Opening
  Explorer's library and can fetch and grade new Fox games itself. The level estimate behind it is
  new: it follows a player over time, uses the ranks in the records, so kyu players no longer read as
  low dan, corrects for small networks, and says how sure it is.
- The Windows installer and portable packages of the mod are built again after every update; since December 15 the build had stopped because GitHub's Windows machines no longer have the unzip command.
- Five more puzzles come with the Practice window, checked with KataGo.
- Your ghost, new in the Train menu: an opponent made of your own Fox games. Play it in the AI Coach, or hold a game
  against it to see which mistakes you make every time, where you beat yourself and where you usually do better. Players
  with ten games in the Opening Explorer have ghosts too.
- The AI Coach's opponent plays more like a real person of its rank. Every level now uses the human-style model's profile of its own Fox rank (Fox 3D used to play a sharpened 3k) and was checked against 380 real Fox games from 17k to 9D: the dan levels choose the moves real players choose clearly more often, and the kyu levels give away as many points a move as real players do instead of more. In handicap games it plays like someone giving stones. It also needs much less computing per move at dan levels, since the human-style network is only asked once per move.
- AI Coach has playing styles: Natural, Fighter, Territory, Influence, Solid and Teacher. A style changes which moves the opponent likes, not how strong it is. The Teacher plays good moves that leave you a position players of your level can solve but often miss, and eases off when it is far ahead.
- In live feedback the coach points out hard spots, positions where at least half the players of the level miss the good moves, says how many find one, and counts the ones you solved at the end of the game.
- Chinese and Japanese text in the AI Coach panel fills its lines and no longer starts one with a full stop or comma.
- Puzzles in the Practice window: a big move that waits on the board for a while is asked for once, not at every turn, and
  puzzles that come with a later version of the app join the ones you already have.
- The card about a finished Fox game or a live game's decisive moment stays in the window's corner when the window
  changes its size; and "Can I tenuki?" says so when nothing is left to play, where it used to ask again.
- Bug hunt over the features the mod already had:
  - Player strength: grading a big library no longer freezes the window, the game or player you selected stays selected while grades come in, and the game table sorts dates, levels, shares and results by their value (it sorted them as text). Closing the window during a run stops it cleanly.
  - AI Coach: handicap stones work on every board from 7x7 up (only 19x19 worked), and a handicap no longer slips into a game that starts from the position on the board.
  - Changing the komi in the game info window, or the rules while a game is analysed, marks the old analysis as out of date, so Continue analysis and Re-analyse redo it. Saved analysis also fills in when the engine starts later than the game is opened.
  - Undo brings back a game whose very first move was deleted, inserting a move is one undo step, and move sounds are no longer lost after a kifu that could not be read.
  - Update mod keeps a waiting update instead of downloading it again, always keeps a working way back to the running version, and copes with Chinese folder names. The AI model update can be cancelled by closing its window, and says why when another task keeps it waiting.
  - Yike live: the status line is in your language, and an answer that comes in late from the room you just left no longer overwrites the new room's game. The Yike names that were machine-translated as "Yikes!" are fixed.
  - Fox live says when following stopped and when a record could not be loaded, instead of "Loading…" forever.
  - Fox kifu list: one odd game in the list no longer hides the others or ends the list.
  - Opening explorer: importing into a collection with a long name adds to it instead of making a second one, two collections can no longer get the same name (it offers to combine them), a failed import leaves no games behind, and Fox import says what is missing instead of closing.
  - Grill Me: a new round shows its pop-ups again when the last round ended on the same question, and stops the analysis it started after you switched engines.
  - Winrate graph: with "score lead with komi" the score curve is no longer cut off at the top, and the numbers at the current move stay clear of its marker and inside the graph.
  - Find big problems: opening the window no longer restarts a hunt you stopped, Stop says "Stopping…" until KataGo is done, the status line only says what matters, and a problem found in an earlier session is not saved again.
  - SGF: a player name or result with a bracket or backslash in it ("Lee [9p]") is saved and read back whole; it used to cut the name short or damage the file.
  - Game info also shows and saves the ranks, event, date and result.
  - Windows: buttons no longer have their text squeezed or cut off, text fields, ticks and buttons look the same in every window, and Settings starts with the page you are on focused. The Theme preview grid is drawn the right way round, and the hint in the deep analysis settings can be read again.
  - Find problems and Solve: the tsumego solver says so at once when a position is too open to solve, instead of searching for its whole time limit.
  - The narrow side panel shortens its texts instead of cutting them off.
  - English texts: typos, wrong shortcut names and machine-translated labels are rewritten in plain words. Messages that were always in Chinese (capture from screen, starting another program) follow your language, and a program that fails to start says why.
  - The opening explorer, Player strength, Update mod and Update AI model are in the language you chose; they were always in English.
  - Player strength counts a game that is in two collections once, and its menus and the explorer's are dark like the windows they open from.
  - Fox and Tencent kifu lists: only the result is coloured (it used to be the whole row), and the messages and results are in plain English.
  - The candidate table shortens a value that does not fit instead of cutting it in half.
  - The variation tree stays at the current move after a game is opened or the window is resized; it jumped to the top until the next step.
  - Comments can be read while you type them (it was white text on light grey), the sidebar has slim dark scroll bars, and in a small window the candidate table keeps the name of each move and "Problem moves" is no longer cut off.
  - Engine settings: an engine that crashes while its options are read is reported as closed on slow computers too, not as an engine that answered wrongly.
  - Fox live: opening a finished game after watching a live one no longer counts as watching live, so the cards about a live game stay away.
- Study tools: "Reach 5d" in "How hard was it?" no longer compares for ever when you step through the game meanwhile, a
  count can be clicked while a Find is open, "What would they play?" keeps the other answers when you open a row early
  and its "Play on" works again after the board moved, a failed "Ask why" gives the engine's moves back, reading ahead
  goes on to other games when the first ones have nothing to read, and games you import reach the drills at once.
- New in the Train menu: "Guess the next move", in a live game or one you opened. Put your move on the board before the
  player does and see which was better. In a live game a card tells you when a decisive moment comes.
- Practice has three more drills. Puzzles: one position with one right move, as hard as you are strong, with a rating
  that moves with every answer. Three minutes: as many puzzles as you can, three misses end it. Guess the move: play a
  real game from the winner's side and see how your moves compare with the player's.
- How hard was it? and Proverbs: clicking from one move of the list straight to the next left the old position on the
  board while the engine was paused, and did not play the second proverb's punishment. The board now follows every click.
- New in the Train menu: "Quiet music", off by default. A few plucked strings that follow the game: sparse while it is calm,
  closer together when the position gets sharp.
- New in the Train menu: "Highlights". The three to five big moments of a game as a short film, with the move that would
  have been better. Copy it and paste it into any chat, or save it as an animated picture.
- New in the Train menu: "Proverbs". The old sayings your mistakes went against, each with the move, the answer that
  punishes it and the better move, and over all your games which saying you go against most.
- New in the Train menu: "Ask why". Click any point: it is played for you, and the board shows the answer to it, what dies
  or changes hands and how much it loses. With a language model set up you can also ask in words; KataGo tries every line
  the answer talks about, and each sentence plays its line on the board.
- New in the Train menu: "My Fox games". Write your Fox name once; every game you finish there is then analysed by itself,
  and a card tells you when it is ready to replay its biggest mistakes.
- Practice has "Old mistakes": the biggest mistakes of your own games come back after 7, 30 and 90 days, turned and with
  the colours swapped. Find the right move and you see the old game again.
- New in the Train menu: "Practice", a window of its own with short drills made from real games (your own kifus, or 61 games
  of Shusaku). Read ahead: moves only show for a moment, you keep the stones in your head and say what happened, and the lines
  grow as you get better. Count: take off the dead stones and say who is ahead by how much. Sente or gote: does this move
  have to be answered? Weakest group: find the group in the most danger. KataGo checks every answer.
- Fixed: starting a round on picked mistakes from "How hard was it?" left the Grill Me panel hidden until the first click
  on the board.
- New in the Train menu: "What would they play?". On any position, see the favourite move of professionals from Shusaku's
  time (1850), the new opening (1935), 1990, the last year before AlphaGo (2015) and today, or of amateurs from 15 kyu to
  9 dan, with KataGo's word on each. Click one and it plays on from there as they would.
- New in the Train menu: "How big is it?". Say where the biggest move is, or whether the last move can be left
  unanswered, and then see it on the board: the size of every open area in points, who keeps the turn there, and what
  the opponent does when you play elsewhere. In "How hard was it?" the row of a mistake now shows where on the board its
  points went.
- **Next critical moment** (Train menu, Alt+Down, and Alt+Up for the one before) jumps to the next position of the game where one move is far better than any other, and hides the engine's moves and the move played for a few seconds so you can look for it. **Think first** (Train menu, off by default) does the same in every new position.
- **How hard was it?** A new **Train** menu opens a panel beside the board that says of each mistake whether it was a Slip (players of your rank usually find the right move), a Stretch (they find it now and then) or Beyond you, and points out moves better than your rank plays. **Reach the next rank** lists the moves where a player one rank up would have gained points, and **Grill** drills the mistakes worth training, or only the kind you click.
- Tsumego hunt: fitted to real 5d problems. It reads further where a short search cannot tell whether the group lives, keeps shapes where the obvious move works too by changing the shape until only the hidden answer works, keeps problems whose first move is natural but whose later key move is hard, follows the main line through harmless alternatives, and no longer counts a move that only wins a ko as a second answer to a clean kill. It also learns while it runs which shapes are worth working on: a changed sample that showed a hidden tesuji is kept and changed further, and samples whose changes keep showing one are tried more often.
- Player strength grades games several times faster: KataGo keeps the next games queued and searches every position on its own thread, a new Quick depth (16 visits) is about 12 times faster than Normal, and games are graded one per player in turn so every player gets a level early instead of waiting behind the player with the most games.
- Player strength is now its own window (Analyze → Player strength…) with its own choice of the Opening Explorer's collections, so it always counts every game you tick (it used to keep the games from when it was first opened). It can add kifus itself, whole folders included, into the library K uses; K's import takes folders too. Games imported before kifus were kept with them get their kifu when the same files are added again.
- Player strength (Opening Explorer → ⋯ → Player strength): grades every game in the explorer the way Zhangqi (涨棋网) grades a game, with KataGo and the built-in strength model, and pools the grades per player across all their games, Fox nicknames and the names you join as one person. Shows each player's level with its margin, usual range, last-10 trend, record, and a chart of every game; click a game to open it. Grades are saved, so only new games are analysed next time.
- Tsumego "Find big problems" keeps problems whose best result is a ko or an approach ko (缓一气劫, 缓两气劫) and says so in the problem's comment, judged by how many ko threats the other side needs. A problem still needs one correct first move, and its wall must hold with the frame further away.
- Tsumego "Find big problems" now checks each problem the way the saved file shows it: the answer must still work with the frame further away, so a gap in the wall lets the group out, and with ko threats on the board, so a ko or an approach ko (缓气劫) no longer counts as a kill. A main line that takes a ko drops the problem too. The judge's komi stays near zero, and the saved files no longer carry the untested HumanSL rank note.
- Find big problems now also starts from your own sample problems, changing a few stones until a new answer is the only one, and drops results that are just the sample's own problem. A problem it finds twice is saved once. Load samples takes SGF problems and whole folders of them (stones in one corner), not only a text file of boards. It also changes the shape where an answer's line ends too soon, so the next move is the only one that works or the reply becomes a threat, keeps only problems with a second hidden move that a 5-dan's instinct misses, and skips positions it has already checked.
- Find big problems keeps a GPU busier: three hunts share one KataGo, which now runs 16 searches at once, so one slow check no longer leaves the GPU waiting.
- Tsumego menu: Find big problems (KataGo). In the background KataGo plays new fights inside the walls of your own sample problems and keeps the shapes where a 5d player's instinct (HumanSL) fails and one hidden move works, each checked again with a longer search. Problems open one at a time, with refutations of the tempting wrong moves and the outer frame KataGo judged them with.
- New Tsumego menu in the main menu (and the toolbar's Tsumego button): Solve this position exactly (Shift+E), Create a problem and Capture from screen. The old tsumego frame with fixed ko threats is gone.
- Tsumego creator: "Create a problem" in the tsumego window makes a new corner life-and-death problem with one click, offline. It sketches a shape the way real 5d+ problems look, picks a tesuji answer, edits the shape until that answer and each main-line reply are unique, and opens it on the board with the correct line and refutations (saved as SGF). A few problems are kept ready in the background. The exact solver also no longer calls a ko a clean kill when one side has many ko threats.
- Tsumego frame (Shift+E) has a new **Solve exactly (ko-aware)** button. It reads the life-and-death problem on the board and proves the answer by search instead of asking KataGo with a fixed number of ko threats: a clean kill (净杀) and a ko are never scored the same, a ko says how many more ko threats one side needs, and seki (双活) is told apart from life. It lists every first move that works, says whether the answer is unique, and can put the main line on the board as a branch. Tight corner and edge shapes are solved in under a second; very open shapes may stop after 30 seconds without a proof.
- Chinese player names and other text in the fallback fonts are measured with their real widths again: when the same face had been measured without fallback first, the names were placed over the stones between them or cut short with "…".
- 仙境 look: switching it on or off no longer leaves the comments invisible (white text on the light panel, or the old colours after switching back) or the variation tree's moves in the old look's colours; switching it off brings back Apple style or Morandi colours if they were on before; the byo-yomi clock and the move number shown when hovering the win-rate graph are readable on the light panels.
- Games saved after a whole-game deep analysis with the English or Korean interface reopen with their analysis again. The engine name written into the file, "Whole-game deep analysis", has spaces, so on opening every move read as 50%, the winrate graph was flat, the problem-move list was wrong, live analysis replaced the saved results as you stepped through, and Re-analyse and Continue analysis found nothing to do. Names are now saved without spaces, and files already saved that way are read correctly.
- Re-analyse (Ctrl+B and the lightning analysis menu) no longer does nothing at all when every move already has up-to-date analysis: it says so and offers to analyse the whole game again anyway (after switching networks, say). Whole-game deep analysis is the way to analyse deeper.
- Quick analysis after opening a game, Re-analyse and whole-game deep analysis no longer stop half way (leaving a half-drawn winrate graph) when KataGo confirms the rules they already use, or when you pick other default rules while a game with its own rules is analysed. Only a real change of the rules in use stops them.
- Continue analysis stopped before it finished still knows which moves after the change are left: its quick first pass no longer replaces their older, deeper results with shallow ones, which made the next Continue analysis say there was nothing to do.
- Making other rules the default while a game without rules of its own is shown now marks that game's analysis as made under the old rules, so Re-analyse and Continue analysis redo it.
- Clawd on the toolbar: View → Appearance → "Clawd in the main window" works again in the default menu mode (it was greyed out, so a hidden Clawd could not be brought back); he no longer stamps the "analysed" seal when quick analysis stops early, no longer bows "game over" at moves played on after the end of a finished game, waits for enough visits before calling a blunder, and keeps his act in place when the window is resized.
- Grill Me no longer shows the AI's candidate moves on a game that went through whole-game or
  Continue analysis while "Show AI hints" is off: they stay hidden until you turn hints on.
- The game panel at the top left no longer draws "Black to play" / "White to play" on top of both sides' Accuracy: the side to move now sits under the move number between the stones, the pair centred on the stones, in a brighter grey, and set a little smaller (never below 10 pt) instead of running into a stone in a narrow window. "Captures 0" and "Komi 7.5" no longer touch either. Same in the 仙境 look.
- Clawd now lives in the main window too: he stands on the toolbar's bottom edge in the empty stretch at the top right and watches your game. When you play or step forward a move he looks down at the board; he startles at a blunder (a move that cost its player 15 points of win rate or more), cheers the AI's only good move, holds up a taken stone when three or more were captured, shrugs at a pass, bows and holds up the winner's stone at the end of a finished game, and stamps a red seal when the whole game has been analysed. While you are away he has tea, reads a scroll, does tai chi, floats on a cloud, sweeps, stretches, juggles a stone or strolls, and after a few minutes he dozes off. Holding an arrow key or jumping around the game never sets him off, and a second big reaction within 3 seconds is skipped. Click him to say hi; right-click to hide him, and View → Appearance → Clawd in the main window brings him back. He hides by himself when the toolbar has no room for him.
- Settings → Update AI model no longer says "You already use the best safe network" when it could not reach katagotraining.org: the network failure was ignored and only the networks built into the app were compared, so someone on an older network could be told they were up to date, and someone on a newer one could be offered an older network. It now says the site could not be reached and why (the reason is also written to logs/app.log), never offers a network ranked below the one in use, and says "up to date" only when nothing published ranks higher.
- The start of a stone's click is no longer cut off when a stone is placed after a pause of about a second, or on the first move, leaving only a muffled tail. Many speakers and sound systems go quiet after about a second without sound and swallow the start of the next one while they wake up; silence or a very quiet signal on the audio line does not keep them awake. LizzieYzy now keeps the line playing a 25 Hz hum at -48 dB, far too low to hear, so every stone sounds like the crisp second stone of two played quickly. To save power the hum runs only from start-up and for a minute after the last stone or mouse movement, and ends when sound is turned off; moving the mouse anywhere in LizzieYzy (with or without analysis, in AI coach games too) starts it again, so the speakers are awake before the next stone.
- Smoother board while analysing, with no change in how anything looks: candidate labels, move numbers and order badges are laid out once and reused instead of being measured and laid out three or four times on every frame (about 10x cheaper per label, on the main, small and floating boards); the ownership overlay is redrawn only when the estimate, the position or the layout changes instead of being rebuilt as a new full-board image on every frame; the independent and floating board windows reuse their buffer instead of allocating a window-sized image on every repaint; and hovering the winrate graph redraws it only when the pointer moves to another move.
- Stone sounds no longer stop for the rest of the session after an audio device hiccup (headphones plugged in or out, a Bluetooth reconnect, Windows switching the default device): the audio thread used to end on such an error while the app thought it was still running. The sound line also no longer closes during a momentary gap, and repeated audio errors are now logged at most once a minute in logs/app.log.
- The rules no longer show Tromp-Taylor when your default is Chinese (or another rule set). KataGo starts with the rules of its own config file, which are Tromp-Taylor, and the default rules LizzieYzy sent at start-up were turned away while the engine was still starting, so KataGo kept Tromp-Taylor until rules were picked by hand. They are now sent as part of the start-up. A new game, or a file that names no rules, also gets the default rules again instead of keeping the rules of the last file opened (for example Japanese). To choose the default, click the rules name (such as Chinese) and use Default rules; Chinese is the default out of the box, also in settings that had none yet. Rules picked for a game stay with that game, the rules dialog changes the default only when "Also make these the default rules" is ticked, and rotating, mirroring or swapping the colours of a game keeps its rules.
- Fox live fixes: handicap games now show their handicap stones (Fox usually does not list them when you enter the room, so the board used to start empty with White to play); a room where a new game started after a result is followed instead of being shown as finished; a share link copied with words stuck right after it (for example "...createtime=1764400000点击观看") is recognised again instead of being rejected or giving a wrong game id; and a damaged message from Fox can no longer hang the watch (and with it the window when you close it) or exhaust memory.
- Sync → Fox live (share link)...: follow a Fox game live in the same window style as the Yike Live Center. Fox lists live games only to signed-in players, so pick the game in the Fox app (Share, copy link) and paste the link (a whole copied message works too; a copied link is filled in when the window opens). The game is watched without signing in, the way Fox's own share page does it: the first update loads the game, new moves are added to the main line, and the board steps on with them while you are at the latest move (it leaves you alone when you have gone back to study). Taken-back moves, passes, handicap stones, results and dropped connections are handled; when a room has closed, the finished record is loaded from Fox instead. Following Fox stops a Yike sync and the other way round.
- Fox live: pressing Follow or Stop no longer freezes the window while the connection to Fox is being opened (up to 20 seconds on a slow network); connecting now happens in the background, and a connection that only opens after you pressed Stop is closed at once.

- Fox live: following a game no longer writes into another game you opened meanwhile (a file, a new game or another live sync used to be overwritten with the Fox game on the next move), and new moves no longer wipe out the variations you tried and the analysis of earlier moves while you study; a move you tried at the end stays as a variation when the live game continues differently.
- Yike Live Center redesigned: games are cards with a live/upcoming/finished badge, the event, both players with their countries, a black/white winrate bar, moves and viewers; categories are a switch, the search box searches events, players and countries, more games load as you scroll, and loading problems show a plain message with a retry button.
- View → Appearance → Celestial 仙境 look (off by default): a painted lake under a blue sky with misty peaks and pines shows behind the whole window and through the toolbars, the side panels, win-rate graph, move tree and candidate table turn to a blue-white mist with ink text, the board floats on the painting with a breath of mist that makes the wood read as honey kaya, and every button is a pale sky key (deep azure for the main actions, seal-red text for Delete). Turning it off, or turning on Apple-style or Morandi colours, brings back the previous look unchanged.
- Player names typed in Chinese (or Japanese, Korean, Thai...) in the game info dialog (I) no longer turn into boxes. With an English interface on Windows its fields, like the other styled fields, labels and lists, use Segoe UI, and Java draws a box for every character a font chosen by name does not have. These fonts now fall back to the system's fonts for such characters; Latin text keeps the same face and size. Names under the board get the same fallback, so a name shows there too when a Latin-only interface font is chosen in the settings.
- Yike Live Center: switching to another category no longer keeps showing the previous category's games while it loads or after it fails to load (scrolling then mixed the two lists and skipped pages), scrolling to the end while a page is arriving no longer adds the same page twice, and a game that moved to a later page while you scroll is not listed twice. Loading errors are now written to logs/app.log.
- Faster stepping through a game: the boards, graph and winrate box follow every step at once, and the rest of the window (comment, lists, tree) is redrawn at most every 100 ms while stepping and right after the last step.
- Continue analysis (补全分析 in Chinese; Alt+B, a toolbar button next to Re-analyse, and the Analyze menu): analyses only the moves that have no analysis yet or analysis made before the game changed, such as a forgotten exchange you inserted and every move after it, to the same depth as the rest of the game, and keeps the results that are still up to date (the moves before the change). Before, adding one exchange meant analysing the whole game again. Whole-game deep analysis also redoes out-of-date results now instead of keeping them because they were deep enough. Inserting a move (Edit → Insert black/white, or right-click Add black/white) also no longer throws away the analysis and comments of every later move: they are kept, and the moves whose position the inserted stone changed are marked out of date (also in saved game records) and shown until Continue analysis, Re-analyse or live analysis redoes them. Candidates on the point of an inserted stone are left out, and a move whose side to play changed keeps only its comment. Inserting a move also keeps the edited line as the main line when an earlier move has variations.
- The Windows app switches itself to Java's generational ZGC (pauses under a millisecond instead of up to tens of milliseconds) from the next start, after checking that the bundled runtime starts with it; options removed by hand from the launcher config stay removed.
- Windows: the automatic switch to the low-pause garbage collector no longer stops LizzieYzy from starting when the launcher file (app\LizzieYzy Next*.cfg) already chooses another collector, such as -XX:+UseParallelGC added by hand: Java refuses to start with two collectors ("Multiple garbage collectors selected"), so any collector already chosen is now left alone.
- The Windows app opens about a third faster (in a test the window appeared after 1.0 s instead of 1.8 s, and the first analysis 0.7 s sooner). Its bundled Java had no class cache at all, so every start loaded and checked every class of the program from scratch. LizzieYzy now writes Java's class archives once in the background and from the next start Java maps the program's classes from one file (app\\lizzie-classes.jsa) instead; after a mod update Java notices the new program file and refreshes the archive by itself. An install folder that cannot be written is left as it is, and options removed by hand from the launcher config stay removed.
- KataGo starts faster with CUDA, OpenCL and CPU (Eigen) engines: LizzieYzy keeps an unzipped copy of the network (in `network-cache` in the work folder, written in the background after the first start with that network; its size is checked against the zipped network at every start and its checksum once per session) and starts KataGo with it, so KataGo no longer unzips the whole network at every start. In a test with an 18-block network on the CPU engine, the engine was ready about 0.7 s sooner (2.2–2.5 s instead of 3.0–3.1 s); larger networks save more. If an engine stops with an error right after starting with a copy, it starts with the zipped file for the rest of the session. The main engine, the quick-analysis engine and the AI Coach's human-style engine all use it. TensorRT engines keep the zipped file, because TensorRT ties its prepared-plan cache to that exact file and would rebuild it; so do other backends and launcher scripts (.bat, .sh). At most four copies and 2 GB are kept, the least recently used going first.

- Stone sounds play at a steady, low latency: they are decoded once and mixed on one audio line that stays open, instead of opening a new audio line in a new thread for every move (which made the click arrive at a different delay each time and could drop or mute sounds). Moves in quick succession overlap like real stones; jumping through many moves at once plays one click for the final position instead of a garbled burst.
- Smoother main window: a repaint of a component on top of the board (the comment, which updates with every analysis line) no longer redraws the whole window underneath; analysis updates redraw only the boards, the graph and the winrate box; only changed regions are copied between frame buffers; the frame is kept in video memory so only changed regions are uploaded to the graphics card (this matters most on large and high-DPI screens); the board background is drawn as an opaque image. Nothing looks different.
- Less work while the app sits idle: the candidate list is redrawn only when one of its values or the highlighted candidate changes, instead of ten times a second (in a test, no list redraws in 5 s instead of 50).
- The board and the rest of the main window no longer stay on the previous position after a jump (for example a click on the winrate graph, or the last of several steps) when the mouse moves over the winrate graph or analysis output arrives just before the window is redrawn: that redraw used to update only the graph or the boards and skip the full refresh that had been asked for.

- Smoother board with analysis running, with no change in how anything looks: stones' glass highlights and the players' names are drawn from cached images instead of being repainted shape by shape; the board, variation tree and stone layers reuse their buffers instead of allocating new full-size images on every move (which caused frequent garbage-collector pauses); the board wood is kept in a layout Java2D paints quickly under candidate moves; stone images are decoded once per theme and scaled with exact area averaging several times faster; the Opening Explorer's position lookup moved off the UI thread. In a profile of browsing a 250-move game with heavy analysis, UI-thread work fell by about a third and garbage-collector pauses by half.
- Smoother mouse movement while playing against the engine: the small square that shows where a click would play is drawn straight onto the board, instead of through a new board-sized image on every mouse move (about 4 MB and 2 ms each in a test) that was also blended over the whole board on every frame afterwards.
- A little less work on every board repaint, with no change in how anything looks: the layer for candidates past the 20th is no longer cleared and blended over the whole board when it is empty (it usually is, with the default candidate limit), which saves about 0.8 ms per repaint on a 1000-pixel board (1.6 ms at 1400 pixels), and the winrate graph works out its click areas without boxing every point on each animation frame.

- Tidier top toolbar: by default it shows only Fox Kifu, Strength, Komi, Rules, Re-analyse, New game, Goban, Hawk eye, Search features and the new Update mod, Update AI model and Theme buttons; everything else stays in the menus, and ⚙ picks your own set (saved as a list of buttons to show). PDA and Breadth leave the toolbar once and can be shown again through Search features. The small variation board now follows a theme switch at once and uses the theme's stones, and the realistic themes mark the last move with a circle like the default board (their installed copies refresh automatically).
- Toolbar buttons (gear icon): pressing OK no longer forgets ticked buttons that are not on the toolbar at that moment, such as the markup tools while they are folded away or Rules while it is switched off; before, they stayed hidden when they came back. New game also stays on the toolbar while it reads StopGame during a game against the engine (it used to disappear because that text was not in the saved list), the engine game's own StopGame button follows the New game tick, and Continue follows the Pause tick.
- Edit → Delete all branches except main line (Ctrl+Delete): removes every variation in the game tree, nested ones included, and keeps only the main line. It asks first and says how many branches and moves will go; if the board shows a variation, it moves to the main-line move that variation started from. Edit → Undo delete brings everything back.
- Undo delete now goes back as many steps as you like (up to 100 edits: deleted moves and branches, moved or inserted stones), and Redo delete goes forward again; before, it kept only one step and turned into Redo after one press, and pressing it with nothing saved could clear the whole game. New Undo button on the top toolbar (also added once to toolbars you already customised), Ctrl+Z to undo and Ctrl+Y or Ctrl+Shift+Z to redo. Always on top moves from Ctrl+Z to Ctrl+Alt+Z. Edit → Delete branch (Shift+Delete) no longer deletes the main line from the last fork when you are on the main line: it only deletes side branches and says so otherwise.

- Re-analyse button next to Rules in the top toolbar (also Ctrl+B): analyses the whole game again with the current komi and rules. Moves analysed before a komi or rule change are now redone instead of skipped, so the winrate graph is right without stepping through the game.
- Re-analyse no longer redoes the whole game every time it is pressed after a komi or rule change: moves analysed again with the new komi and rules now count as up to date, so the next Re-analyse (or Ctrl+B) skips them. A result that was still computed with the old komi, because the komi was changed while the analysis ran, is redone the next time.
- Opening a game you analysed before shows its analysis at once: the winrate, candidate moves and graph of every analysed position are kept in `analysis-cache/positions.bin` in the work directory (up to 128 MB, oldest positions dropped first) and filled in when the game is opened again, so quick analysis only has to analyse positions it has not seen. A position counts as the same only with the same stones, side to move, last eight moves, komi, rules and engine, so results from another komi, ruleset or engine are never shown. A game opened at start-up is filled as soon as the engine has loaded.
- Grill Me training (top toolbar next to Re-analyse, and under the blunder list): after a game is analysed, pick Black, White or both players and try to find a better move than each of that player's biggest blunders, with every AI candidate hidden. The engine checks each answer (winrate lost against its best move, plus points lost when the game is already decided) and rates it Perfect, Great, Good, Better or Not quite, with points, a streak bonus, an optional hint that halves the points, the AI move on request and a results screen with stars and a retry of the missed ones. The panel keeps to a few big words and numbers, sits on the current theme's board wood, and Clawd reacts to each answer (it shares the AI Coach's Show Clawd switch).
- Grill Me feels like a game now. It is set in a painted fairyland of sky, clouds, waterfalls and a river, with white cards, a rounded game font (Fredoka), drawn icons and big numbers. After each answer a small cloud on the board shows a line of praise for a good move or a cheeky roast for a miss (a gentler line when roasts are off), and Clawd jumps out of the panel onto the board to act it out: a perfect first try gets a sword slash across the board, a good answer a wave from below its edge, a close one a puzzled peek from the side, and a miss has him knock on the screen from up close. Show answer has him play the AI's stone himself, one of five ways picked among the ones that make sense for that point and never the same way twice in a row: he carries it over and tosses it, leans in from across the board and sets it down by hand, launches it with a little catapult from the far corner, drops it from a cloud right above the point, or leaps over the point and slams it down. The stone always lands exactly on its point. The panel's header drops its title and flame, leaving Clawd and the two buttons. The winrate graph, the winrate in the title and the candidate moves are now hidden while you answer (the graph and title used to stay visible). A new settings page (the gear) turns the AI hints, Clawd, the pop-ups and the roasts on or off. Clawd has his own switch there, so hiding him in the AI Coach no longer hides him in Grill Me (that is why he seemed to be missing), and he can no longer be hidden by accident from a small × on hover. See follow-up plays out what the engine expects after its best move, one numbered stone at a time. When the blunder was part of a fight, a good answer does not end the puzzle: Clawd plays the AI's reply (in any of those ways), and you answer again, move after move, for as long as the AI's moves still belong to that fight (on or next to the stones and groups it is about, or a ko threat elsewhere that is answered on the spot before the line comes back) and turning away would still cost something, up to 12 moves. Any good move counts, each one found adds 30 points, a miss loses the fight, and a fight played to its end is numbered move by move on the board, the way the AI shows a whole variation.

- Help → Update LizzieYzy (mod)… on Windows now saves the new build as its own file and points the launcher at it (app\\<App>.cfg), instead of swapping a locked file after exit, which could fail silently. After the restart LizzieYzy says whether the update took effect; Restore previous version points the launcher back.
- The Update mod and Update AI model tooltips, and the message after an update that did not take effect, now name the Help and Settings menu items exactly as the menus show them in Chinese, Japanese, Korean and Thai (they pointed to labels such as “說明” or “LizzieYzy (mod)” that do not appear in those menus).

- Three realistic board and stone themes, painted after reference photos of real equipment: Hon-kaya (pale golden straight-grain kaya, Nachi slate, Hyuga clamshell), Bamboo (carbonised laminated bamboo, Yunzi stones) and Shin-kaya (spruce, frosted glass stones). Choose them in Settings → Theme; they are copied into the theme folder on start and refreshed when an update brings newer versions (a theme folder you made yourself with the same name is never touched). Themes can now list several images per stone colour (`black-stone-variants`, `white-stone-variants` in theme.txt), so every clamshell has its own growth lines and each board point keeps the same stone, and can set a soft light falloff from the upper left over board and stones (`light-falloff`).
- The bundled Hon-kaya, Bamboo and Shin-kaya themes are now completed at the next start when copying them was cut short (the app closed, a full disk, a locked file); such a half-copied theme used to be taken for a folder of your own and was never repaired. An empty folder with one of these names is filled, and a theme that cannot be written no longer keeps the other two from being installed.

- Opening Explorer: Import → Fox accounts… adds the newest games (up to 200) of any Fox account to a collection; equivalent points on symmetric boards are named in the top-right corner (Q16 hoshi, R16 komoku); games whose first 100 moves match count once even when names or dates differ, keeping the longest record (also cleaned up in existing databases); ⋯ → Colours… sets marker, bar and selected-move colours with a colour wheel and links to KataGo's suggestion colours.
- Opening Explorer, Import > Fox accounts: when Fox refuses or fails to list an account's games (for example after too many requests), the import now reports it as a failure for that account instead of quietly importing fewer games, or none, as if the account had no more games.
- Opening Explorer, Import → Fox accounts is about 20 times faster (80 games in about 9 s instead of 3½ minutes in a test): records come from the Fox service that still has recent games (two old services were asked first and failed for every recent game), connections stay open between games, and 6 games download at once. 大赛 broadcasts with live commentary, about a quarter of a pro account's games, no longer fail to import with "Property without value". The form now also takes a date range (games outside it are not downloaded at all), the number of newest games per account (up to 5000), an option to keep only the first 100 moves of each game, and an option to file games into one collection per year (for example "Top 30 2025" and "Top 30 2026"); the finish message says how long the import took.
- Opening Explorer, Import → Fox accounts: Online nicknames… keeps a list of players' online accounts ("古力 = 星宿老仙"); typing a real name then also downloads its nicknames, so one name brings both the 大赛 games (filed under the real-name account) and the online games (filed under nicknames, which Fox does not link to the real name). Games an earlier import already stored are no longer downloaded again: they just join the new collection, so importing the same players again only fetches their new games.

- Help → Update LizzieYzy (mod)… installs the newest build of this fork in minutes: a workflow publishes the program file with its SHA-256 on every push to main, the app verifies it, keeps the previous version as a backup and swaps it on restart. See docs/UPDATING_MOD.md.

- Opening Explorer (K, or View → Panel → Opening Explorer): a compact panel at the right edge shows the moves played from the current position in your own imported SGF collections as bars with percentages, game counts and the sample size, and marks them on the board; double-click a move to list its games. Positions match across all board symmetries and transpositions; side to move, ko, board size and colours are never mixed. Each game counts once per position (main line by default, variations optional); duplicates are ignored. SGF files and ZIP archives import in the background with progress and cancel into named collections, which can be filtered by player, rank, event and year. The index is stored locally under the work directory and grows incrementally. See docs/OPENING_EXPLORER.md.
- Opening Explorer: every refresh of the main window no longer rebuilds the move list, repaints the board and, on positions without games, searches again for where the game last matched the collection. While the next position's statistics are still loading, the list and board markers no longer briefly show the previous position's moves on the wrong points; when the board switches to the same opening in another orientation (for example a mirrored game) before the explorer has answered, its moves are shown on the right points; and a late answer for a position the board has already left is not shown.
- Opening Explorer collections: the collection menu now stays open while you tick collections, and pressing and swiping over the list ticks (or unticks) every collection passed over instead of one click per collection. **Combine…** merges the ticked collections into one (a new name or one of theirs); every game is kept and games that were in several of them count once.
- Opening Explorer, Import → Fox accounts: **Top players (goratings.org)…** loads the current world ranking from goratings.org and adds the players you tick (click, or press and swipe over several; the top 30 start ticked) to the accounts. Each name now finds the player's professional Fox account, also when it is written in traditional characters (申眞諝 used to download a small amateur account instead of 申真谞's games, and many Korean names found no account at all); all of the top 100 match. The online-nickname list matches a name in either script.
- Opening Explorer, Import → Fox accounts: typing a player's real name now also downloads the online account Fox links to it, with no list to keep: on Fox a player's real-name and online accounts vouch for each other on their profiles (柯洁 and 潜伏, 古力 and 星宿老仙), which held for all of the world top 30 and 27 of 39 other pros sampled. Typing the online name works the other way round. The option is on by default; Online nicknames… is now only needed for accounts Fox does not link, and its example no longer wrongly pairs 星宿老仙 with 柯洁 (it is 古力's account).

- Settings → Update AI model… finds the strongest safe official KataGo network (official HTTPS source, SHA-256 and size, compatible engine version, free disk space), asks first, downloads and verifies it, benchmarks it on this computer, suggests a lighter network when it would be slow, and switches through KataGo Auto Setup, which keeps the current network if the engine cannot start. See docs/KATAGO_MODELS.md.

- KataGo Auto Setup also lists networks from an optional `katago-models.json` in the work directory, so newer official networks can be pinned (HTTPS official source, SHA-256, size, minimum KataGo version) without an application update; invalid entries are refused with a reason. A network row that states a minimum KataGo version is checked against the engine even when it is not a Transformer. See docs/KATAGO_MODELS.md.

- Theme folders can carry an optional `pack.json` manifest (name, author, version, compatible app version), and a validator keeps pack images inside the pack folder; groundwork for user visual packs, with no change to the current appearance. See docs/THEME_PACKS.md.

- First-time GPU tuning keeps startup alive while the engine reports real progress, including Transformer tuning stages on stdout or stderr. Slow OpenCL tuning is no longer stopped by a fixed ten-minute total deadline; silent/hung tuning still times out, and progress belongs only to its engine process (#755).
- The first analysis appears sooner after start-up (1.5 s sooner in a test): the engine that LizzieYzy loads by itself now starts loading its network right after the settings are read, while the main window is still being built, instead of after the window is shown. It is the launch from the previous start, used only when the engine is started exactly the same way again (same program, options, folder and environment); otherwise it is ended before the engine starts as usual, so two engines never load at once. Encrypted, SSH and remote engine commands are never started early, and an engine started early that is not taken over within 30 seconds is ended.
- macOS startup now checks the bundled KataGo receipt's real minimum system version before launching it. Unsupported systems get an actionable explanation instead of a dyld crash; the current Metal packages require macOS 15 or later. This does not claim Monterey support or block compatible external engines (#754).
- Engine parameter readback no longer refreshes toolbar admission while holding PRIMARY and endpoint locks. Deferring the admission projection until those locks are released avoids a Windows-observed deadlock against engine startup's final selection commit, without weakening stale-response checks or changing the parameter values.
- Remote game-record navigation no longer creates a new timeout thread for every play/undo command. Position acknowledgements and failure checks remain intact, cancelled deadlines are removed promptly, and the existing command dispatcher handles timeout recovery without blocking other deadlines. Removed unused caller-stack collection from the analysis hot path; engine diagnostics now record analysis only after delivery and remote startup only at connection startup. The intermittent Zhizi import/no-analysis report remains under investigation (#752).
- Quick analysis of a loaded game starts at the move you are looking at: that move and the rest of the game after it are analysed first, then the moves before it, instead of always going from move 1 (opening a long game at move 150 used to show its analysis last).

- Leela Zero engine matches no longer fail because startup sends an unsupported clear_cache command. Analysis, move-generation analysis, stop and raw-policy commands follow the running engine's advertised capabilities; mixed protocols parse win rates according to the command actually sent. Passes and their undo reach every engine. Live analysis tables distinguish missing score, spread and LCB from a reported zero. Optional argument probing and full rules, time and search-parameter capability negotiation remain follow-up work.

- AI Coach take-backs and blunder retries retain the withdrawn moves, AI replies and comments as SGF variations. Replaying an earlier attempt reuses its branch, while a replacement move keeps the active game's original main-line or training-variation slot, including after repeated take-backs.

- AI commentary can connect over HTTP to explicitly configured private LAN IPv4 addresses and IPv6 ULA addresses, as well as loopback. Public services still require HTTPS; address validation does not resolve hostnames, and redirects remain rejected. The address guidance is updated in all eight languages.

- OGS now has a game-record button beside Fox and Tencent, with username/player-ID search, completed-game history, paging, and selection to open an SGF through the shared downloaded-kifu and analysis flow. Open online link also accepts public OGS game/SGF URLs. Failed downloads keep the current board.

- A pass inside a variation no longer makes the variation's later moves fall back to the main line's move count: after the variation's moves 1 to 3 and a pass, the next stone is numbered 5 instead of its move number in the whole game. Passes now count within the variation the way moves do, also when an SGF file is loaded.

- AI commentary names moves the way players do, 挂角, 点三三, 扳, 断, 拆二, instead of reading out coordinates. The evidence sent to the model now names the shape of the played move and of each candidate from the stones alone (capture, atari, connection, wedge, cut, hane, extension, attachment, an empty corner, 3-3 invasion, corner approach and enclosure, side extension, diagonal move, jumps and knight's moves, invasion), and the model is asked to use those names, give a coordinate at most once, and not name shapes that are not listed. Moves whose shape the stones do not settle get no name.

- What the last move changed stands out above the win-rate graph: "上一手(#3) -0.3% -1.9目" is drawn in bold, green for a gain and red for a loss, and up to half again as large as the rest of the line when the panel has room (it no longer stays at the frame font size on a large graph). The lead beside it keeps its size; on a narrow panel the lead shrinks first.
- Livelier winrate graph and candidate moves. Each candidate on the board glows in its own disc colour, brightest on the best move and dimmer the fewer visits a move got; the glow hugs the disc (a thin halo that never lands on a neighbouring stone) and leaves the numbers in the middle untouched, and it fades in when a new position appears. The graph's current-move marker glides to the next move instead of jumping, a newly loaded game draws its curve in from left to right, coloured dots mark inaccuracies, mistakes and blunders on the curve in the board's move-mark colours, and value labels sit on a dark backdrop so they read over curves and grid lines. On small boards a candidate shows fewer rows of numbers (visits go first, then the score) so the ones left stay legible. Each effect can be switched off: View → Candidates info → Glow on candidate moves, and View → WinRate graph settings → Mark mistakes on the winrate curve / Smooth animations (graph and glow). Animations only run while something moves (about a millisecond per frame) and are skipped while you step through a game quickly.

- 工具栏 → 顶部工具栏 → 自定义内容 can show or hide the PDA (激进度) and the breadth (广度, WRN) field of the top toolbar one at a time; before, only the engine parameter dialog's "Set In Toolbar" boxes could. It can also add a 候选点上限 field to the toolbar's 限制 group: how many candidates the board shows (0 for all), the setting of the same name in the settings, applied as it is typed; it is hidden by default. The breadth field is no longer labelled "warning" in Japanese and Korean (探索幅, 탐색 폭).

- AI commentary no longer calls an ordinary move a life-and-death or tesuji problem it is not ("角上盘角曲四：做活分支" for an opening move). The bundled training problems are placeholder diagrams whose stones are not real positions, so matching them against the board found chance resemblances, labelled them exact, and fed the model the diagrams' coordinates. Problems are matched on the board only when their diagram is marked as a real position; they are still suggested as practice by topic.

- A pasted or opened position that the engine cannot set up now stops with an explanation instead of waiting forever: a White-to-play setup with no moves to replay, on an engine that cannot be told whose turn it is (such as Remote Compute), or a handicap setup on an engine without set_free_handicap. The game stays open and analysis stays paused; 继续分析 tries again, for example after switching to KataGo or to an engine run directly on this computer.

- Under the 2027 rules' second draw rule (平局时，最先放弃着手一方胜, KataGo's button), a drawn count goes to the player who passed first, taken from the game record: the count window shows 黑胜（和棋，黑方最先放弃着手）, and AI Coach reports that game as B+ or W+. AI Coach takes off the half point KataGo gives the first passer before rounding its count, so its other results keep whole-point margins. AI Coach now plays by the main window's current rules and their komi, such as 7 for the 2027 rules or 6.5 for the Japanese (0.5 with a handicap, as before), instead of always 7.5, so a game no longer mixes the button with komi 7.5. The Japanese and Thai label for a drawn coaching game no longer reads "to draw a picture" (描く, วาด).

- The rules caption's menu offers the 2027 Chinese rules' two ways to break a draw where a game must have a winner (第九条): a draw goes to White, which counts like komi 7.5, or to the player who passed first, which is KataGo's button rule with komi 7; the caption names the one in use, and any rules caption too wide for the space between the two stones is drawn smaller. The rule set picked from the menu is now also the one new games start with: KataGo starts with its rules, a cleared board gets its komi on every engine, and the new-game dialogs offer that komi. It stays so until the startup rules are changed in the rules dialog.

- Clicking the rules caption at the top left of the main window opens a menu that switches the rules and the komi in one click: the Chinese Weiqi Association's 2027 trial rules (围棋竞赛规则（2027试行版）, in force from 2027-01-01: komi 3.5 stones, 7 points, so a game can be drawn), the 2002 Chinese rules (3¾ stones, 7.5 points), Japanese, ancient Chinese, Tromp-Taylor and Ing rules, and the full rules dialog. Chinese rules with komi 7 are shown as 中国规则2027; in a handicap game only the rules change.

- The count window (数子结果) shows a draw as 和棋 when the totals are equal, as they can be with a whole-point komi such as the 7 points of the 2027 Chinese rules, instead of calling it a win for Black by 0 points; margins drop a trailing ".0" (黑胜4目).

- Clicking the players' names under the board shows their live win rates beside them (柯洁 56.3% ●○ 43.7% 申真谞), updated as the engine analyses; a second click hides them again. They are hidden by default and the choice is remembered; names make room so the win rates never reach the stones.

- 显示 → 黑白胜率大字 opens a window of its own with Black's and White's win rates in large figures, on a black and a white card or as glowing seven-segment digits (right click to switch, or to keep the window on top). It follows the main board's position and remembers its style and place.

- Theme settings can enlarge and embolden the board coordinates (线条与字体 → 棋盘坐标: standard, large or extra large, and bold). Larger labels widen the board margin just enough to stay clear of the stones on the edge lines; the default look is unchanged.

- The empty-board hint ("打开棋谱、把 SGF 拖进来，或新建对局") only appears for someone who has never opened a game, and it steps aside as soon as the engine shows its analysis of the empty board instead of covering the candidates in the centre.

- AI Coach offers every level of the KataGo rank table, from 10 kyu to 11 dan with the strong half steps (强1段 to 强10段), and names the opponent by its Fox rank, with the KataGo level and real-world grade beside it. Each level plays with the settings of the HumanSL config it was measured with: kyu levels sample a pre-AlphaZero HumanSL policy, and dan levels search with their own profile, visits, PiKL lambda, exploration and temperatures, then play the move KataGo's genmove would choose. 强10段 and 11段 may search up to 20 seconds a move instead of 10, so slower machines still reach their 200 and 400 visits; faster ones stop at the visits as before. Clicking a row of the rank table picks that level. Saved 1–9 dan and 1–10 kyu choices keep their number; weaker saved kyu ranks become 10 kyu.

- The AI Coach setup sheet shows what the chosen opponent rank roughly equals on Fox/Tygem and as a real-world amateur grade, and opens a full KataGo rank table with the current opponent highlighted. The community-compiled table is a guide for picking an opponent, not a rating.

- Passing again after stepping back now enters the existing pass variation instead of creating a duplicate branch, even when that variation already carries analysis comments. Stones already did this; passes now match original LizzieYzy too.

- Invalid ordinary breadth drafts no longer overwrite effective engine values or persisted analysis metadata. Saving engine-game records after changing score-display mode preserves move-attributed summaries and personal notes; already-open custom-PDA editors also respect pending parameter restoration and current-engine eligibility.

- Analysis comments now show PDA and known nonzero analysis breadth independently, including small breadth values. Both engine slots retain breadth metadata through SGF save/load and history copies; older records without that metadata remain unknown. Ordinary breadth edits, checkbox changes and advanced settings share the effective value without relabeling results from the previous search.
- Engine games hide the ordinary breadth and aggressiveness toolbar groups from preparation through final restoration, including pauses and batch intervals. Layout changes and function search preserve the override without changing display preferences; analysis-mode games retain their game-parameter controls. Failed restoration ends the override while leaving unavailable engines non-editable.
- Genmove engine-game startup and handback preserve ordinary breadth preferences; human-game breadth snapshots remain scoped to human games.
- After an analysis-mode engine game returns a different foreground participant, the ordinary parameter fields show that participant's restored values while preserving ordinary configuration preferences.
- Advanced KataGo settings show the current engine's aggressiveness and breadth, matching the ordinary toolbar after an engine game or engine switch. Saving applies only edited parameters and preserves independent autoload preferences, including when the current parameter is disabled. Direct parameter editing stays locked until engine-game retirement and parameter restoration finish.
- CI lifecycle tests initialize the toolbar layout configuration explicitly and retain behavioral assertions for startup and restart without coupling them to numeric text formatting or menu refresh counts.
- The remote compute center now shows main/comparison and retained Zhizi engine connections and offers an explicit Zhizi-only engine disconnect, including after switching to a local engine. Independent analysis workers are outside this control and may remain connected; the dialog calls out this limit. Busy tasks and engine transitions are reported instead of being forcibly interrupted; other engine connections and the global fast-switch setting are preserved. Dismissed or superseded connection requests and closed transports cannot silently reconnect through stale callbacks or startup retries. Client disconnection does not verify that server-side billing has ended.

- Built-in Zhizi whole-game overview with the default 500-visit budget reduces sequential network waits between positions and requests more frequent analysis reports. It keeps the same analysis command, model, requested visits and full candidate variations; errors and cancellation still restore the foreground position before reuse.

- Opening a game record before starting any engine now allows clicking and dragging the winrate graph to navigate moves. Offline imports retain their rules without waiting for an engine reader; stale imports still cannot complete after the selected engine or game changes.

- Flash whole-game overview and whole-game deep analysis now use the selected built-in cloud engine with default analysis settings. Explicit dedicated engines and SSH settings are preserved, and incompatible idle analysis workers are closed before replacement. Starting immediately after a game import waits for board synchronization before sharing the connection; failed or superseded imports cannot leave stale analysis queued. Successful handback preserves the pending post-import analysis request while respecting pause and cancellation.

- Stopping automatic analysis discards already-admitted late results before they advance the game or mark branch/difference analysis complete. Valid progress from a shared Zhizi analysis session now renews its connection watchdog, preventing a long search from being mistaken for a stalled connection.

- Diagnostic logs and exported reports redact Zhizi account identifiers included in the service's startup messages.

- Engine startup diagnostics now identify explicit Windows loader error 206 and explain how to retry the complete portable package from a shorter folder, preserving the original error evidence and existing data instead of treating the failure as a generic DLL loading problem.

- AI Coach take-backs and blunder retries no longer send undo commands to the isolated foreground engine in hidden-analysis modes. Live-analysis games keep forwarding their take-backs normally.

- Windows final-package acceptance binds startup cleanup to the original launcher and child process identities instead of blindly trusting PIDs. Detected PID reuse or missing identity data prevents termination and remains visible in cleanup results while configuration and isolation resources are restored. Possible surviving descendants after an early launcher exit remain unverified, never silently counted as complete cleanup or terminated by ancestry alone.

- Windows installation and release guidance now distinguishes the NVIDIA full package's bundled
  runtime from optional downloads, and explains reinstalling the full package when runtime files are missing.

- AI Coach discards late review notifications after a game is closed, preventing the old session from refreshing a detached or replacement interface.

- On Windows, opening the system window menu with Alt+Space no longer stops a live-analysis AI Coach game. The ordinary Space shortcut keeps its existing behavior.

- AI Coach keeps localized win-chance and points-lost text inside its decision card. Long text wraps, and decision buttons stack when their translated labels do not fit side by side.

- AI Coach scrolls its side panel on short windows so blunder decisions and game actions never overlap.

- KataGo Auto Setup recovers when it is closed and reopened before a download or local model import finishes. Late results no longer leave the reopened window permanently busy, and stale import errors do not open dialogs after closing.

- Top menus keep shortcut hints clear of help buttons, preserve user-defined Quick Links names,
  and expose custom-layout shortcuts to screen readers after reopening the menu.

- KataGo Auto Setup keeps its existing interface while handling background work more reliably.
  - Runtime inspection and cache sizing run off the UI thread. Progress and cancellation remain available, and late results from a closed window are discarded.
  - Saving engine settings preserves concurrent profile changes and the selected default engine.
  - Automatic background optimization no longer opens progress or error popups; results remain available in the performance page.

- KataGo Auto Setup (一键设置) downloads are safer.
  - A weight listed on the KataGo networks page without a size or digest is no longer installed from a stopped download. It counts as whole only when the gzip file reads to the end.
  - Links on that page are followed only over HTTPS to katagotraining.org, and only to plain weight file names. A name with a folder in it can no longer write outside the weights folder.
  - Reopening the dialog during a download no longer hides its progress and leaves the dialog stuck as busy.
  - The official weight list shows the latest answer, and says it is loading instead of 暂时无法获取 while it loads.
  - The CUDA and cuDNN packages that TensorRT acceleration downloads are pinned by version and SHA-256, like NVRTC and TensorRT already were.

- KataGo Auto Setup (一键设置) fixes for NVIDIA and the experimental backends.
  - 切回 CUDA really switches back. After TensorRT was enabled, it used to rewrite KataGo Auto Setup to run TensorRT and keep it as the default.
  - Upgrading the engine of the TensorRT full package keeps the NVIDIA runtime beside it. The upgrade used to delete it, and a 3.66 GB download followed.
  - After updating only the program, an NVIDIA engine from the earlier full package starts as before. A changed engine catalog used to make it ask for a zlib DLL and suggest reinstalling.
  - The lightweight quick-curve model passes the DirectML and OpenVINO settings, as the main engine does.

- The players' names under the board are drawn the way LizzieYzy always drew them again, straight on the wood.
  - Black's name is in black, White's is in white with a dark edge, and the two stones sit between them as before.
  - The light plate added in #658 is gone. Users found it glaring, and it filled the bottom of the board under the first-line stones.
  - Names too long for the space now end with an ellipsis instead of being cut mid-word.

- AI 陪练's 边下边提醒 no longer calls playing safe a 缓手 once the game is decided.
  - When the game is all but decided for players of the rank, a move is pointed out only when it gives away 10 points or more (问题手) or 20 or more (恶手). Before, 4 points already made a 缓手, so the side far ahead was told off for safe moves.
  - Measured with HumanSL stand-ins from 10 级 to 9 段, this removes two to four 缓手 a game. 恶手 come up one to four times a game at every rank, so the win-chance thresholds stay the same for all ranks.
  - `scripts/measure_coach_ratings.py` repeats the measurement; `docs/ai-coach.md` has the numbers.

- AI 陪练's end of game is a short summary in the coach panel.
  - It shows 你赢了 or 你输了 with the result, the number of moves, and in 边下边提醒 the key mistakes (恶手) and hints, plus the take-backs.
  - 开始复盘 opens the usual analysis. 再来一盘 opens the setup again with the same choices.
  - In 边下边提醒 the panel lists the game's biggest mistakes. Clicking one opens the review at the position before it.
  - The game's own buttons step aside once it is over.

- Clawd, a small orange pixel buddy, stands on the AI Coach buttons and reacts to the game.
  - It waves hello when a game starts, watches the board while the AI thinks (scratching its head on a long think), squints happily at a good move, hops with a sparkle at a brilliant one, gets a puzzled ? at a slow or dubious move, startles at a blunder and sweats while you decide, points at the board when a hint is open, celebrates a win in confetti and gives a kind wave after a loss. It dozes off after 90 seconds on your turn. Click it to say hi.
  - It only uses spare room above the buttons, never covers text, and leaves the coach panel when the window is too short. It rests most of the time and wakes its timer only when its pose changes, so it costs next to nothing.
  - Hover over it and click × to hide it (it waves bye); 显示 Clawd under 更多设置 in the coach setup turns it back on.

- AI 陪练 now starts with a KataGo of your own that was set up for play only.
  - When its GTP config has no analysis.cfg beside it, one is made from the bundled template, as the flash analysis command already does.
  - When something is really missing, the error now says what, the analysis config or the weights, with a pointer to KataGo Auto Setup. Before, every missing piece showed 未选择引擎。.

- AI 陪练 cleanup.
  - Removed what was left of the training report and live correction that #338 retired: the report and move-assessment classes, the unused move evaluation in the HumanSL runner, the 复盘中 and 训练报告 states that nothing ever set, and their 29 strings in all 8 bundles.
  - `docs/ai-coach.md` replaces the outdated design QA page. It describes how the coach works now: the opponent, the ratings and their thresholds, hints, the panel and the setup.

- AI 陪练's first moves no longer stall on Apple Silicon.
  - The coach engine pads every GPU batch to four, so Metal compiles one GPU program, during 准备中, instead of up to eight during the game.
  - In a test game the AI's first two replies came after 1.5 and 1.8 s instead of 3.8 and 3.5 s.
  - Padding costs about 12% of the search speed, which the time limits of the move ratings absorb.
- The AI 陪练 setup dialog opens without freezing.
  - It checks the 99 MB human-style model in the background, showing 正在检查人类棋风模型…, instead of hashing it on the UI thread twice each time it opened.
- Pausing or cancelling the human-style model download now keeps what was downloaded, and the next download resumes from there. Before, 暂停 said progress was kept but deleted it. A file that fails its checksum is still discarded.

- The AI 陪练 setup is a new sheet.
  - **对手棋力** is one scale from 20 级 to 9 段. Pick it with a slider, − and +, or the arrow keys. It reads "3段 · 按3段棋手的习惯落子".
  - **The three training modes are cards**, each with a description; 边下边提醒 is marked 默认.
  - **执棋** is 执黑 / 执白 / 随机.
  - **AI 思考时间** (自然 / 快 / 慢) replaces 用时.
    - It only paces the AI's replies: 快 is about a second a move, 慢 a few seconds more.
    - The AI's move is chosen the same way, with the same 10-second search budget, whatever the pace.
    - A saved 1 minute or 不限时 becomes 慢, anything shorter 自然.
  - **职业棋风 and 网络 9 段 are gone.** A saved choice of either becomes 9 段.
  - **更多设置**: 让子, 贴目 and 从当前局面开始.
    - With a handicap you always take Black and receive the stones. Before, the stones went to whichever colour came up.
    - Komi is then 0.5.
  - The sheet follows the light or dark theme, opens with the focus on 开始对局, and scrolls instead of growing past a small screen.

- 边下边提醒 now stops on a 恶手.
  - The AI holds its reply, and the coach panel shows what the move cost, with three choices:
    - 重下这手 takes the move back;
    - 看 AI 推荐 circles the AI's choice on the board and says how often players at that level find it;
    - 不重下，继续对局 lets the AI play its reply.
  - The win chance bar marks the chance before the 恶手 in red.
- 边下边提醒 has a two-step hint: the 提示 button or H.
  - The first press shades the area of the board where the AI's choice lies, such as 左上角.
  - The second press circles the point and says how often players at that level play it.
  - The marks stay until you move.
- The coach panel's buttons keep to two rows; a hidden button no longer leaves a gap.

- AI 陪练 has a new mode, 边下边提醒, and it is now the default for new users; a saved choice of another mode is kept.
  - Analysis stays hidden during the game. Each of your moves is rated as soon as you play it: 妙手, 好棋, 缓手, 问题手 or 恶手.
  - Moves are judged by your win chance at the opponent's level, not by KataGo's own winrate and not by points.
    - The chance comes from KataGo's score lead, measured against how much games at that rank still swing from the position (the HumanSL model's score spread).
    - KataGo's own winrate sits near 0% or 100% once someone leads by a few points, so it missed big mistakes made after that. It also called a small endgame slip a disaster at every level.
    - A drop of 5% is a 缓手, 10% a 问题手 and 20% a 恶手.
    - Once the game is decided (below 5% or above 95%), the points given away decide instead: 4, 8 and 15 points. A 10-point mistake in a lost game is therefore not called a good move.
    - 妙手 is KataGo's choice where fewer than 10% of players at that level find it and their usual move loses ground.
  - The coach engine reviews each position while you think, so most moves are rated at once. The search is capped at 400 visits and 1.5 seconds, so a slow computer rates with less search instead of slowing the AI down.
  - The coach panel shows:
    - your win chance at that level, with a curve that grows with the game;
    - your last move's rating, its change in win chance, the points lost on a mistake, and how often players at that level play it;
    - a count of each rating and your latest rated moves.
  - Taking back a move removes its rating.
- During an AI 陪练 game that hides analysis, H no longer shows the policy heatmap, which gave away the answer. It says that analysis is hidden, as Space does.

- An AI 陪练 game now runs in a focused layout: the board plus a coach panel at the right, which replaces the bar under the board.
  - The panel shows:
    - the opponent and what it is doing: your turn, thinking, counting or game over;
    - each side's captures and time, and the komi;
    - your last move.
  - Its actions are 悔棋, 停一手, 认输 and 结束对局. Its buttons never take keyboard focus.
  - In 边下边分析 it shows your win chance from KataGo's live analysis as a number, a bar and a curve that grows with the game.
  - When the game ends, it shows the result in place of a pop-up over the board, and 开始复盘 returns to the usual analysis.
  - While the game runs, the comment, variation tree, candidate list, sub-board, captures and status step aside so the board stands alone. They come back exactly as they were, and the saved layout is never touched.
  - The board area's layout moved out of `LizzieFrame` into `MainContentLayout`.

- AI 陪练 games now end the way real games do:
  - The AI passes when the game is over. KataGo's own search decides, as in KataGo's human-imitation configs. It is asked once 40% of the board has been played, or right after you pass. Before, the AI never passed before move 200, on any board size, so small boards could not end.
  - After you pass, the AI passes too when playing on would gain at most a point. Under area scoring it still fills the dame first. Without this a losing AI kept playing inside its own area, because every move scored the same. When players of its rank would pass but KataGo still sees a point worth taking, it plays KataGo's move rather than a near-random human one.
  - Two passes in a row end the game. KataGo counts it; the result, such as 黑胜 3.5 目, goes into the game record and the training bar.
  - The AI resigns once KataGo has seen it lost for long enough, later for weaker ranks. Kyu ranks and 1 dan wait for 20 turns in a row below 0.5% and 40 points behind; 9 dan for 10 turns below 1% and 20 points behind. Neither resigns before 40% of the board has been played.
  - The new 认输 button resigns for you. The game stays on the board with its result, and 结束并复盘 leaves AI 陪练 as before.
- An AI 陪练 game can no longer be ended or broken by accident:
  - Space no longer ends the game. Keyboard focus used to start on 结束并复盘, so Space pressed it; the training bar's buttons now never take focus. In 实战后复盘 mode, Space no longer turns on the analysis the mode hides; a note says analysis appears after the game.
  - Browsing earlier moves (arrow keys, the mouse wheel, the move list) no longer ends the game or leaves the board refusing clicks. The AI's reply, or your next click or pass, brings the board back to the game's position, with a short note; that click only brings you back and does not play. If moves of the game were deleted, AI 陪练 ends and says why instead of stopping silently.
  - Delete and Backspace no longer delete moves during the game. A note points to the new 悔棋 button, which takes back your last move and the AI's reply, or only your move while the AI is still thinking. A reply that was already on its way is dropped.
- AI 陪练 opponents up to 5 dan now play like real players of their rank. Each move is drawn straight from KataGo's human-imitation model at full temperature, as KataGo's own `gtp_human5k_example.cfg` does, and only moves rarer than 1% are damped. Before, every move went through a KataGo search that discounted or dropped the weaker human moves. Measured on 84 positions from 3-dan games, the "3 dan" opponent lost 1.42 points per move, less than the model's 9 dan (1.51), and made blunders of 10 points or more on 0.7% of moves against 3.1% for the 3-dan model. Its most common move still matched human play (about 55% of the time), so games varied as before, but it rarely made a 3-dan player's mistakes. These opponents now need one model evaluation per move instead of up to 4,096 search visits. 6 to 9 dan, which the model cannot reach without search, keep the search until they are calibrated. Near the end of a game, KataGo's own 40-visit search still decides when to pass.
- The AI's pace now follows the position: under a second for an obvious reply, a little quicker in the opening, and several seconds when players of its rank would disagree about the move. It used to wait a random 0.8–4 s whatever the position. The time setting still caps the wait.

- Engine-vs-engine games in analysis mode set breadth (广度, KataGo `analysisWideRootNoise`, 0–2, 0 = off) and aggressiveness (激进度, `playoutDoublingAdvantage`, −3 to 3, 0 = neutral) separately for Engine 1 and Engine 2 in the new-game dialog. Each position's values are remembered and follow that position when colours swap. A new 对局参数 button next to 结束/暂停 in the separate top toolbar, and an 对局参数 item in the 棋局 menu (also available when the toolbar is combined into the menu bar or hidden), open a panel that shows each position's engine, colour and confirmed values, and 确定 changes one or both positions, one or both values, for the current game only; only the edited values are sent, play continues only after every one of them is confirmed, and the panel then closes (it stays open with the reason if a change fails). The next game starts again from the dialog values. When the whole batch finishes or is stopped, each engine gets back the breadth and aggressiveness it had before the batch. If an engine does not confirm a change, the game pauses and cannot be resumed until it is resolved. Engines that run their own PDA strategy (KataGoPda builds, or engines reporting a dynamic PDA) keep it: their opening aggressiveness must stay 0 and the panel cannot change it. While an engine game runs, the toolbar breadth/PDA fields and the advanced-parameter breadth/PDA editors are locked; the old 关闭广度 option for engine games is replaced by an explicit 0. Saving display or auto-load preferences in advanced parameters during a game no longer complains about unrelated thread settings.
- Polish the top menus (文件, 显示, 棋局, …) without moving anything. Every item keeps its place, name and order, and its own text for tooltips and accessibility:
  - Shortcuts written into labels, such as 保存(Ctrl+S) or 打开棋谱(O), and real accelerators show as one right-aligned column in a quieter colour, so labels line up and read cleanly. Only an exact key, optionally with modifiers, moves. Explanations such as 浮动主棋盘(保留原棋盘), mouse gestures, misspelled shortcuts, and engine or recent-file names stay as written.
  - Check marks are thin line ticks, shown only when an option is on, instead of a box beside every option. Submenus show a thin chevron. A menu reserves the column for marks and icons only when one of its items needs it, so 编辑 no longer indents its labels twice.
  - The highlight is a rounded fill inset from the menu's edges, in the theme's selection colour. Separators are the board menus' faint hairlines. Submenus get the same rounded popup as their parent menu instead of a square blue frame.
  - 显示 > 自定义布局 1/2 line up with the other labels, with the shortcut in the hint column and 设置 at the right.
  - Items, separators and popups are painted the same way under every look and feel (Windows, macOS Java looks and the native-looking mode), in all three styles. Rows are no taller than before, so the longest menu still fits small screens.
- Whole-game analysis with the experimental DirectML engine, or with OpenVINO on an Intel NPU, no longer pads every batch to the 64 positions the bundled `analysis.cfg` sets. These backends pad each batch to `nnMaxBatchSize`, and quick analysis evaluates one or two positions at a time, so each of those batches ran 64 rows. The analysis engine now starts with the batch size KataGo itself picks for a padding backend: about half the concurrent evaluations, at least 2 (2 for quick analysis). A size set in the engine command, or a smaller one in the config, is kept. This has not been measured on DirectML hardware; with Metal forced to pad the same way on an M4 Pro, quick analysis went from 2.45 s to 0.09 s per position. Engine acceptance times DirectML with the batch size the app now uses.
- Engine acceptance now times the app's whole-game quick analysis, the path the first Metal patch slowed down about 50 times without any check noticing. `probe_katago_focus.py` takes the shipped analysis config (`--analysis-config`) and runs the app's quick-analysis launch on 40 positions twice: with `nnMaxBatchSize=2` as a reference, then with the shipped config. It fails when the shipped config is more than 3 times slower and costs more than 2 s over the run. Release staging requires this timing for every hardware `PASS`, checks the config's SHA-256 and recomputes the verdict from the recorded times. The CPU and ONNX CPU smoke probes in the engine source workflows pass the pinned config.
- Release tooling can replace some engine archives and keep the rest: `stage_katago_source_release.py --targets` re-seals only the given targets against the current catalog, `transfer_pinned_source_assets.py --upload-local` uploads those archives to the Draft after checking them against the release commit's catalog, and the transfer workflow then copies only the archives the Draft still lacks. This is how the macOS engines with the Metal patch reach the next pre-release.
- macOS engine builds apply a reviewed KataGo patch (`scripts/katago_patches/metal-fixed-batch.patch`). Upstream's Metal backend compiled a new GPU program the first time each batch size appeared, freezing analysis for about 3 s several times early in each session, which also made 「评估此点」 look dead for up to 6 s. When the engine sizes its own batches, as with the bundled `gtp.cfg`, GPU batches now keep one padded size of about half the search threads: no freezes after startup, first visits after engine start in about 3.1 s instead of 5.7 s, and the same speed at the bundled 6-thread setting. A configured `nnMaxBatchSize`, such as the 64 in the bundled `analysis.cfg` that whole-game analysis uses, keeps upstream's dynamic batches: padding to it made quick analysis about 30 times slower. The patch is pinned by SHA-256, and builds, packaging, release staging and the installed-engine audit require it and the `-dirty` revision it produces. It ships with the next engine release; `metalPadBatch = false` restores the old behavior everywhere, and `true` also pads a configured size.
- When "Evaluate this point" (评估此点) is unavailable, the item keeps its name and says why: 「评估此点（需新版引擎）」 when the engine has no move focus, 「评估此点（当前不可用）」 for remote, SSH, dual-engine and game modes or while the engine starts. It used to read 「选点评估需要升级引擎」 or 「选点重点研究不可用」, so users did not recognise it as the same item. The tooltip for older engines now suggests 「只分析此点」 as a substitute as well as the full package.
- Polish the board's right-click menus without moving anything. Every item keeps its place, name and order:
  - The icons are one line-drawn set (`BoardMenuGlyph`). Each keeps the shape of the old picture, takes the menu's text colour and fades when its item is disabled. In the dark style, the bins, arrows and magnifier no longer disappear into the background. Blue and red stay only for the analysed and avoided points, as on the board.
  - Both menus use the app's popup style and thin separators. The stone menu no longer uses toolbar separators, which drew boxes around 回看, and its items have icons too.
  - 持续分析/不分析 shows its state with its icon. Its check box added a second column that pushed every icon to the right.
- Fix "Evaluate this point" (评估此点) dropping or ignoring points:
  - With a focus-capable engine, every evaluated point disappeared as soon as the automatic whole-game analysis finished. Handing the board back to the main engine resent the unchanged position, and the engine treated that as a new position. The hand-back now skips the resend while the engine is still searching the position the points belong to.
  - While analysis was paused, the item added a ring that never got any search. It now reads "Evaluate this point (analysis paused)" and asks to press Space to resume.
- Make the players' names under the board readable and darken the candidate table. The names sit on a light plate with the two small stones, in dark type, instead of black and white-outlined text straight on the wood grain (`BoardNamePlate`). The main window's candidate table takes the dark of the sidebar beside it, with a header row and alternating rows; the played move's rank carries a small "实战" tag instead of "1(实战)", each move's share of the visits has a thin bar under its number instead of a grey block behind it, and the played move's row keeps its colour by how far it falls short of the best move (`CandidateTableStyle`, which also replaces two copies of that colour ladder).
- Polish the main window's left column and the empty board. The game panel names its figures ("吻合度 54.4", "提子 4", "贴目 7.5") instead of "label:value" and a bare komi number, names the side to move after the engine status dot ("● 白走"; the dot is still green while the engine analyses and red otherwise), and no longer draws a faint line down its middle (`InfoPanelText`). The win-rate graph's legend sits in a band above the plot instead of over the curves, and the 100, 50% and 0 lines are labelled at the plot's left edge without changing its width, which move hit-testing depends on (`WinrateGraphFrame`); the current move keeps its red marker. The problem list puts the point and the points lost on one line in larger type when they fit, and still wraps in narrow sidebars. An empty board says how to start: open a game, drop an SGF file on the window, or start a new game (`EmptyBoardHint`).
- Redraw the top toolbar's icons as one set (`ToolbarGlyph`). They had mixed flat, filled, 3D and coloured styles at different sizes, and in the Apple style the brightening filter turned the selected stones and the blue and red analysis-area marks into blank white squares. Every icon keeps its place and its shape and is now a line drawing with one stroke weight, in the toolbar's text colour on light and dark toolbars, drawn rather than scaled so it stays sharp at every display scale. Colour remains where it means something on the board: the black and white stones, the blue and red area marks and the green move-rating dot. A selected tool shows a tinted backing instead of a glow picture. The selected stones and the alternate-stones icon were 24-pixel pictures in 20- and 22-pixel buttons, so their edges were cut off; every icon now has the toolbar's icon size. The pass button's tooltip now names its shortcut, P.
- Tidy the main window's toolbars. The top toolbar no longer grows a second row a few seconds after startup: the aggressiveness and breadth fields keep their place, disabled, while the engine starts, and are enabled once KataGo is ready (other engines still hide them). Its text buttons are as wide as their labels, the komi group lost its empty tail and the separators are narrower, so at 1600 pixels the whole toolbar now fits in one row (it needed about 1,740). The engine name in the window menu ends with a chevron, like the menu it opens. On the bottom toolbar, back one and forward one move sit next to each other, with the move field and Go to after the navigation buttons. The bottom Sync button is off by default because the window menu has a Sync menu with the same commands; Bottom tool bar > Custom items > Sync turns it back on, and its one command that was missing from the Sync menu, Force end trial mode, is now under Sync > Web Viewer as well. English labels read as words (StartAnalyze → Analyze, Goto → Go to, RawNet → Policy, WRN → Breadth and others), and Thai names breadth instead of WRN.
- Fix display errors in the main window without moving anything:
  - **Title:** during automatic analysis it no longer runs the app and engine names together ("next-devKataGo - 搜索/秒"), it leaves out the speed when there is none, and player names are spaced.
  - **Status line under the win-rate bar:** it names the side that leads ("白领先 7.3 目" instead of "黑领先:-7.3"). The previous move appears on the same line only when both positions are analysed, without the empty "(#  )" or the "-0.0%" at the start.
  - **Win-rate bar:** warm white with an outline and a 50% mark, so Black's share stays visible. Its ends read "黑 0.8%" and "白 99.2%".
  - **Engine status at the bottom left:** one small line (engine, state, then the Space and X hints or the retry notice) instead of three large lines that covered the panel above, which now gets that space back. While a loaded game is analysed it says "自动分析中" instead of "分析 暂停".
  - **Rules names:** KataGo's Japanese and Korean rules are named again instead of "其他规则". The presets had `friendlyPassOk` true where KataGo reports false, and territory rules now keep their name whatever that field says.
  - **Candidate tables:** for the played move, the winrate and score read "99.2 ↓0.1" instead of being cut to "↓-0.1(99...".
- Fix the comment area on macOS losing Latin characters. The "%" after every winrate was always missing ("胜率: 5.1"), and digits or colons often were too ("不确定度: 1  .0" instead of "不确定度: 13.0"). Swing drew its HTML text through the JDK path that, on macOS, draws the Latin glyphs of a run blank when the run also contains Chinese, Japanese or Korean, and keeps them cached blank for that font size, the bug fixed for the status line in #646. HTML text panes now resolve their fonts with kerning, which makes Swing lay the text out with TextLayout (`KerningHtmlEditorKit`). This also covers the message dialogs, the help texts in the settings dialogs and the AI commentary dialog.
- Make the automatic analysis of an opened game start every time, and draw the winrate graph while whole-game analysis runs. When the analysis engine in the settings named a program that is gone, typically the KataGo of a copy of the app that was since moved, updated or deleted, automatic analysis failed silently on every game and the main engine went back to pondering, so some games were analysed and others not. Such a setting was kept unchanged once it had been marked as customised. At startup a command for a bundled KataGo that is gone now points at the running app's own KataGo, keeping its options, and automatic analysis uses the main engine while the configured program still cannot be found (logged once in `logs/app.log`). Flash analysis (整盘速览) now fills in the winrate and score graph as results arrive, like automatic analysis, instead of only when it has finished. Relocating bundled commands moved out of `Config` into `BundledCommandRelocation`.
- Add game phases and tick marks to the strength estimate. The rank scale is now one unbroken track, filled in one colour up to the rank, that marks 10k, 5k, 1d to 9d, pro, top pro and AI, and gives the amateur dan ranks the most room, so 1 kyu and 2 dan no longer sit almost on top of each other. A new Phases tab splits the game into opening (moves 1–60), middle game (61–150) and endgame. Each phase has a card with both sides’ estimated ranks on one ruler, each side’s best and weakest phase marked, and which side played it better; a line below names the phase each side may want to review. The two boundaries can be dragged or moved with the arrow keys and are kept for later games, and Detailed data lists every figure of every phase. Centred texts in the dialog are measured once per width, which makes its layout about ten times faster.
- Make the strength estimate dialog usable without knowing its jargon. A game without analysis shows "This game has not been analyzed yet" with one "Analyze the whole game" button and its progress, and the figures appear and keep updating while the analysis runs; a partly analyzed game says how many moves are analyzed and offers to analyze the rest, and a game too short to estimate says so. The models are called Standard and Human style, each with a sentence on what it does, in a menu that also holds Import model. Choosing the human-style model before its one-time calculation explains it and shows one "Start calculation" button with progress, the switch that prepares it while analyzing (with what that costs) and the size of the first download; otherwise its status and switch appear only under the human-style figures. Every figure explains itself under the pointer (info marks on the comparison rows and detail rows, the match ring and the confidence chip), and the subtitles, notes and HumanSL statuses are reworded in plain language in all eight languages. The dialog's main-window glue moved out of `LizzieFrame` into `StrengthDialogHost`.
- Redesign the strength estimate dialog as a match report: Black on the left and White on the right, told apart by stones instead of red and blue. The assessment shows each side's rank in large type on a scale from amateur to AI with a confidence chip, over paired bars for the AI top-choice rate, good-move rate, score losses and moves. The match view shows each side's overall match as a ring and the move hit map as lanes of marks that highlight under the pointer. The performance view mirrors both sides' move-quality tiers around the tier names, with a strip per side for the whole mix. The detail data is one table for both sides, and the match details chart uses the same look. The dialog has a dark variant for the Apple style, uses one segmented control instead of three framed tabs, updates in place when the model changes or HumanSL is run instead of closing and reopening, and scrolls instead of clipping on small screens or with large fonts. Ranks no longer lose their digits on macOS ("业余9 0段"). Fix the rank ranges "4-5 那么" and "11-15 九" in Chinese, the Thai placeholder "__ระดับ LZP0__", Korean using one word for both mistakes and blunders, and the machine-translated dialog texts in Japanese and Korean. The dialog moved out of `LizzieFrame` (3,200 lines) into `Strength*` classes, and its 1.9 MB of background and stone images are no longer bundled.
- Redesign the problem-move panel. The Black/White switch now shows how many problem moves each side has and sits beside a sort chip that opens a menu, replacing the white drop-down box. Each row shows a stone with the move number, the point and the points lost, with the winrate loss on the right above a bar scaled to the worst move. The repeated colour, "winrate loss" caption and visit count left the row but stay in its tooltip and screen-reader name. The evaluation status reads as a status line instead of a button, the scroll bar is slim, and narrow sidebars and large fonts still wrap instead of clipping.
- Fix the status line under the win-rate bar on macOS losing its digits and punctuation ("黑领先 4 最后一手 19 8" instead of "黑领先:0.4 最后一手: +19.8%"). When the label was too large and its size was capped, the font was rebuilt without its kerning attribute. That sent the text through a JDK drawing path that, on macOS, draws Latin glyphs blank in a string that also needs a fallback font for Chinese, Japanese or Korean, and keeps the blank glyphs cached for that size. The fitted font now keeps the attribute (`FittedFont`), which also fixes the same labels in the move-list window.
- Add an architecture budget to CI: the largest classes, references to the global `Lizzie.*` fields and engine-to-UI package references may no longer grow (`scripts/check_architecture_budget.py`, ADR 0004). Add `AGENTS.md` with the build, threading, security, test and localization rules for coding agents, and design notes for the engine-session refactor, on-demand browser/readboard components and slimmer release assets.
- Fix the KataGo rules editor sometimes staying open after the engine confirmed the new rules: the status watcher could read the confirmed result a moment before the rules operation completed, then never look again.
- Format all Java sources once with google-java-format and check formatting in CI (`fmt:check` in the java-linux job). The formatting commit is listed in `.git-blame-ignore-revs`.
- Restore the toolbar breadth checkbox and value field after ordinary KataGo startup, restart and engine switching, without opening the Fox AI dialog. Breadth no longer requires unrelated flash-analysis commands; exclusive-task, failed-restoration and genmove restrictions remain in force.
- Move KataGo heat-map (`kata-raw-nn`) parsing out of `Leelaz` into `analysis.gtp.KataRawNnResponse`, the first step of the engine-session refactor, with tests that lock the existing heat-map behaviour; the pass probability is no longer read as a policy row on 2-wide boards.
- Drop the unmaintained SwingX 1.6.4 library (2013); its only remaining use was an operating-system check, now `OsPlatform`. This also removes the dead `maven.java.net` repository its parent POM declared, which made every CI build log a PKIX error while resolving dependencies.
- Make the test suite faster and more deterministic: silent-engine snapshot tests use a 1.5 s instead of 5 s no-response timeout (the exact-snapshot contract tests drop from 46 s to 19 s), JDK classes that cache `os.name` are initialized before tests simulate another platform, and five races that failed on loaded CI runners now wait for the state they assert. An opt-in parallel mode (`-Dsurefire.forkCount=0.5C -Dsurefire.reuseForks=false`) runs one JVM per test class for local use.
- Translate the Diagnostics and Logs dialog, the flash-analysis engine reuse messages and the ReadBoard WebSocket notice into Japanese, Korean and Thai, and the flash-analysis and ReadBoard texts into Traditional Chinese (Taiwan and Hong Kong); 320 strings in total were still shown in English. `scripts/list_untranslated_strings.py` lists strings that are still English in a translated bundle, and CI now fails when a change adds new ones.
- Record everything the app prints to standard error in `logs/app.log` as well. Hundreds of older error paths only call `printStackTrace()`, which a packaged app without a console used to lose, so those failures were missing from exported diagnostic bundles.
- Analyze pasted or imported setup positions with engines that cannot read local snapshot files, such as KataGo started from a `.bat`/script launcher or over SSH (#627): when the engine advertises KataGo's `set_position`, the position is restored in-band and real moves are replayed, without writing a host file. White-to-play setups without later moves use this path only for engines that are told the side to play in each analysis command; other engines still stop with the existing explanation.
- Run frame refreshes requested by engine output threads on the Swing event thread, coalescing bursts into one pass, so appending engine winrates to comments and other UI updates no longer race the event thread.
- Update the embedded browser (JCEF) from Chromium 127 (July 2024) to Chromium 152.0.7977.83 (jcefmaven 152.0.6), and accept Yike sync messages only from the main frame of a Yike window on yikeweiqi.com, so other pages or embedded frames cannot inject games. Every JCEF version and checksum pin in the packaging scripts and release workflows is now checked against the bundle helper by a script test.
- Remove the retired lizzieyzy.cn kifu-sharing features (account login, SGF upload and editing, private and public kifu search). The server no longer resolves, yet function search could still send the saved account to it over raw TCP with a key published in the source; the domain is due to expire on 2026-12-24. Existing configurations drop the plaintext share account and share labels; Ctrl+E and Alt+B stay unbound.
- Verify SSH host keys for remote engines: the first key a server presents is recorded in `ssh/known_hosts` under the work directory, and a changed key or a switched key type is refused before any password is sent. Remote engines now use Apache MINA SSHD instead of ganymed-ssh2, so modern OpenSSH servers and OpenSSH-format key files work, key-file login honours the configured port, and the user's own `~/.ssh` keys and config are never used. Saved SSH passwords move from the configuration file into macOS Keychain, Windows DPAPI or the Linux Secret Service (kept as before when none is available).
- Stop retrying permanent snapshot-file preparation failures after SGF imports, keep the imported position available, and explain the failure. Continue retries the full acknowledged synchronization so a direct local engine or repaired directory permissions can recover; script/SSH launchers still cannot read host snapshot paths.
- Hint in the KataGo rules dialog when the current game's komi differs from KataGo's default for the edited rules (6.5 for territory scoring, 7 for New Zealand and button rules, otherwise 7.5). The hint updates as rules are edited and when the dialog is reactivated, never changes komi, and is not shown for handicap games or when composing engine-game match rules.
- Keep ordinary candidate markers visible while the first asynchronous variation preview is pending, including reentry after leaving a candidate and floating-board editing. Replace them only when the complete preview is ready; preserve existing previews during direct candidate switches and discard cancelled results.
- Play the stone and capture sounds for engine-vs-engine game moves and passes again, in both genmove and analysis modes, controlled by the existing global "Play sound" setting. Only committed moves sound; rejected or stale engine responses stay silent, and an audio failure never affects the game. Stepping forward through history now always chooses the sound of the move being entered.
- Accept common SGF rule declarations such as `RU[cn]`, `RU[jp]`, `RU[kr]`, `RU[GOE]`, `RU[NZ]` and KataGo's own preset spellings instead of rejecting them as invalid; unknown declarations still stop with the existing rules prompt. Add the Ing (GOE) and ancient-territory presets with KataGo's fields, an Ing (GOE) button and engine-game option, and a "pass before removing dead stones" row in both rules editors (disabled for territory scoring while preserving imported values). The Tromp-Taylor button now sets KataGo's no handicap bonus. Rule names in the status bar and saved SGF comments are shown only for exact presets, so Tromp-Taylor, AGA and New Zealand rules are no longer labelled Chinese.
- Clear the local board when starting contribution mode without forwarding to the stopped foreground engine, preventing a delayed self-conflict warning while preserving real exclusive-task admission and SGF synchronization.
- Report contribution startup failures under their original launch identity, distinguish missing distributed-training support from server-rejected builds, and stop retrying either permanent error. Require parsed game data or a valid game-start log for readiness, drain both output streams within bounded deadlines, limit each user start to four launches including one evidence-based certificate fallback, and discard stopped or replaced UI callbacks.
- Classify contribution errors independently of UI dispatch so a busy event thread cannot turn a permanent failure into another launch. Preserve bounded stream cleanup, genuine readiness, and attempt-fenced game display and failure presentation.
- Keep contribution output notifications outside the lifecycle monitor so errors and EOF finish while a modal dialog remains open; fence dismissal against the original owner and launch. Restrict automatic certificate-path recovery to local commands, and require contribution startup and local-clear regressions in the Linux and Windows engine-process CI gates.
- Add "Configured Engines..." to KataGo distributed training settings: choose a saved local engine to fill in only its executable path (normalized and quoted as one argument). Analysis arguments, models and configs are not copied; selection does not save, launch or switch engines. The saved path is a snapshot that later engine-list edits do not change. Remote, launcher, script, empty and missing-file entries are shown with a reason and cannot be filled; listing an engine does not mean it supports contribution.
- Use cancellable, visits-bounded searches for eligible built-in Zhizi automatic game analysis after checking capabilities. Accept complete natural results without per-position stop commands, and restore borrowed search parameters, rules and the latest board before cancellation or manual handoff releases the engine. Other engines and unsupported sessions retain their existing analysis path.
- Set eligible Zhizi finite searches to a 10000-centisecond output interval so natural completion exposes the completed root budget. Keep continuous-analysis intervals, visit budgets, terminal validation and recovery unchanged.
- Complete failed Zhizi search-parameter restoration outside engine arbitration so concurrent snapshot navigation can return and the borrowed engine is marked unavailable exactly once.
- Align automatic-analysis regression fixtures with explicit request ownership and reader-bound foreground leases, preserving manual Yike completion coverage.
- Prevent repeated bundled KataGo profile creation across restarts when a manual default engine and a custom analysis command use different weights. Keep Auto Setup ownership and selected weights, including explicitly selected legacy weights, across renaming and restarts, while preserving user-edited commands and historical entries with unconfirmed ownership.
- Keep pending game imports recoverable when comparison mode is exited during a local engine restart, including exit before the queued restart notification is delivered: retain the admitted restart token, then reconfirm the remaining primary engine before releasing the import gate and resuming analysis.
- Show foreground recovery guidance on the first Space or analysis-button operation even while automatic quick analysis is retrying after a failed handback; preserve pause intent and the task, while keeping normal pause/cancel behavior for healthy engines.
- Resume pending game synchronization after an explicit local engine restart, so changing games after a quick-analysis handback failure no longer leaves Space blocked. Reconfirm rules and position on the new reader, preserve pause and failure gates, and reject stale game or engine callbacks.
- Explain when automatic quick analysis cannot hand the current engine back: show "engine state not restored" with the failed stop/restore cause and the existing "Restart current engine" menu action instead of "Engine is loading...", and answer Space or the analysis button with one recovery prompt while keeping analysis paused, the engine unchanged and replaced engines unaffected.
- Prevent false initial-stop timeouts when quick analysis borrows the foreground engine: keep unrelated numbered replies out of the move-focus probe, and let the lease consume its own stop acknowledgement and terminal boundary on the current reader. Preserve pause, stale-reader isolation, and existing failure handling.
- Let the Beta channel compare signed GitHub stable and test releases, select the highest valid version without downgrading or falling back to an older package, and retain a non-blocking warning when one candidate cannot be checked; preserve Stable source selection (#578).
- Show complete suggestion rows within the existing panel, tightening safe cell padding only when it fits one more row; align settled scrolling to row boundaries and preserve browsing position through resizing without changing fonts, candidates, or board sizes (#579).
- Keep live suggestion values and ordering current while retaining row density and browsing position; clamp the scroll range when candidates shrink or clear, including refreshes during resizing and panel collapse (#579).
- Serialize candidate-preview retirement with final publication and renderer consumption; run variation replay steps on the event thread and prevent cancelled replays from restoring stale lengths (#347).
- Preserve independent-board candidate actions when opening their context menu, step backward within the captured preview limit, route ordinary arrow keys to the selected second-engine variation, and retire all candidate previews when entering score mode (#347).
- Keep asynchronous candidate-preview navigation at its first move without changing game history; preserve frozen PVs and advance independent-board and second-engine Page Down requests through the selected variation (#347, #577).
- Keep source-board floating candidates visible until the first complete preview is ready, preserving the transparent overlay's hover target during background generation (#347).
- Keep the complete visible variation while stepping or switching candidates, then replace it atomically; comma and middle-click apply the visible PV and prefix while its replacement is pending (#347).
- Keep candidate markers hidden while a selected preview is being replaced after stepping or switching points, preventing a flash of idle suggestions before the next complete image (#347).
- Generate complete candidate previews immediately on one shared background worker for main, independent and floating boards; coalesce analysis updates fairly, publish matching stones/shadows/annotations together, and reject stale results after input, geometry or window-lifecycle changes. Remove the fixed hover delay (#347).
- Capture candidate variations before their preview is drawn so stepping, comma and middle-click use the selected PV; share isolated stone, shadow and annotation generation across main, independent and floating boards, preserving frozen PV visits and explicit refresh (#347).
- Capture isolated variation inputs for main, independent, floating, history-hint and secondary-board previews; simulate long variations with private working arrays while preserving PASS, snapshot metadata and existing display scheduling (#347).
- Wait for the current engine startup/switch to settle before restoring an imported SGF, so games opened with the Windows EXE also start their automatic quick curve; preserve pause and retire continuations after replacement, failure or shutdown.
- Decode professional ranks in Fox game lists as P1–P9 instead of 83–91 dan, while preserving online dan and kyu ranks for both players.
- Keep simplified variation-tree images bound to the current history, selected node and viewport; discard late drawings and repaint accepted images on the event thread without requiring another input. Preserve preview selection, navigation and viewport clipping.
- Scan diagnostic secret lines once during export, preserving complete GTP analysis lines, credential and path redaction, session aliases, and original line endings.
- Restore Chinese ancient rules as a standard engine-game choice using the existing `stone-scoring` preset; recognize equivalent saved rules without rewriting them and preserve non-equivalent custom parameters (#549).
- Show concrete engine startup and synchronization failures in the diagnostic window even without a retained startup snapshot; preserve the failure reason and command in copy/export actions and keep local Windows command-line diagnostics available (#555).
- Restore opt-in search-thread changes for the current KataGo process, including explicit remote requests, with confirmed readback and stale-process isolation; preserve saved thread sources and PDA/WRN auto-loading, and make advanced-parameter help match the dialog theme (#558).
- Keep the advanced-parameter thread checkbox reachable by mouse at all three font sizes (#558).
- Keep confirmed thread overrides checked for the same KataGo process; clearing a local override confirms a safe restart from the current saved source, while remote connections explain unsupported source reset and unknown reconnect provenance (#558).
- Show the current process's last confirmed thread count immediately while refreshing in the background; indicate loading or refresh failure and preserve in-progress edits (#558).
- Preserve imported SGF dates, including Fox downloads, partial dates and multi-day expressions, through editing and repeated/background saves; leave missing dates unknown while new games retain their creation date.
- Restore the textured default workspace background consistently for fresh and existing configurations, while retaining explicit background colors and custom wallpaper.
- Update the bundled default B11 Transformer to the official 2026-09-12 `kata1-tf3-b11c768-s11750M-d6216M.bin.gz`, with verified size and SHA-256 across Auto Setup and all release package checks; keep the pinned KataGo engine, optional B10/HumanSL models, and existing users' weights unchanged by core updates.
- Capture SGF save snapshots on the event thread and write them safely in the background; unify save dialogs under the main window and preserve the full live variation tree when exporting the current branch.
- Preserve all installed weight candidates after switching models, so bundled weights remain available without downloading again.
- Keep ownership-display menus and SGF save dialogs usable without an engine; restore save modes and the original analysis state when saving is cancelled.
- Resolve SGF extensions before overwrite confirmation in all save dialogs, preventing silent overwrites for names containing `sgf` and duplicate uppercase extensions.
- Keep diagnostics actions visible after asynchronous size estimates, constrain long metadata to the available width, and fit initial dialog bounds to the current monitor work area (#536).
- Explain engine startup failures with Windows status codes, explicit DLL errors, existing KataGo runtime checks, and bounded process output; preserve the error and command layout with separate details, copy, and diagnostic export actions (#535).
- Record startup errors and late process output in ordinary WARN logs under the original engine and launch identity, and attach the displayed failure to diagnostic bundles (#535).
- Review measured live/whole-game KataGo recommendations separately, bind them to engine/model/config/GPU identity, and apply or restore scene-specific settings only after explicit confirmation.
- Simplify engine-game rule selection to Chinese, Japanese/Korean, AGA/BGA, New Zealand, Tromp-Taylor, and custom rules; use matching rule-family names during games and preserve saved preset parameters until explicitly changed (#516).
- Keep komi controls, game-info editing, and score-graph rendering usable after engine startup failure; cover the no-engine desktop paths in required regression tests.
- Apply current-game komi changes through both engine participants, wait for acknowledgements before committing, preserve pause intent, and end the batch safely if synchronization fails (#518).
- Fix ordinary batch analysis rejecting its own startup; preserve batch ownership through engine handoff and file continuation, and clear failed or cancelled batches so analysis can be retried (#523).
- Preserve renamed bundled KataGo profiles across restarts, Auto Setup, and portable package moves using persistent ownership independent of display names; protect user-edited commands (#521).
- Read KataGo model names from bounded native weight headers so replacing `default.bin.gz` updates engine labels, Auto Setup catalog matching, and compatibility hints; retain distinct names for unlisted Transformer versions (#520).
- Replace isolated point evaluation with equal-weight, multi-point focus in the current supported local KataGo search tree; adopt and save ordinary analysis, retain attention outlines after targets complete, and preserve focus across identical ReadBoard frames (#414).
- Use KataGo root visits for ordinary analysis totals and budgets, preserve same-stream evaluation updates and cache depth protection, and retain exact root counts, candidate order, and edge allocation in SGF (#414).
- Allow fresh point evaluation after returning to an accepted ReadBoard position without another helper frame; validate position semantics and engine synchronization, and reject malformed or stale frame publication (#444).
- Add isolated local Xvfb acceptance for real search input, settings persistence across JVM restarts, and real-engine quick-analysis completion and pause, with bounded execution and retained evidence.
- Require seven real engine-process lifecycle and recovery scenarios on Linux/Xvfb and native Windows, with isolated evidence and fail-closed CI aggregation.
- Check each release shell script individually, discover ordinary integration tests automatically, and reject missing or skipped critical logging-smoke execution in local and hosted CI.
- Restore exact engine snapshots through safe per-target absolute or working-directory-relative SGF addresses, rejecting isolated local transports before board mutation.
- Show engine startup diagnostics for primary and secondary engines outside first-launch onboarding, including missing executable and model/config path errors.
- Ignore delayed primary-engine startup diagnostics after engine replacement so they cannot cancel a newer engine game.
- Preserve GTP command-list response boundaries during startup so automatic analysis and foreground quick-analysis capability discovery complete correctly.
- Resume current-position analysis after automatic SGF quick analysis returns a shared foreground engine, preserving user pause and avoiding duplicate position replay or analysis restarts.
- Prevent engine startup retry from deadlocking with a queued synchronization-failure presentation.
- Add offline function search from the toolbar and `Ctrl+K`/`Command+K`, covering menus, toolbars, board actions, and settings with multilingual queries, categorized browsing, current availability, and navigation to original controls and confirmations.
- Require the Linux/Xvfb desktop CI lane to execute both localized real-input function-search chains, rejecting missing or skipped evidence while retaining bounded probe artifacts and result counts.
- Require the Linux/Xvfb desktop CI lane to execute the production engine startup, snapshot restore, analysis, stop, and clean-quit process smoke, rejecting missing or skipped lifecycle evidence.
- Bind searchable settings to stable IDs when their rows are created, preserving navigation across row reordering and checking for missing or duplicate targets.
- Refresh function-search availability outside result painting while keeping visible states live and rechecking actions before activation.
- Preserve Windows CI stall evidence with per-test JUnit events, paired process/thread snapshots, bounded execution, and owned-process cleanup before artifact upload.
- Split CI into independent repository, script, and Java jobs with grouped local entrypoints and a unified `ci-required` gate; retain the existing required-check names during migration.
- Save KataGo rule preferences on confirmation and close the settings dialog after successful application.
- Keep SGF rule-failure navigation local until explicit confirmed restore, preserve trial-return rules and positions, and resume both comparison engines after synchronization (#448).
- Keep thread-source controls visible and locked to CFG for empty or unrecognized local targets, without explanatory warnings (#437).
- Keep remote connection labels with their fields after deferred Swing layout, align thread-source controls with the adjacent benchmark action, and show only current thread policy status (#437).
- Keep thread-source labels aligned across local and remote entries, use concise benchmark button labels, and clear stale tooltips when switching targets (#437).
- Avoid save prompts and accidental engine creation for untouched empty rows in engine settings, while preserving edits to new and existing entries (#437).
- Start KataGo performance checks from any saved local engine entry, preserve its complete GTP inputs and independent results, and support GTP-only configurations and first-run OpenCL tuning (#437).
- Store KataGo thread sources, recommendations, and Apple tuning profiles per saved engine; preserve entry ownership across edits and benchmarks, and safely reload CFG settings (#437).
- Keep remote KataGo search threads server-managed across initialization, local benchmark results, and legacy thread settings; show remote ownership in engine details and reject nonlocal benchmark targets (#437).
- Preserve local moves after stopping ReadBoard synchronization and retire obsolete placement confirmations and queued output (#432).
- Preserved diagnostic log record boundaries and stack-trace whitespace during export without weakening privacy redaction (#431).
- Made diagnostic export estimates describe approximate uncompressed content, pruned proven irrelevant archives before reading using native Windows file identities where needed, and displayed publication success independently of folder opening (#430).
- Wait for confirmed engine positions before starting ordinary analysis after moves and history navigation; resume ReadBoard analysis once at the final synchronized position while preserving valid node caches (#429).
- Preserved complete custom match rules, distinguished official rule presets, clarified unverified participation, and enabled match-rule inspection from independent-board shortcuts (#422).
- Run custom local KataGo `benchmark` commands as slot-owned, cancellable tasks with streamed output and exit-code results (#423).
- Prevented KataGo rules dialogs from interrupting engine games while their participants remain occupied (#421).
- Added CI to build the shaded jar on push and pull request.
- Added Dependabot configuration for Maven dependencies and GitHub Actions.
- Added installation, troubleshooting, maintenance, and release-process docs.
- Added Japanese and Korean install guides.
- Unified the project wording around Fox nickname search and novice-friendly account wording in docs and UI strings.
- Polished the repository landing page, community health files, and multilingual README structure.
- Added internal release metadata generation and a validator that keeps public releases limited to the main novice-friendly assets.

## 2026-04-17 - Board Sync Entry Recovery

- Restored the Windows board sync entry so users can still open the feature even when the legacy native `readboard` folder is not bundled.
- Added a guided download prompt that opens the maintained `readboard` releases page when the legacy helper is missing.
- Added regression tests for the missing-helper prompt flow and the new localization keys.
- Historical tag at that time: `2.5.3-next-2026-04-17.1`

## 2026-03-16 - First Maintained Release

- Restored Fox kifu sync for the maintained fork.
- Switched the user-facing flow to Fox ID input instead of username lookup.
- Published practical multi-platform release assets, including Windows, macOS, and Linux packages.
- Added macOS Intel dmg packaging alongside Apple Silicon packaging.
- Bundled KataGo and default weights in the main all-in-one packages.
- Historical tag at that time: `2.5.3-next-foxuid-2026-03-16.2`
