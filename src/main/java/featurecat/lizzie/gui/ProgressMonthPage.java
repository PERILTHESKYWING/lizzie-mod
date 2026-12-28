package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.time.YearMonth;
import java.util.List;

/**
 * A month on one page, under a painting of its season: what it was, its best game and what it
 * brought. The film tells the same.
 */
final class ProgressMonthPage extends ProgressPage {
  static final int HERO = 262;
  private static final int BOARD = 348;

  /** Plays the film of a month: the month and the board of its best game, or null. */
  interface Projector {
    void play(Month month, ProgressBoard best);
  }

  /** A picture to measure words on. */
  private static final BufferedImage MEASURE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

  private final Projector projector;
  private YearMonth month;
  private Month report;
  private ProgressBoard board;
  private int boardOf = -1;

  ProgressMonthPage(Host host, Projector projector) {
    super(host);
    this.projector = projector;
  }

  @Override
  void show(Progress progress) {
    super.show(progress);
    List<YearMonth> months = progress.months();
    if (month == null || !months.contains(month)) {
      month = months.isEmpty() ? YearMonth.from(progress.today()) : months.get(0);
    }
    look();
  }

  private void look() {
    report = data.month(month);
    MyGame best = report.best();
    if (best == null) {
      board = null;
      boardOf = -1;
    } else if (best.id() != boardOf) {
      board = null;
      boardOf = best.id();
      int asked = boardOf;
      host.moves(
          asked,
          game -> {
            if (game == null || boardOf != asked) return;
            board = new ProgressBoard(game);
            repaint();
          });
    }
    repaint();
  }

  private int index() {
    return data.months().indexOf(month);
  }

  private void turn(int by) {
    List<YearMonth> months = data.months();
    int at = index() + by;
    if (at < 0 || at >= months.size()) return;
    month = months.get(at);
    look();
    revalidate();
  }

  @Override
  int heightFor(int width) {
    return (int) Math.ceil(HERO + 18 + card(width) + 20);
  }

  /** The height of the card: that of the board, or more in a month of many games. */
  private double card(int width) {
    double least = BOARD + 122;
    if (report.games().isEmpty()) return least;
    Graphics2D g = MEASURE.createGraphics();
    StudyUi.smooth(g);
    double end = facts(g, factsAt(), 0, factsRoom(width), false);
    g.dispose();
    return Math.max(least, end + 40);
  }

  private static double factsAt() {
    return ProgressStyle.PAD + 22 + BOARD + 36;
  }

  private static double factsRoom(int width) {
    return width - 2.0 * ProgressStyle.PAD - BOARD - 36 - 44;
  }

  /** The month in one sentence. */
  static String sentence(ProgressTexts texts, Month m) {
    if (m.games().isEmpty()) return texts.get("month.none");
    if (!m.certain()) return texts.format("month.held", texts.level(m.to()));
    return texts.format(
        m.change() > 0 ? "month.up" : "month.down",
        ProgressTexts.one(Math.abs(m.change())),
        texts.level(m.to()));
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    int pad = ProgressStyle.PAD;
    ProgressStyle.cover(
        g, ProgressStyle.picture(season(month.getMonthValue())), 0, 0, width, HERO, 0.5, 0.35);
    ProgressStyle.text(g, texts.monthName(month), true, 64, ProgressStyle.TEXT, pad, 94);
    double mw = ProgressStyle.width(g, texts.monthName(month), true, 64);
    ProgressStyle.text(
        g, Integer.toString(month.getYear()), false, 30, ProgressStyle.TEXT, pad + mw + 16, 94);
    ProgressStyle.fitted(
        g,
        sentence(texts, report),
        false,
        22,
        ProgressStyle.TEXT,
        pad,
        134,
        width - 2.0 * pad - 180);
    double turns =
        pad + mw + 32 + ProgressStyle.width(g, Integer.toString(month.getYear()), false, 30);
    turnButton(g, turns, 62, true, index() < data.months().size() - 1, () -> turn(1));
    turnButton(g, turns + 46, 62, false, index() > 0, () -> turn(-1));
    if (!report.games().isEmpty()) playButton(g, width - pad - 92.0, HERO - 128.0);
    double y = HERO + 40;
    if (report.games().isEmpty()) return;
    ProgressStyle.card(g, pad, y - 22, width - 2.0 * pad, card(width), ProgressStyle.CARD);
    best(g, pad + 22, y);
    facts(g, factsAt(), y, factsRoom(width), true);
  }

  /** The painting of a month. */
  static String season(int month) {
    return switch (month) {
      case 3, 4, 5 -> "spring";
      case 6, 7, 8 -> "summer";
      case 9, 10, 11 -> "autumn";
      default -> "winter";
    };
  }

