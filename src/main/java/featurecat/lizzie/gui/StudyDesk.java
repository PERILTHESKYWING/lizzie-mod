package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.BoardPositionAdapter;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

/** What the study tools need from the main window: its game and board, and the study engine. */
interface StudyDesk extends HumanNetworkSource {
  /** The position's key in the answer log, the same whichever way the board is turned. */
  static String key(GrillMeHost game, BoardHistoryNode node) {
    BoardData position = node.getData();
    return BoardPositionAdapter.canonical(
            game.boardWidth(),
            game.boardHeight(),
            position.stones,
            node.previous().map(parent -> parent.getData().stones).orElse(null),
            position.lastMove,
            position.blackToPlay)
        .key()
        .toString();
  }

  /** The game on the board. */
  GrillMeHost game();

  StudyEngine engine();

  HumanLens lens();

  StudySettings settings();

  /** Whether the app may be heard at all, by the user's switch in the settings. */
  default boolean soundOn() {
    return true;
  }

  default void turnSoundOn() {}

  /** What the practice window's drills need. */
  PracticeDesk practice();

  /** The player's own finished Fox games. */
  MyGames myGames();

  /** Brings the main window to the front with the list of the player's own games. */
  default void openMyGames() {}

  /** The Fox name used elsewhere in the app, as a first guess for the player's, or "". */
  default String foxName() {
    return "";
  }

  /** Puts the game in {@code record} on the board; {@code then} runs when it is there. */
  void open(Path record, Runnable then);

  /** How the game on the board ended, as its record says, such as "B+3.5"; "" when unknown. */
  default String result() {
    return "";
  }

  /** The board follows a live game of other players, whose moves arrive by themselves. */
  default boolean live() {
    return false;
  }

  /** Marks the window in the task bar when another program is in front. */
  default void callAttention() {}

  /** Which proverbs came up in the games looked at. */
  ProverbBook proverbs();

  /** The language model questions in words go to, or null when none can be set up here. */
  AskModels models();

  /** The part of the window with the board and its side panels, or null when unknown. */
  Rectangle window();

  /** Runs {@code moved} whenever {@link #window} became larger, smaller or moved. */
  default void onRoom(Runnable moved) {}

  /** The position of {@code node} as a question for the engine, with the game's rules and komi. */
  StudyQuery query(BoardHistoryNode node);

  /** The main board's bounds in the window's layered pane, or null when unknown. */
  Rectangle boardArea();

  /** The theme's picture of a stone at a size in pixels, or null for a plain one. */
  default BufferedImage stone(boolean black, int size) {
    return null;
  }

  /** What the tools draw over the main board; one drawing at a time. */
  StudyBoard drawing();

  /**
   * Hides every move the engine suggests, whatever the settings say, until each {@code who} that
   * asked for it asks to see them again.
   */
  void hideSuggestions(Object who, boolean hidden);

  /** Another mode, such as an AI Coach game or a Grill Me round, has the board for now. */
  boolean boardTaken();

  /** Whether the tools have little height, as below the board on a phone. */
  default boolean isLow() {
    return false;
  }

  /** Closes the Opening Explorer when it has the column beside the board. */
  default void clearSide() {}

  /** Opens the progress window. */
  default void showProgress() {}

  /** The app has started: what Progress does in the background may begin. */
  default void beginProgress() {}

  /** The app closes. */
  default void closeProgress() {}

  /** Something was trained: the day counts for the player's streak. */
  default void trained() {}

  /** Plays {@code points} after {@code node} as a variation of the game, and shows its end. */
  default void play(BoardHistoryNode node, List<Integer> points) {
    GrillMeHost game = game();
    game.show(node);
    for (int point : points) {
      if (point >= 0) game.play(point % game.boardWidth(), point / game.boardWidth());
    }
  }

  /** Where ghosts come from. */
  GhostMaker ghosts();

  /** Opens the AI Coach's sheet to play {@code ghost}. */
  void playGhost(GhostStyle ghost);

  /** The AI Coach game against a ghost on the board now, or null. */
  default GhostHome.Game ghostGame() {
    return null;
  }

  /** Starts Grill Me on these mistakes; false when it cannot start. */
  boolean grill(List<StudyMove> mistakes);
}
