package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * What Grill Me marks on the main board: the blunder played in the game (a red cross), the area of
 * a hint, the player's answer (a ring in the colour of its rating) and, once shown, the engine's
 * move (a teal ring marked "AI"). Changed on the event thread; the board draws them over the
 * stones.
 */
final class GrillBoardMarks implements BoardMarks {
  static final Color GAME_MOVE = new Color(0xff, 0x6b, 0x5e);
  static final Color AI_MOVE = new Color(0x3d, 0xbe, 0xaa);
  private static final Color AREA_FILL = new Color(61, 190, 170, 40);
  private static final Color AREA_EDGE = new Color(61, 190, 170, 190);

  private int[] gameMove;
  private int[] area;
  private int[] answer;
  private Color answerColor;
  private int[] best;
  private int version;

  void showGameMove(int[] point) {
    gameMove = copy(point);
    version++;
  }

  void showArea(int[] bounds) {
    area = copy(bounds);
    version++;
  }

  void showAnswer(int[] point, Color color) {
    answer = copy(point);
    answerColor = color;
    version++;
  }

  void showBest(int[] point) {
    best = copy(point);
    version++;
  }

  /** Back to a fresh try: only the game's move stays marked. */
  void clearAnswer() {
    answer = null;
    best = null;
    area = null;
    version++;
  }

  void clear() {
    gameMove = null;
    clearAnswer();
  }

  boolean isEmpty() {
    return gameMove == null && area == null && answer == null && best == null;
  }

  int[] gameMove() {
    return copy(gameMove);
  }

  int[] area() {
    return copy(area);
  }

  int[] answer() {
    return copy(answer);
  }

  int[] best() {
    return copy(best);
  }

  int version() {
    return version;
  }

  private static int[] copy(int[] value) {
    return value == null ? null : value.clone();
  }

  private static boolean same(int[] a, int[] b) {
    return a != null && b != null && a[0] == b[0] && a[1] == b[1];
  }

  @Override
  public void paint(Graphics2D graphics, int left, int top, int squareWidth, int squareHeight) {
    if (isEmpty() || squareWidth <= 0 || squareHeight <= 0) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      if (area != null) {
        int x0 = left + area[0] * squareWidth - squareWidth / 2;
        int y0 = top + area[1] * squareHeight - squareHeight / 2;
        int width = (area[2] - area[0] + 1) * squareWidth;
        int height = (area[3] - area[1] + 1) * squareHeight;
        int arc = squareWidth;
        g.setColor(AREA_FILL);
        g.fillRoundRect(x0, y0, width, height, arc, arc);
        g.setColor(AREA_EDGE);
        g.setStroke(
            new BasicStroke(
                Math.max(1.5f, squareWidth / 16f),
                BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND,
                1f,
                new float[] {squareWidth / 3f, squareWidth / 4f},
                0f));
        g.drawRoundRect(x0, y0, width, height, arc, arc);
      }
      if (gameMove != null && !same(gameMove, answer)) {
        paintCross(
            g, left + gameMove[0] * squareWidth, top + gameMove[1] * squareHeight, squareWidth);
      }
      if (best != null) {
        paintAiRing(
            g,
            left + best[0] * squareWidth,
            top + best[1] * squareHeight,
            squareWidth,
            !same(best, answer));
      }
      if (answer != null && answerColor != null) {
        int cx = left + answer[0] * squareWidth;
        int cy = top + answer[1] * squareHeight;
        int radius = squareWidth * 56 / 100;
        g.setColor(
            new Color(answerColor.getRed(), answerColor.getGreen(), answerColor.getBlue(), 70));
        g.setStroke(new BasicStroke(Math.max(4f, squareWidth / 5f)));
        g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
        g.setColor(answerColor);
        g.setStroke(new BasicStroke(Math.max(2.2f, squareWidth / 11f)));
        g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
      }
    } finally {
      g.dispose();
    }
  }

  /** A cross where the game's blunder was played, readable on wood, stones and dark themes. */
  private static void paintCross(Graphics2D g, int cx, int cy, int squareWidth) {
    int radius = squareWidth * 42 / 100;
    g.setColor(new Color(GAME_MOVE.getRed(), GAME_MOVE.getGreen(), GAME_MOVE.getBlue(), 46));
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    int arm = squareWidth * 22 / 100;
    float width = Math.max(2.4f, squareWidth / 8f);
    g.setStroke(new BasicStroke(width + 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(new Color(40, 12, 10, 120));
    g.drawLine(cx - arm, cy - arm, cx + arm, cy + arm);
    g.drawLine(cx - arm, cy + arm, cx + arm, cy - arm);
    g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(GAME_MOVE);
    g.drawLine(cx - arm, cy - arm, cx + arm, cy + arm);
    g.drawLine(cx - arm, cy + arm, cx + arm, cy - arm);
  }

  /** A teal ring around the engine's move; on an empty point it also reads "AI". */
  private static void paintAiRing(Graphics2D g, int cx, int cy, int squareWidth, boolean label) {
    int radius = squareWidth * 46 / 100;
    g.setColor(new Color(AI_MOVE.getRed(), AI_MOVE.getGreen(), AI_MOVE.getBlue(), 60));
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    g.setColor(AI_MOVE);
    g.setStroke(new BasicStroke(Math.max(2.4f, squareWidth / 10f)));
    g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
    if (!label) {
      return;
    }
    Font font = new Font(Font.SANS_SERIF, Font.BOLD, Math.max(8, squareWidth * 36 / 100));
    g.setFont(font);
    FontMetrics metrics = g.getFontMetrics();
    String text = "AI";
    int x = cx - metrics.stringWidth(text) / 2;
    int y = cy + (metrics.getAscent() - metrics.getDescent()) / 2;
    g.setColor(new Color(0x0b, 0x26, 0x22, 150));
    g.drawString(text, x + 1, y + 1);
    g.setColor(new Color(0xe8, 0xff, 0xfa));
    g.drawString(text, x, y);
  }
}