  /** The button that plays the film, round and red as the evening sun. */
  private void playButton(Graphics2D g, double x, double y) {
    double cx = x + 46;
    double cy = y + 40;
    boolean over = over(x, y, 92, 80);
    double r = over ? 39 : 36;
    g.setColor(StudyUi.alpha(ProgressStyle.BRUSH, 0.25));
    g.fill(new Ellipse2D.Double(cx - r, cy - r + 4, 2 * r, 2 * r));
    g.setColor(ProgressStyle.DOWN);
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    Path2D.Double sign = new Path2D.Double();
    sign.moveTo(cx - 9, cy - 15);
    sign.lineTo(cx + 16, cy);
    sign.lineTo(cx - 9, cy + 15);
    sign.closePath();
    g.setColor(Color.WHITE);
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.fill(sign);
    g.draw(sign);
    String words = texts.get("month.play");
    double tw = ProgressStyle.width(g, words, true, ProgressStyle.BODY) + 24;
    double tx = Math.min(cx - tw / 2, x + 92 - tw);
    g.setColor(ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(tx, y + 86, tw, 30, 15, 15));
    ProgressStyle.text(g, words, true, ProgressStyle.BODY, ProgressStyle.TEXT, tx + 12, y + 107.5);
    zone(new Rectangle2D.Double(x, y, 92, 118), () -> projector.play(report, board), null);
  }

  private void best(Graphics2D g, double x, double y) {
    MyGame m = report.best();
    if (board == null) {
      ProgressStyle.card(g, x, y, BOARD, BOARD, ProgressStyle.TRACK);
    } else {
      board.paint(g, x, y, BOARD, board.moves());
    }
    ProgressStyle.fitted(
        g,
        texts.format("month.best", texts.level(m.shown())),
        true,
        ProgressStyle.BODY + 2,
        ProgressStyle.TEXT,
        x,
        y + BOARD + 38,
        BOARD);
    ProgressStyle.fitted(
        g,
        texts.format("against", m.opponent(), texts.day(m.day())),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        x,
        y + BOARD + 66,
        BOARD);
    zone(x, y, BOARD, BOARD + 76, () -> host.openGame(m.id()));
  }

  /**
   * What there is to say about the month; returns where it ends.
   *
   * @param seen whether it is on the page, and not only measured
   */
  private double facts(Graphics2D g, double x, double y, double w, boolean seen) {
    double at = y + 26;
    ProgressStyle.text(
        g,
        texts.games(report.games().size()),
        true,
        ProgressStyle.HEAD + 2,
        ProgressStyle.TEXT,
        x,
        at);
    at += 38;
    String won = texts.format("won", report.won());
    String lost = texts.format("lost", report.lost());
    double names =
        18
            + Math.max(
                ProgressStyle.width(g, won, true, ProgressStyle.BODY),
                ProgressStyle.width(g, lost, true, ProgressStyle.BODY));
    at = stones(g, 1, won, ProgressStyle.UP, x, at, names, w);
    at = stones(g, -1, lost, ProgressStyle.DOWN, x, at, names, w);
    at += 14;
    at = fact(g, texts.counted("month.days", report.days()), x, at, w);
    at = fact(g, texts.format("points.sum", texts.count(report.points())), x, at, w);
    if (report.scalp() != null) {
      at =
          fact(
              g,
              texts.format(
                  "month.scalp",
                  report.scalp().opponent(),
                  texts.level(report.scalp().opponentLevel())),
              x,
              at,
              w);
    }
    if (report.earned().isEmpty()) return at;
    at += 6;
    double size = 92;
    double cx = x;
    for (Ledger.News n : report.earned()) {
      if (cx + size > x + w) {
        cx = x;
        at += size + 34;
      }
      ProgressPins.badge(g, n.feat(), true, cx, at, size);
      if (n.step() > 0) ProgressArt.stars(g, n.step(), cx + size / 2, at + size + 14, 7.5);
      String name = ProgressFeatsPage.name(texts, n.feat());
      if (seen) zone(new Ellipse2D.Double(cx, at, size, size), null, name);
      cx += size + 14;
    }
    return at + size + 20;
  }

  /** The games that ended one way, each as a stone of the colour the player had. */
  private double stones(
      Graphics2D g,
      int outcome,
      String name,
      Color c,
      double x,
      double at,
      double names,
      double w) {
    ProgressStyle.text(g, name, true, ProgressStyle.BODY, c, x, at + 6);
    double r = 10;
    double sx = x + names + r;
    for (MyGame m : report.games()) {
      if (m.outcome() != outcome) continue;
      if (sx + r > x + w) {
        sx = x + names + r;
        at += 2 * r + 5;
      }
      ProgressStyle.stone(g, sx, at, r, m.black());
      sx += 2 * r + 5;
    }
    return at + 34;
  }

  private double fact(Graphics2D g, String words, double x, double at, double w) {
    double end =
        ProgressStyle.lines(g, words, false, ProgressStyle.BODY + 2, ProgressStyle.TEXT, x, at, w);
    return end + 10;
  }
}
