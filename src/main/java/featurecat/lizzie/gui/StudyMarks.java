package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;

/**
 * The move of the game a study tool has open, marked on the main board with the better one. The
 * marks belong to one position; on any other the board stays clean.
 */
final class StudyMarks {
  private final StudyDesk desk;
  private final Object who;
  private final GrillBoardMarks marks = new GrillBoardMarks();
  private BoardHistoryNode node;
  private Runnable drawn = () -> {};
  private boolean shown;

  /**
   * @param who the tool that shows them
   */
  StudyMarks(StudyDesk desk, Object who) {
    this.desk = desk;
    this.who = who;
  }

  /**
   * Goes to {@code node} and marks {@code played} and {@code best} there; either may be null.
   *
   * @param drawn runs whenever the marks appear, for what else belongs to that position
   */
  void show(BoardHistoryNode node, String played, String best, Runnable drawn) {
    this.node = node;
    this.drawn = drawn;
    marks.clear();
    marks.showGameMove(point(played));
    if (best != null) marks.showBest(point(best));
    boolean stays = shown && !desk.boardTaken();
    desk.game().show(node);
    if (stays && desk.game().current() == node) {
      // From one move of a list to the next: the marks never left the board, their position did.
      desk.drawing().clear();
      drawn.run();
      desk.game().refreshBoard();
    } else {
      update();
    }
  }

  private static int[] point(String move) {
    return move == null ? null : Board.asCoordinates(move).orElse(null);
  }

  boolean isShown() {
    return shown;
  }

  /** The board may show another position now. */
  void update() {
    if (desk.boardTaken()) {
      if (shown) desk.hideSuggestions(who, false);
      shown = false; // the other mode has put its own marks there
      return;
    }
    boolean wanted = node != null && desk.game().current() == node;
    if (wanted == shown) return;
    shown = wanted;
    desk.hideSuggestions(who, wanted);
    if (wanted) drawn.run();
    else desk.drawing().clear();
    desk.game().setMarks(wanted ? marks : null);
    desk.game().refreshBoard();
  }

  void clear() {
    node = null;
    if (!shown) return;
    shown = false;
    desk.hideSuggestions(who, false);
    desk.drawing().clear();
    desk.game().setMarks(null);
    desk.game().refreshBoard();
  }
}
