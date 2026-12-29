package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import java.util.Set;

/**
 * A cutscene: a picture for every moment of its time, worked out from nothing but that moment, so
 * it can be drawn at any speed, stopped anywhere and tested without waiting.
 */
interface BossFilm {
  /**
   * Something to hear.
   *
   * @param at when, in milliseconds
   * @param sound see {@link BossSound}
   */
  record Cue(int at, String sound) {}

  /** What a film needs of the stage it plays on. */
  interface Screen {
    BossView view();

    BossArt art();

    /** The lines of the stage's board, in the stage's pixels. */
    StudyBoard.Grid grid();

    /** Draws a stone of the board's theme with its middle at a point. */
    void stone(Graphics2D g, boolean black, double x, double y, double size, double alpha);

    /**
     * Draws a stone on a point of the board just as the board does.
     *
     * @param down from 0 in the air to 1 on the board
     */
    void set(Graphics2D g, int point, boolean black, double alpha, double down);

    /** Draws the stage below the film, which stands still as long as the film plays. */
    default void behind(Graphics2D g) {}

    /** A film begins, or ends when it is null. */
    default void playing(BossFilm film) {}
  }

  /** How long it takes. */
  int millis();

  /** The moments a click jumps to, one after the other; after the last one it ends the film. */
  default List<Integer> shots() {
    return List.of();
  }

  default List<Cue> cues() {
    return List.of();
  }

  /** Whether the stage and its board can be seen through the film at a moment. */
  default boolean isOver(double now) {
    return false;
  }

  /** The points whose stones the film draws itself: the stage's board leaves them empty. */
  default Set<Integer> stones() {
    return Set.of();
  }

  /** Whether it plays over the stage of a fight, and not over the mountain. */
  default boolean isOnStage() {
    return true;
  }

  /** Whether the film draws the boss in the scenery itself. */
  default boolean hasFigure() {
    return false;
  }

  /** Whether the fight is over with it: the boss and the stones it left out do not come back. */
  default boolean isLast() {
    return false;
  }

  /** Where a click ends the film at once, or null where only the shots can be skipped. */
  default Rectangle skip(BossView view) {
    return null;
  }

  void paint(Graphics2D g, Screen screen, double now);
}
