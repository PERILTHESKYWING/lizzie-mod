# Changelog

What changed in this mod, the newest first. **Help → Update LizzieYzy (mod)** brings you all of it.
What LizzieYzy Next changed before is in [its own list](https://github.com/wimi321/lizzieyzy-next/blob/main/CHANGELOG.md).

## Unreleased

- **Four houses** in Progress: Wind goes far, Fire stays close, Forest builds high and Mountain builds low. Lizzie
  finds your house from the first 100 moves of your newest games, measured against what is usual at your level and
  among the others of the same years. The new page shows why it is your house, everybody of your library on a map, the
  houses you were in before, and lets you choose when two fit equally well. Crests stand beside the names in Players,
  and all of it is on the phone, too.
- The downloads on the GitHub page come out every day again when the program changed. Before, all of them waited when GitHub had no free Mac to make the Mac files; now only the Mac files wait, and they are tried again the same day.
- Your ghost can play exactly as strong as the player it copies. It looks at hundreds of moves from the player's own
  games and makes the ghost lose as many points a move, in the opening, the middle game and the endgame. The page shows
  both numbers side by side, and you can make your ghost 1, 2 or 3 ranks stronger.
- Your ghost has new settings: how strong it is, how many games it learns from and whose openings it plays. Another
  player's ghost can also be as strong as you are.
- Your ghost learns from up to 2,000 of your Fox games instead of 60.
- The list of players with a ghost can be searched by name.
- Fox games: getting more than the newest 100 games of a player works again.
- **Play sound switches off every sound.** Settings → Play sound only silenced the stones: the music from the Train menu
  and the countdown went on, also after a restart. Now it silences all of them, and the music has its own switch right
  below it.
- **Music without the long silences.** The music that follows the game was silent for more than half of the time, up to 7
  seconds in a row. Now low strings carry on under the melody, and every second phrase answers the one before it.
- Your phone can use this computer whenever it is on, also while Lizzie is closed: analysis, bots, Progress and saved games. A small helper without a window starts with Windows, gives way while Lizzie is open, and installs new builds of Lizzie by itself while it is closed. Settings → Phone → "Also while Lizzie is closed" turns it off. (Windows)
- New front page on GitHub, in simple words with pictures, and real downloads: one click for Windows, Mac (Apple chip or Intel chip) and Linux.
  - The download for a PC without a graphics card comes with a network that is about five times faster there.
- Second part of the bug hunt over the whole app and the phone app: 64 fixes.
  - Theme: Choosing another theme or stone style now changes the stones on the board right away, not only after the next move.
  - Board: The small board no longer shows territory with Black and White swapped when a side's candidates are hidden or Think first is on.
  - Board: "Show all move numbers in branch" and Try mode show the move numbers again; with the standard settings nothing appeared.
  - Board: The coordinates below the board come back after the heat map, and every board window follows a change of board size.
  - Board: Win rates and scores on the board stay Black's during engine games when that is asked for, and the next move's score is written like the candidates'.
  - Board: The separate board window follows a change of coordinate style, and a window with a plain background colour no longer repaints it all the time.
  - Board: The small board no longer keeps the stones of the last game when another one is opened while the mouse rests on it.
  - Board: Leaving Thinking or Double engine mode no longer leaves a second board painted over the window, and Thinking mode shows no small board on its big one.
  - Board: Captured stones in a variation disappear on boards in a plain colour too, and candidates fit on boards with a picture of your own.
  - Graph: Clicking or dragging to the right end of the win rate graph reaches the last move again.
  - Graph: The win rate graph can be clicked while a game is being analysed; most clicks did nothing.
  - Graph: The win rate graph keeps the game's curve when you try another first move or branch off at a move that was not analysed.
  - Analysis: The share column of the candidate list no longer shrinks because of the row for the move actually played.
  - Analysis: Where a game forks, the move list and the accuracy count the move of the line shown, not the one from another branch.
  - Save: The list of quick saves opens again when the picture of one of its games is missing or damaged.
  - Grill: The suggestion window no longer gives the answer away during Grill Me and Think first.
  - Grill: A game started in the middle of a Grill Me round can be played, and no longer changes which best moves are shown.
  - Grill: Grill Me fits in a laptop's window: no button lies below its edge any more.
  - Grill: Grill Me: no numbers on captured stones, no training credit for a move that was just shown, and no long wait when the engine is off.
  - Grill: Grill Me: marks of a puzzle no longer show on other positions, and "That's the AI's move!" is only said of the AI's move.
  - Grill: Closing the app during a Grill Me round no longer saves the tried moves into your game.
  - Movelist: The Move list sorts by score correctly, and with two engines the second list no longer mixes in the first engine's numbers.
  - Movelist: Clicks on the Move list's chart and biggest mistakes open the main line's move also while a variation is on the board.
  - Movelist: The Move list's overview shows an average score loss of more than 10 points, and zeros.
  - Movelist: The charts of losses in the Move list number the moves correctly.
  - Coach: After a change of the komi or the rules during a game, the AI Coach no longer calls a good move a blunder.
  - Study: Guess the next move no longer takes a point that cannot be played for a guess, and never calls it right.
  - Study: Guess the next move judges and counts every guess, says why when KataGo cannot answer, and goes on past a pass.
  - Study: "How big is it?" no longer takes a point that cannot be played for an answer.
  - Study: The study tools ask KataGo for the right colour when one side plays twice in a row, as in records with handicap stones put down as moves.
  - Study: The areas, sizes and rings of the study tools stay on their points when the window changes its size.
  - Study: "How hard was it?" offers to analyse a game that was only looked at here and there instead of calling it free of mistakes, and keeps the reason on show when KataGo cannot answer.
  - Study: Alt+Down and Alt+Up say when the game has not been analysed yet, instead of that it has no critical moment.
  - Study: A Grill Me round started from an open study tool gets a clean board and its own AI hints.
  - Study: The open row of "How hard was it?" stays open, with up-to-date numbers, while KataGo thinks on.
  - Study: While following a live game with Guess the next move open, you can play on in your own variations.
  - Study: "Try again" in Ask why asks the same move or question again instead of only closing the message.
  - Study: Proverbs counts every game once, keeps the row you read open while KataGo thinks on, and offers to analyse a game that was only looked at here and there.
  - Study: The Highlights film no longer starts over while KataGo analyses the moment you picked, and says plainly when it cannot be saved or copied.
  - Study: Your ghost only compares the moves that are new when KataGo analyses on, and keeps the row you read open.
  - Study: My Fox games finds the games after the name is changed or written another way, and one lost record no longer stops the others from being analysed.
  - Study: Ask why starts afresh after the turn is changed and lets go of the board when a Grill Me round begins.
  - Study: The cards about a finished ghost game or a ready Fox game stand in the window's corner again instead of over the board.
  - Study: The cards about a finished ghost game or a ready Fox game make way for a tool that opens beside the board.
  - Explorer: The game library can no longer lose games when two windows of the app are open or the disk is full.
  - Explorer: Filtering the opening explorer by rank 1k no longer shows games of 11k players.
  - Explorer: Importing kifus keeps all readable games of a file with a broken one in it, reads Chinese names right, and no longer reports failures for archives made on a Mac.
  - Explorer: A game that is imported again no longer counts twice when it is short or when the new file names it differently.
  - Explorer: The opening explorer keeps working while games are downloaded, and shows games added through Progress at once (and the other way round).
  - Explorer: Adding a game to Progress or the opening explorer once half way and again at its end no longer makes two games of it.
  - Explorer: The opening explorer's filter no longer shortens events such as "Cup (3)" when it is opened again.
  - Explorer: The opening explorer's settings and Fox nicknames survive a power cut.
  - Progress: A kifu with a date in the future no longer counts as your newest game; Progress asks for its day.
  - Score: Taking a counted score over as the game's result also ends the count: the marks go away and the analysis goes on.
  - Layout: In a narrow window the menus at the end (Settings, engine, AI Coach, AI Commentary) move to a second row instead of disappearing, and the toolbar's ⚙ button stays in view with Auto wrap off.
  - Layout: The Opening Explorer opens in place of Grill Me's first page instead of staying hidden behind it, and says why when a round or an AI Coach game keeps the place.
  - Layout: Black's and White's win rate no longer overlap in a narrow side panel, and a saved window layout opens on a screen that is there.
  - Settings: Pressing OK in the settings during a Grill Me round no longer switches off the next-move hint and the win rate in the title.
  - Toolbar: Switching something on under View > Tool bar > Custom items really shows it on the toolbar now, and your choice of toolbar buttons survives a change of language.
  - Toolbar: Auto analysis and engine games no longer get their 2 second time limit back after a restart when you had switched it off.
  - Toolbar: In a narrow window the bottom toolbar's More button is no longer covered by the move buttons.
  - Toolbar: Enter or Escape in a toolbar number field gives the arrow keys back to the board, a komi KataGo cannot take is no longer shown as the game's, and the Sync and move rating menus open at their buttons.
  - Toolbar: The buttons of the detailed bottom toolbar (Chinese) show their words again instead of "...".
  - Window: Always on top is kept after opening or saving a file, and windows left on a second screen come back there, or on the main screen when it was unplugged.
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

- The first analysis appears sooner after start-up (1.5 s sooner in a test): the engine that LizzieYzy loads by itself now starts loading its network right after the settings are read, while the main window is still being built, instead of after the window is shown. It is the launch from the previous start, used only when the engine is started exactly the same way again (same program, options, folder and environment); otherwise it is ended before the engine starts as usual, so two engines never load at once. Encrypted, SSH and remote engine commands are never started early, and an engine started early that is not taken over within 30 seconds is ended.
- Quick analysis of a loaded game starts at the move you are looking at: that move and the rest of the game after it are analysed first, then the moves before it, instead of always going from move 1 (opening a long game at move 150 used to show its analysis last).

- Livelier winrate graph and candidate moves. Each candidate on the board glows in its own disc colour, brightest on the best move and dimmer the fewer visits a move got; the glow hugs the disc (a thin halo that never lands on a neighbouring stone) and leaves the numbers in the middle untouched, and it fades in when a new position appears. The graph's current-move marker glides to the next move instead of jumping, a newly loaded game draws its curve in from left to right, coloured dots mark inaccuracies, mistakes and blunders on the curve in the board's move-mark colours, and value labels sit on a dark backdrop so they read over curves and grid lines. On small boards a candidate shows fewer rows of numbers (visits go first, then the score) so the ones left stay legible. Each effect can be switched off: View → Candidates info → Glow on candidate moves, and View → WinRate graph settings → Mark mistakes on the winrate curve / Smooth animations (graph and glow). Animations only run while something moves (about a millisecond per frame) and are skipped while you step through a game quickly.

- Clawd, a small orange pixel buddy, stands on the AI Coach buttons and reacts to the game.
  - It waves hello when a game starts, watches the board while the AI thinks (scratching its head on a long think), squints happily at a good move, hops with a sparkle at a brilliant one, gets a puzzled ? at a slow or dubious move, startles at a blunder and sweats while you decide, points at the board when a hint is open, celebrates a win in confetti and gives a kind wave after a loss. It dozes off after 90 seconds on your turn. Click it to say hi.
  - It only uses spare room above the buttons, never covers text, and leaves the coach panel when the window is too short. It rests most of the time and wakes its timer only when its pose changes, so it costs next to nothing.
  - Hover over it and click × to hide it (it waves bye); 显示 Clawd under 更多设置 in the coach setup turns it back on.
