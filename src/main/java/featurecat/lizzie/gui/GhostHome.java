package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.study.AnswerLog;
import java.awt.Rectangle;
import java.time.Instant;

/**
 * The ghost in the AI Coach: offers it to the setup sheet, watches the game against it and says
 * afterwards how it ended, with the way to see which moves the ghost knew.
 */
final class GhostHome {
  /** The answers' kind in the log: whether the player beat the ghost. */
  static final String KIND = "ghost";

  /**
   * An AI Coach game against a ghost.
   *
   * @param black whether the player has Black
   * @param won how it ended for the player; null while it is on, or when nobody won
   */
  record Game(Ghost ghost, boolean black, Boolean won) {}

  private final StudyDesk desk;
  private final Runnable openTool;
  private final StudyCard card = new StudyCard();
  private GhostStyle offered;
  private boolean wanted;
  private Game playing;

  /**
   * @param openTool shows the ghost beside the board
   */
  GhostHome(StudyDesk desk, Runnable openTool) {
    this.desk = desk;
    this.openTool = openTool;
  }

  StudyCard card() {
    return card;
  }

  /** Puts {@code ghost} among the AI Coach's styles, chosen the next time its sheet opens. */
  void offer(GhostStyle ghost) {
    offered = ghost;
    wanted = true;
  }

  /** The style for the setup sheet, or null when no ghost was made yet. */
  GhostStyle style() {
    return offered;
  }

  /** Whether the sheet opens to play the ghost; asked once. */
  boolean takeWish() {
    boolean wish = wanted;
    wanted = false;
    return wish;
  }

  /** The window was refreshed: a game against the ghost may have begun or ended. */
  void look() {
    Game now = desk.ghostGame();
    if (now != null) {
      playing = now;
      card.leave();
      return;
    }
    if (playing == null || desk.boardTaken()) return;
    Game ended = playing;
    playing = null;
    if (ended.won() == null) return;
    desk.settings().put(HowHardTool.SIDE_KEY, ended.black() ? "black" : "white");
    desk.settings().put(GhostTool.TAB_KEY, GhostTool.THIS_GAME);
    log(ended);
    Rectangle window = desk.window();
    if (window == null || window.width <= 0) return;
    card.show(
        window,
        title(ended),
        StudyTexts.get("Study.ghost.look"),
        StudyTexts.get("Study.fox.see"),
        openTool,
        StudyTexts.get("Study.fox.later"),
        () -> {});
  }

  private static String title(Game game) {
    if (game.ghost().own()) {
      return StudyTexts.get(game.won() ? "Study.ghost.beaten" : "Study.ghost.won");
    }
    return StudyTexts.get(
        game.won() ? "Study.ghost.beaten.other" : "Study.ghost.won.other", game.ghost().name());
  }

  private void log(Game game) {
    if (desk.practice() == null) return;
    desk.practice()
        .answers()
        .add(
            new AnswerLog.Answer(
                Instant.now(),
                KIND,
                "",
                game.black() ? "B" : "W",
                "",
                game.won(),
                game.ghost().rank().index(),
                0,
                "",
                0,
                game.ghost().name(),
                0));
  }
}
