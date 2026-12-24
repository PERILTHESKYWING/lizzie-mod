package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.highlights.Moment;
import featurecat.lizzie.highlights.Reel;
import featurecat.lizzie.highlights.Scene;
import featurecat.lizzie.study.StudyQuery;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Paints the pictures of a highlight film: the board, the balance between the players as a bar
 * under it, and one line of large text.
 */
final class ReelPainter {
  private static final Color WOOD = new Color(0xD9, 0xA9, 0x5C);
  private static final Color LINE = new Color(0x4A, 0x36, 0x18);
  private static final Color INK = new Color(0x24, 0x1A, 0x0A);
  private static final Color BLACK = new Color(0x18, 0x18, 0x1A);
  private static final Color WHITE = new Color(0xF4, 0xF2, 0xEC);

  /** The part under the board, as a share of the width. */
  private static final double FOOT = 0.19;

  /** The strip with the names of the lines, left of the board and under it, in squares. */
  private static final double NAMES = 0.7;

  private final String black;
  private final String white;
  private final String result;
  private final BiFunction<Boolean, Integer, BufferedImage> theme;
  private final Map<Integer, BufferedImage[]> stones = new HashMap<>();

  /**
   * @param result how the game ended in words, or ""
   * @param theme the theme's stone of a colour at a size in pixels, or null for a plain one; only
   *     asked on the thread that calls {@link #prepare} or paints first
   */
  ReelPainter(
      String black,
      String white,
      String result,
      BiFunction<Boolean, Integer, BufferedImage> theme) {
    this.black = black;
    this.white = white;
    this.result = result;
    this.theme = theme;
  }

  static Dimension size(int width) {
    return new Dimension(width, width + (int) Math.round(width * FOOT));
  }

  /** Fetches the stones for a film {@code width} wide, so that another thread can paint it. */
  void prepare(Reel reel, int width) {
    for (Reel.Frame frame : reel.frames()) stones(stoneSize(width, frame.view()));
    stones(titleStone(width));
  }

  private static int stoneSize(int width, Reel.View view) {
    return (int) Math.floor(0.97 * cell(width, view));
  }

  private static double cell(int width, Reel.View view) {
    return width / (view.size() + NAMES);
  }

  private static int titleStone(int width) {
    return width / 5;
  }

  private BufferedImage[] stones(int size) {
    return stones.computeIfAbsent(
        size, s -> new BufferedImage[] {theme.apply(true, s), theme.apply(false, s)});
  }

  /** What is written about a moment. */
  static String caption(Moment moment) {
    String who = StudyTexts.get(moment.black() ? "Study.black" : "Study.white");
    String key =
        switch (moment.kind()) {
          case TURN -> moment.amount() == 1 ? "Study.reel.turn.one" : "Study.reel.turn";
          case LOSS -> moment.amount() == 1 ? "Study.reel.loss.one" : "Study.reel.loss";
          case CAPTURE -> "Study.reel.capture";
        };
    return StudyTexts.get(key, who, moment.amount());
  }

  /** What stands under a picture of a moment. */
  static String caption(Reel.Frame frame) {
    if (frame.mark() != Reel.Mark.BETTER) return caption(frame.moment());
    GoPosition board = frame.scene().board();
    return StudyTexts.get(
        "Study.reel.better", StudyQuery.name(frame.scene().point(), board.width(), board.height()));
  }

  void paint(Graphics2D g, int width, Reel.Frame frame) {
    StudyUi.smooth(g);
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    Dimension size = size(width);
    g.setColor(StudyUi.SURFACE);
    g.fillRect(0, 0, size.width, size.height);
    if (frame.part() == Reel.Part.TITLE) {
      g.setColor(WOOD);
      g.fillRect(0, 0, size.width, size.height);
      title(g, size);
      return;
    }
    Shape clip = g.getClip();
    g.clipRect(0, 0, width, width);
    board(g, width, frame);
    g.setClip(clip);
    foot(g, size, frame);
  }

  private void title(Graphics2D g, Dimension size) {
    int stone = titleStone(size.width);
    double x = size.width * 0.11;
    double gap = stone * 0.42;
    double top = (size.height - 2 * stone - gap) / 2;
    String[] names = {black, white};
    for (int i = 0; i < 2; i++) {
      double y = top + i * (stone + gap);
      stone(g, i == 0, x + stone / 2.0, y + stone / 2.0, stone);
      int room = (int) (size.width * 0.93 - x - stone * 1.35);
      line(g, names[i], true, size.width / 9, INK, x + stone * 1.35, y + stone / 2.0, room);
    }
  }

