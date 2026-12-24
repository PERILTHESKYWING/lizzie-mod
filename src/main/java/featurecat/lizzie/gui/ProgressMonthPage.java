package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Seal;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.time.YearMonth;
import java.util.List;

/** A month on one page: what it was, its best game and what it brought. The film tells the same. */
final class ProgressMonthPage extends ProgressPage {
  static final int HERO = 236;
  private static final int BOARD = 348;

  /** Plays the film of a month: the month and the board of its best game, or null. */
  interface Projector {
    void play(Month month, ProgressBoard best);
  }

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
  }

  @Override
  int heightFor(int width) {
    return HERO + 34 + BOARD + 110;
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
    ProgressStyle.cover(g, ProgressStyle.picture("peaks"), 0, 0, width, HERO, 0.5, 0.72);
    ProgressStyle.text(g, texts.monthName(month), true, 64, ProgressStyle.TEXT, pad, 94);
    double mw = ProgressStyle.width(g, texts.monthName(month), true, 64);
    ProgressStyle.text(
        g,
        Integer.toString(month.getYear()),
        false,
        30,
        StudyUi.alpha(ProgressStyle.TEXT, 0.75),
        pad + mw + 16,
        94);
    ProgressStyle.fitted(
        g,
        sentence(texts, report),
        false,
        22,
        ProgressStyle.TEXT,
        pad,
        134,
        width - 2.0 * pad - 180);
    turnButton(g, pad, 164, true, index() < data.months().size() - 1, 1);
    turnButton(g, pad + 44, 164, false, index() > 0, -1);
    if (!report.games().isEmpty()) playButton(g, width - pad - 86, HERO - 118);
    double y = HERO + 34;
    if (report.games().isEmpty()) return;
    best(g, pad, y);
    facts(g, pad + BOARD + 40, y, width - 2.0 * pad - BOARD - 40);
  }

  private void turnButton(Graphics2D g, double x, double y, boolean left, boolean can, int by) {
    g.setColor(
        can && over(x, y, 38, 32) ? ProgressStyle.RAISED : StudyUi.alpha(ProgressStyle.CARD, 0.92));
    g.fill(new RoundRectangle2D.Double(x, y, 38, 32, 10, 10));
    ProgressLeaguePage.chevron(
        g, x + 19, y + 16, left, can ? ProgressStyle.TEXT : ProgressStyle.LINE);
    if (can) zone(x, y, 38, 32, () -> turn(by));
  }

  /** A white stone with the sign for play. */
  private void playButton(Graphics2D g, double x, double y) {
    boolean over = over(x, y, 86, 86);
    double r = over ? 36 : 34;
    double cx = x + 43;
    double cy = y + 38;
    ProgressStyle.stone(g, cx, cy, r, false);
    Path2D.Double sign = new Path2D.Double();
    sign.moveTo(cx - 9, cy - 14);
    sign.lineTo(cx + 15, cy);
    sign.lineTo(cx - 9, cy + 14);
    sign.closePath();
    g.setColor(ProgressStyle.BRUSH);
    g.fill(sign);
    ProgressStyle.centred(
        g, texts.get("month.play"), true, ProgressStyle.SMALL + 1, ProgressStyle.TEXT, cx, y + 98);
    zone(new Ellipse2D.Double(x, y - 6, 86, 112), () -> projector.play(report, board), null);
  }

  private void best(Graphics2D g, double x, double y) {
    MyGame m = report.best();
    if (board == null) {
      ProgressStyle.card(g, x, y, BOARD, BOARD, ProgressStyle.CARD);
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

  private void facts(Graphics2D g, double x, double y, double w) {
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
    at = fact(g, texts.format("month.days", report.days()), x, at, w);
    at = fact(g, texts.format("month.points", report.points()), x, at, w);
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
    if (report.seals().isEmpty()) return;
    at += 6;
    double size = 66;
    double cx = x;
    for (Seal s : report.seals()) {
      if (cx + size > x + w) {
        cx = x;
        at += size + 12;
        if (at + size > y + BOARD + 90) break;
      }
      ProgressStyle.seal(g, s.characters, cx, at, size, 1);
      zone(
          new RoundRectangle2D.Double(cx, at, size, size, 6, 6),
          null,
          ProgressSealsPage.name(texts, s));
      cx += size + 14;
    }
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
        ProgressStyle.lines(
            g, words, false, ProgressStyle.BODY + 2, new Color(0xE4, 0xDE, 0xD3), x, at, w);
    return end + 10;
  }
}
