package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.util.List;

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
  }

  /** How long it takes. */
  int millis();

  /**
   * The moments a click jumps to, one after the other; after the last one it ends the film.
   */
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

  void paint(Graphics2D g, Screen screen, double now);
}
