package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.CoachLevel;
import featurecat.lizzie.training.CoachLevel.Kind;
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
  private Ghost offered;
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
  void offer(Ghost ghost) {
    offered = ghost;
    wanted = true;
  }

  /** The style for the setup sheet, or null when no ghost was made yet. */
  GhostStyle style() {
    return offered == null ? null : new GhostStyle(offered);
  }

  /** Whether the sheet opens to play the ghost; asked once. */
  boolean takeWish() {
    boolean wish = wanted;
    wanted = false;
    return wish;
  }

  /** The AI Coach's level that is as strong as the ghost. */
  static CoachLevel level(Ghost ghost) {
    if (ghost.professional()) return CoachLevel.DAN_10;
    CoachLevel nearest = CoachLevel.DEFAULT;
    int least = Integer.MAX_VALUE;
    for (CoachLevel level : CoachLevel.values()) {
      if (level.kind() == Kind.STRONG_DAN || level.compareTo(CoachLevel.DAN_9) > 0) continue;
      String profile = level.play().profile();
      StudyRank rank = StudyRank.parse(profile.substring(profile.indexOf('_') + 1), null);
      if (rank == null) continue;
      int off = Math.abs(rank.index() - ghost.rank().index());
      if (off < least) {
        least = off;
        nearest = level;
      }
    }
    return nearest;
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