  private void board(Graphics2D g, int width, Reel.Frame frame) {
    Reel.View view = frame.view();
    Scene scene = frame.scene();
    GoPosition position = scene.board();
    double cell = cell(width, view);
    double strip = NAMES * cell;
    g.setColor(WOOD);
    g.fillRect(0, 0, width, width);
    g.setColor(LINE);
    g.setStroke(new BasicStroke((float) Math.max(1, cell * 0.035)));
    int columns = position.width();
    int rows = position.height();
    double left = strip + (0.5 - view.x()) * cell;
    double top = (0.5 - view.y()) * cell;
    names(g, width, view, columns, rows);
    Shape all = g.getClip();
    g.clip(new Rectangle2D.Double(strip, 0, width - strip, width - strip));
    double right = left + (columns - 1) * cell;
    double bottom = top + (rows - 1) * cell;
    for (int x = 0; x < columns; x++) {
      g.draw(new Line2D.Double(left + x * cell, top, left + x * cell, bottom));
    }
    for (int y = 0; y < rows; y++) {
      g.draw(new Line2D.Double(left, top + y * cell, right, top + y * cell));
    }
    for (int[] star : stars(columns, rows)) {
      dot(g, left + star[0] * cell, top + star[1] * cell, cell * 0.24);
    }
    int size = stoneSize(width, view);
    for (int point = 0; point < columns * rows; point++) {
      byte colour = position.get(point);
      if (colour == GoPosition.EMPTY) continue;
      double x = left + point % columns * cell;
      double y = top + point / columns * cell;
      stone(g, colour == GoPosition.BLACK, x, y, size);
    }
    if (scene.point() >= 0 && frame.part() != Reel.Part.END) {
      double x = left + scene.point() % columns * cell;
      double y = top + scene.point() / columns * cell;
      boolean told = frame.mark() != Reel.Mark.NONE;
      g.setColor(ring(frame));
      double ring = cell * (told ? 0.62 : 0.4);
      g.setStroke(new BasicStroke((float) (cell * (told ? 0.12 : 0.07))));
      g.draw(new Ellipse2D.Double(x - ring / 2, y - ring / 2, ring, ring));
    }
    g.setClip(all);
  }

  /** Red for the mistake, green for the better move and for stones well taken. */
  private static Color ring(Reel.Frame frame) {
    return switch (frame.mark()) {
      case NONE -> frame.scene().black() ? WHITE : BLACK;
      case MOVE -> frame.moment().kind() == Moment.Kind.CAPTURE ? StudyUi.GREEN : StudyUi.RED;
      case BETTER -> StudyUi.GREEN;
    };
  }

  private static void names(Graphics2D g, int width, Reel.View view, int columns, int rows) {
    double cell = cell(width, view);
    double strip = NAMES * cell;
    g.setFont(StudyUi.font("A1", true, (int) Math.round(Math.max(9, cell * 0.44))));
    FontMetrics metrics = g.getFontMetrics();
    for (int i = 0; i < view.size(); i++) {
      if (view.x() + i < columns) {
        String name = StudyQuery.name(view.x() + i, columns, rows).replaceAll("[0-9]", "");
        g.drawString(
            name,
            (float) (strip + (i + 0.5) * cell - metrics.stringWidth(name) / 2.0),
            StudyUi.baseline(metrics, (float) (width - strip * 0.55)));
      }
      if (view.y() + i < rows) {
        String name = String.valueOf(rows - view.y() - i);
        g.drawString(
            name,
            (float) (strip * 0.55 - metrics.stringWidth(name) / 2.0),
            StudyUi.baseline(metrics, (float) ((i + 0.5) * cell)));
      }
    }
  }

  private static List<int[]> stars(int columns, int rows) {
    if (columns != 19 || rows != 19) return List.of();
    List<int[]> stars = new ArrayList<>();
    for (int y = 3; y < 19; y += 6) for (int x = 3; x < 19; x += 6) stars.add(new int[] {x, y});
    return stars;
  }

  private static void dot(Graphics2D g, double x, double y, double size) {
    g.fill(new Ellipse2D.Double(x - size / 2, y - size / 2, size, size));
  }

  private void stone(Graphics2D g, boolean isBlack, double x, double y, int size) {
    BufferedImage picture = stones(size)[isBlack ? 0 : 1];
    if (picture != null) {
      int at = (int) Math.round(x - size / 2.0);
      int down = (int) Math.round(y - size / 2.0);
      g.drawImage(picture, at, down, size, size, null);
      return;
    }
    Color before = g.getColor();
    g.setColor(isBlack ? BLACK : WHITE);
    dot(g, x, y, size);
    g.setColor(before);
  }

  private void foot(Graphics2D g, Dimension size, Reel.Frame frame) {
    int width = size.width;
    double bar = width * 0.022;
    double winrate = frame.scene().winrate();
    double share = Double.isNaN(winrate) ? 0.5 : winrate;
    g.setColor(WHITE);
    g.fill(new Rectangle2D.Double(0, width, width, bar));
    g.setColor(BLACK);
    g.fill(new Rectangle2D.Double(0, width, width * share, bar));
    double middle = width + bar + (size.height - width - bar) / 2;
    double side = width * 0.035;
    if (frame.moment() != null) {
      int large = width / 14;
      line(g, caption(frame), true, large, StudyUi.TEXT, side, middle, width - 2 * side);
      return;
    }
    if (frame.part() == Reel.Part.END && !result.isEmpty()) {
      line(g, result, true, width / 14, StudyUi.TEXT, side, middle, width - 2 * side);
      return;
    }
    String move = StudyTexts.get("Study.reel.move", String.valueOf(frame.scene().number()));
    line(g, move, false, width / 14, StudyUi.MUTED, side, middle, width - 2 * side);
  }

  /** One line of text around {@code middle}, smaller when it would not fit. */
  private static void line(
      Graphics2D g,
      String text,
      boolean strong,
      int size,
      Color color,
      double x,
      double middle,
      double room) {
    int fitting = size;
    Font font = StudyUi.font(text, strong, fitting);
    while (fitting > size / 2 && g.getFontMetrics(font).stringWidth(text) > room) {
      font = StudyUi.font(text, strong, --fitting);
    }
    g.setFont(font);
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(color);
    g.drawString(
        StudyUi.fit(metrics, text, (int) room),
        (float) x,
        StudyUi.baseline(metrics, (float) middle));
  }
}
