package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GrillGrade;
import java.util.Optional;

/** What Grill Me needs from the window, the board and the analysis engine. */
interface GrillMeHost {
  /** The first node of the game on the board; a new value means another game was opened. */
  BoardHistoryNode root();

  BoardHistoryNode current();

  /** Shows {@code node} on the board, which the engine then analyses. */
  void show(BoardHistoryNode node);

  /** Plays a stone for the side to move at the board point; returns the node shown afterwards. */
  BoardHistoryNode play(int x, int y);

  /** Whether a stone already stands on the point in the position shown. */
  boolean occupied(int x, int y);

  /** Removes a variation Grill Me added, after leaving it if the board shows it. */
  void remove(BoardHistoryNode variation);

  /** The board point under a click on the window, if any. */
  Optional<int[]> boardPoint(int screenX, int screenY);

  int boardWidth();

  int boardHeight();

  /** The game's blunders, as the problem list shows them. */
  ProblemListSnapshot problems();

  String playerName(boolean black);

  /** Whether the analysis engine is loaded. */
  boolean engineReady();

  /** Whether no engine runs at all, so that waiting for a search is no use. */
  default boolean engineOff() {
    return false;
  }

  /** Makes sure the engine analyses the position shown; remembers whether it had to start it. */
  void keepAnalysing();

  /** Hides candidate moves and the panels that would give the answer away. */
  void hideAnalysis();

  /**
   * After {@link #hideAnalysis}: shows the engine's hints (winrate, graph and candidate moves) as
   * the player had them, or hides them again.
   */
  default void showHints(boolean shown) {}

  /** Puts back what {@link #hideAnalysis} and {@link #keepAnalysing} changed. */
  void restoreAnalysis();

  void setMarks(BoardMarks marks);

  /** Redraws the board after the marks changed. */
  void refreshBoard();

  /** The docked panel appeared or went away: lay the window out again. */
  void relayout();

  /** Whether an AI Coach game owns the board. */
  boolean coachActive();

  /** Whether any game is being played on the board, so that a round has to wait for its end. */
  default boolean gameOnBoard() {
    return coachActive();
  }

  /**
   * The first answer to a puzzle was judged.
   *
   * @param position the position it was asked in
   * @param millis how long the player thought
   */
  default void answered(BoardHistoryNode position, GrillGrade grade, long millis) {}

  /** Starts analysing the whole game, for a game that was not analysed yet. */
  void analyseGame();

  /** The board image of the current theme, so the panel matches the board; null for none. */
  default java.awt.image.BufferedImage boardTexture() {
    return null;
  }
}
