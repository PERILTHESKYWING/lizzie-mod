package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.MyGame;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/** A month: its painting with what it brought, its best game, and the figures below. */
final class PhoneMonthPage extends ProgressMonthPage {
  private static final int SCENE = 236;
  private static final int SIDE = 16;

  PhoneMonthPage(Host host, Projector projector) {
    super(host, projector);
  }

  @Override
  int heightFor(int width) {
    return measured(width);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    lay(g, width);
  }

  @Override
  void turn(int by) {
    super.turn(by);
    changed();
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    String season = season(month.getMonthValue());
    ProgressStyle.cover(g, ProgressStyle.picture(season), 0, 0, width, SCENE, 0.5, 0.35);
    int months = data.months().size();
    double x = PAD;
    double base = 58;
    x += ProgressStyle.text(g, texts.monthName(month), true, 42, ProgressStyle.TEXT, x, base) + 10;
    String year = Integer.toString(month.getYear());
    if (x + ProgressStyle.width(g, year, false, 24) < width - PAD - 112) {
      ProgressStyle.text(g, year, false, 24, ProgressStyle.TEXT, x, base);
    }
    turnButton(g, width - PAD - 102, 24, true, index() < months - 1, () -> turn(1));
    turnButton(g, width - PAD - 48, 24, false, index() > 0, () -> turn(-1));
    ProgressStyle.lines(
        g, sentence(texts, report), false, 20, ProgressStyle.TEXT, PAD, base + 42, w);
    double y = SCENE + GAP;
    if (report.games().isEmpty()) return y;
    playButton(g, width - PAD - 92.0, SCENE - 126.0);
    y = first(g, PAD, y, w) + GAP;
    return figures(g, PAD, y, w) + GAP;
  }

  private double first(Graphics2D g, double x, double y, double w) {
    MyGame m = report.best();
    double in = w - 2 * SIDE;
    // without the computer there may be no record to show
    double side = board == null ? -8 : in;
    double tall = SIDE + side + 82;
    ProgressStyle.card(g, x, y, w, tall, ProgressStyle.CARD);
    double left = x + SIDE;
    if (board != null) board.paint(g, left, y + SIDE, side, board.moves());
    double base = y + SIDE + side + 34;
    String best = texts.format("month.best", texts.level(m.shown()));
    ProgressStyle.fitted(
        g, best, true, ProgressStyle.BODY + 2, ProgressStyle.TEXT, left, base, in);
    String against = texts.format("against", m.opponent(), texts.day(m.day()));
    ProgressStyle.fitted(
        g, against, false, ProgressStyle.BODY, ProgressStyle.TEXT, left, base + 28, in);
    zone(x, y, w, tall, () -> host.openGame(m.id()));
    return y + tall;
  }

  private double figures(Graphics2D g, double x, double y, double w) {
    double end = figures(Graphics2D.blind(0, 0, 1, 1), x + SIDE, y + 12, w - 2 * SIDE, false);
    ProgressStyle.card(g, x, y, w, end - y, ProgressStyle.CARD);
    figures(g, x + SIDE, y + 12, w - 2 * SIDE, true);
    return end;
  }

  private double figures(Graphics2D g, double x, double y, double w, boolean seen) {
    int size = ProgressStyle.HEAD;
    String games = texts.games(report.games().size());
    ProgressStyle.text(g, games, true, size, ProgressStyle.TEXT, x, y + 24);
    String won = texts.format("won", report.won());
    String lost = texts.format("lost", report.lost());
    double names =
        18
            + Math.max(
                ProgressStyle.width(g, won, true, ProgressStyle.BODY),
                ProgressStyle.width(g, lost, true, ProgressStyle.BODY));
    double at = stones(g, 1, won, ProgressStyle.UP, x, y + 58, names, w);
    at = stones(g, -1, lost, ProgressStyle.DOWN, x, at, names, w) + 12;
    at = fact(g, texts.format("month.days", report.days()), x, at, w);
    at = fact(g, texts.format("points.sum", texts.count(report.points())), x, at, w);
    if (report.scalp() != null) {
      MyGame m = report.scalp();
      String level = texts.level(m.opponentLevel()).replace(' ', '\u00A0');
      at = fact(g, texts.format("month.scalp", m.opponent(), level), x, at, w);
    }
    if (report.earned().isEmpty()) return at;
    double pin = 84;
    int per = (int) (w / 104);
    double each = w / per;
    List<List<String>> called = new ArrayList<>();
    for (Ledger.News n : report.earned()) {
      called.add(
          ProgressStyle.wrap(
              texts.of(n.feat().key()),
              part -> ProgressStyle.width(g, part, false, ProgressStyle.SMALL),
              each - 6));
    }
    int most = called.stream().mapToInt(List::size).max().orElse(1);
    int tall = (int) pin + 38 + 20 * most;
    int i = 0;
    double top = at - 8;
    for (Ledger.News n : report.earned()) {
      double px = x + i % per * each + (each - pin) / 2;
      double py = top + i / per * tall;
      ProgressPins.badge(g, n.feat(), true, px, py, pin);
      if (n.step() > 0) ProgressArt.stars(g, n.step(), px + pin / 2, py + pin + 14, 7.5);
      double under = py + pin + (n.step() > 0 ? 42 : 22);
      for (String name : called.get(i)) {
        ProgressStyle.centred(
            g, name, false, ProgressStyle.SMALL, ProgressStyle.TEXT, px + pin / 2, under);
        under += 20;
      }
      i++;
    }
    return top + (i + per - 1) / per * tall + 2;
  }
}
