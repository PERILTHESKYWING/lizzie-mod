package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Locale;

/**
 * The points a player and their ghost lose a move, beside each other: in the whole game, large, and
 * in each part of it. When the ghost is set to another strength its numbers run to the new ones.
 */
final class GhostLosses extends StudyPart {
  private static final int HEAD = 24;
  private static final int WHOLE = 44;
  private static final int LINE = 28;
  private static final int COLUMN = 78;
  private static final int MILLIS = 260;

  private final String[] parts;
  private final StudyMotion motion = new StudyMotion();
  private String player = "";
  private double[] his = {};
  private double[] ghosts = {};
  private double[] before = {};
  private double run = 1;

  /**
   * @param parts what the rows under the first one are called
   */
  GhostLosses(String... parts) {
    this.parts = parts;
  }

  /**
   * @param player what the first column is called
   * @param his the player's losses: the whole game's, then each part's; NaN where nothing is known
   * @param ghosts the same of the ghost
   */
  void show(String player, double[] his, double[] ghosts) {
    double[] now = shown();
    boolean moves =
        isShowing() && this.ghosts.length == ghosts.length && player.equals(this.player);
    boolean same = java.util.Arrays.equals(ghosts, this.ghosts);
    this.player = player;
    this.his = his.clone();
    this.ghosts = ghosts.clone();
    describe(
        StudyTexts.get("Study.ghost.lost")
            + ": "
            + player
            + " "
            + number(his[0])
            + ", "
            + StudyTexts.get("Study.ghost.tab")
            + " "
            + number(ghosts[0]));
    if (same && motion.isRunning()) return;
    if (!moves || same) {
      motion.stop();
      run = 1;
      repaint();
      return;
    }
    before = now;
    motion.play(
        MILLIS,
        t -> {
          run = StudyMotion.settle(t);
          repaint();
        });
  }

  private double[] shown() {
    double[] shown = ghosts.clone();
    for (int i = 0; i < shown.length && run < 1; i++) {
      if (!Double.isNaN(before[i])) shown[i] = before[i] + run * (ghosts[i] - before[i]);
    }
    return shown;
  }

  static String number(double points) {
    if (Double.isNaN(points)) return "\u2013";
    return String.format(Locale.ROOT, "%.2f", Math.max(0, points));
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, HEAD + WHOLE + parts.length * LINE);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (his.length == 0) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      double[] shown = shown();
      int second = getWidth();
      int first = second - COLUMN;
      g.setColor(StudyUi.MUTED);
      String ghost = StudyTexts.get("Study.ghost.tab");
      right(g, player, false, StudyUi.SMALL, first, HEAD / 2f, COLUMN + 30);
      right(g, ghost, false, StudyUi.SMALL, second, HEAD / 2f, COLUMN - 8);
      float middle = HEAD + WHOLE / 2f;
      g.setColor(StudyUi.TEXT);
      left(g, StudyTexts.get("Study.ghost.lost"), first - 70, middle);
      right(g, number(his[0]), true, StudyUi.TITLE, first, middle, COLUMN);
      right(g, number(shown[0]), true, StudyUi.TITLE, second, middle, COLUMN);
      for (int i = 0; i < parts.length; i++) {
        middle = HEAD + WHOLE + (i + 0.5f) * LINE;
        g.setColor(StudyUi.MUTED);
        left(g, parts[i], first - 60, middle);
        g.setColor(StudyUi.TEXT);
        right(g, number(his[i + 1]), false, StudyUi.BODY, first, middle, COLUMN);
        right(g, number(shown[i + 1]), false, StudyUi.BODY, second, middle, COLUMN);
      }
    } finally {
      g.dispose();
    }
  }

  private static void left(Graphics2D g, String text, int width, float middle) {
    g.setFont(StudyUi.font(text, false, StudyUi.BODY));
    FontMetrics metrics = g.getFontMetrics();
    g.drawString(StudyUi.fit(metrics, text, width), 0, StudyUi.baseline(metrics, middle));
  }

  private static void right(
      Graphics2D g, String text, boolean strong, int size, int x, float middle, int width) {
    g.setFont(StudyUi.font(text, strong, size));
    FontMetrics metrics = g.getFontMetrics();
    String fitting = StudyUi.fit(metrics, text, width);
    g.drawString(fitting, x - metrics.stringWidth(fitting), StudyUi.baseline(metrics, middle));
  }
}
