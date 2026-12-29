package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Predicate;

/**
 * What Grill Me marks on the main board: the blunder played in the game (a red cross), the area of
 * a hint, the player's answer (a ring in the colour of its rating) and, once shown, the engine's
 * move (a teal ring marked "AI"). Changed on the event thread; the board draws them over the
 * stones.
 */
final class GrillBoardMarks implements BoardMarks {
  private volatile int[] grid;

  static final Color GAME_MOVE = new Color(0xff, 0x6b, 0x5e);
  static final Color AI_MOVE = new Color(0x3d, 0xbe, 0xaa);
  private static final Color AREA_EDGE = new Color(61, 190, 170, 190);

  private int[] gameMove;
  private int[] area;
  private int[] answer;
  private Color answerColor;
  private int[] best;
  private List<int[]> sequence;
  private boolean sequenceBlackFirst;

  /** Which stones of {@link #sequence} are on the board, by their place in it. */
  private final BitSet standing = new BitSet();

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

  /**
   * Numbers the stones of a line played out on the board, the first one played by Black when {@code
   * blackFirst}; null takes the numbers away.
   */
  void showSequence(List<int[]> points, boolean blackFirst) {
    showSequence(points, blackFirst, point -> true);
  }

  /**
   * The same for a line in which stones were taken: only those that still stand get their number.
   *
   * @param stands whether a stone is on the point now
   */
  void showSequence(List<int[]> points, boolean blackFirst, Predicate<int[]> stands) {
    if (points == null && sequence == null) {
      return;
    }
    standing.clear();
    for (int i = 0; points != null && i < points.size(); i++) {
      int[] point = points.get(i);
      boolean replaced =
          points.subList(i + 1, points.size()).stream().anyMatch(later -> same(later, point));
      standing.set(i, !replaced && stands.test(point)); // in a ko a point is played twice
    }
    List<int[]> copy = null;
    if (points != null) {
      copy = new ArrayList<>();
      for (int[] point : points) {
        copy.add(copy(point));
      }
    }
    sequence = copy;
    sequenceBlackFirst = blackFirst;
    version++;
  }

  /** The numbered stones of the follow-up, or an empty list. */
  List<int[]> sequence() {
    return sequence == null ? List.of() : List.copyOf(sequence);
  }

  /** Back to a fresh try: only the game's move stays marked. */
  void clearAnswer() {
    answer = null;
    best = null;
    area = null;
    sequence = null;
    version++;
  }

  void clear() {
    gameMove = null;
    clearAnswer();
  }

  boolean isEmpty() {
    return gameMove == null && area == null && answer == null && best == null && sequence == null;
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

  /** Whether the follow-up numbers a stone on {@code point}, which then shows no other mark. */
  private boolean numbered(int[] point) {
    if (sequence == null || point == null) {
      return false;
    }
    for (int i = 0; i < sequence.size(); i++) {
      if (standing.get(i) && same(sequence.get(i), point)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Where the board's grid was when the marks were last painted: {left, top, square} in the board
   * panel's device pixels, or null before the first paint. Clawd's scenes find points with it.
   */
  int[] grid() {
    return grid;
  }

  @Override
  public void paint(Graphics2D graphics, int left, int top, int squareWidth, int squareHeight) {
    if (squareWidth > 0) {
      grid = new int[] {left, top, squareWidth};
    }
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
        g.setColor(AREA_EDGE);
        g.setStroke(
            new BasicStroke(
                Math.max(2f, squareWidth / 12f),
                BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND,
                1f,
                new float[] {squareWidth / 3f, squareWidth / 4f},
                0f));
        g.drawRoundRect(x0, y0, width, height, arc, arc);
      }
      if (gameMove != null && !same(gameMove, answer) && !numbered(gameMove)) {
        paintCross(
            g, left + gameMove[0] * squareWidth, top + gameMove[1] * squareHeight, squareWidth);
      }
      if (best != null && !same(best, answer) && !numbered(best)) {
        paintAiMove(g, left + best[0] * squareWidth, top + best[1] * squareHeight, squareWidth);
      }
      if (answer != null && answerColor != null && !numbered(answer)) {
        int cx = left + answer[0] * squareWidth;
        int cy = top + answer[1] * squareHeight;
        if (same(gameMove, answer)) {
          // The game's blunder again: its cross on the stone says it all.
          paintCross(g, cx, cy, squareWidth * 13 / 10);
        } else {
          int radius = Math.max(4, squareWidth * 27 / 100);
          g.setColor(answerColor);
          g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
          g.setColor(new Color(0x10, 0x1a, 0x18, 190));
          g.setStroke(new BasicStroke(Math.max(1.2f, squareWidth / 24f)));
          g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
        }
      }
      if (sequence != null) {
        for (int i = standing.nextSetBit(0); i >= 0; i = standing.nextSetBit(i + 1)) {
          int[] stone = sequence.get(i);
          boolean black = (i % 2 == 0) == sequenceBlackFirst;
          paintNumber(
              g,
              left + stone[0] * squareWidth,
              top + stone[1] * squareHeight,
              squareWidth,
              i + 1,
              black,
              i == sequence.size() - 1);
        }
      }
    } finally {
      g.dispose();
    }
  }

  /** A move number on a stone of the follow-up, in the colour that reads on that stone. */
  private static void paintNumber(
      Graphics2D g,
      int cx,
      int cy,
      int squareWidth,
      int number,
      boolean blackStone,
      boolean latest) {
    String text = Integer.toString(number);
    if (latest) {
      // The board marks the last move on this stone; a disc of the stone's colour covers it.
      int radius = Math.max(4, squareWidth * 36 / 100);
      g.setColor(blackStone ? new Color(0x1c, 0x1c, 0x1e) : new Color(0xf2, 0xf2, 0xee));
      g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    }
    int size = Math.max(9, squareWidth * (text.length() > 1 ? 40 : 48) / 100);
    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, size));
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(blackStone ? new Color(0xf6, 0xee, 0xe1) : new Color(0x2a, 0x22, 0x1c));
    g.drawString(
        text,
        cx - metrics.stringWidth(text) / 2,
        cy + (metrics.getAscent() - metrics.getDescent()) / 2);
  }

  /** A cross where the game's blunder was played, readable on wood, stones and dark themes. */
  private static void paintCross(Graphics2D g, int cx, int cy, int squareWidth) {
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

  /** A teal disc reading "AI" on the engine's move, like a candidate of the analysis. */
  private static void paintAiMove(Graphics2D g, int cx, int cy, int squareWidth) {
    int radius = squareWidth * 44 / 100;
    g.setColor(AI_MOVE);
    g.fillOval(cx - radius, cy - radius, radius * 2, radius * 2);
    g.setColor(new Color(0x0b, 0x26, 0x22, 160));
    g.setStroke(new BasicStroke(Math.max(1f, squareWidth / 30f)));
    g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
    Font font = new Font(Font.SANS_SERIF, Font.BOLD, Math.max(8, squareWidth * 36 / 100));
    g.setFont(font);
    FontMetrics metrics = g.getFontMetrics();
    String text = "AI";
    g.setColor(new Color(0x0b, 0x26, 0x22));
    g.drawString(
        text,
        cx - metrics.stringWidth(text) / 2,
        cy + (metrics.getAscent() - metrics.getDescent()) / 2);
  }
}
