package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Records;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;

/** The desktop's first page of Progress, its cards one below the other. */
final class PhoneLevelPage extends ProgressLevelPage {
  private static final int SCENE = 408;
  private static final int RIDGE = 262;
  private static final int CHART = 112;
  private static final int LINE = 68;
  private static final int SIDE = 16;

  PhoneLevelPage(Host host, Consumer<ProgressNav.Place> go) {
    super(host, go);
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
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    double y = scene(g, width);
    y = days(g, PAD, y, w) + GAP;
    title(g, PAD, y, w);
    y += CARD + GAP;
    newest(g, PAD, y, w);
    y += CARD + GAP;
    y = week(g, PAD, y, w) + GAP;
    goals(g, PAD, y, w);
    y += RACE + GAP;
    y = score(g, PAD, y, w) + GAP;
    return played(g, PAD, y, w) + GAP;
  }

  /** The hill with the level over it, and the stretches of time below. */
  private double scene(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    // larger than the scene, which brings the sun below the words
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(0, 0, width, SCENE));
    ProgressStyle.cover(
        g, ProgressStyle.picture("hills"), -0.13 * width, 0, 1.26 * width, 1.26 * SCENE, 0.5, 0);
    g.setClip(clip);
    double drawn = grows ? StudyMotion.settle(StudyMotion.part(moved, 0, 0.85)) : 1;
    Rectangle2D area = new Rectangle2D.Double(0, 0, width, SCENE);
    int game = ridge.paint(g, texts, area, RIDGE, SCENE - 62, drawn, mouse);
    graph(0, RIDGE - 60, width, SCENE - RIDGE + 60);
    double days = SCENE - 16;
    Color light = ProgressStyle.SIDE_TEXT;
    ProgressStyle.text(g, day(ridge.start()), true, ProgressStyle.SMALL, light, PAD, days);
    double end = width - ProgressRidge.AHEAD - 12;
    ProgressStyle.right(g, texts.get("today"), true, ProgressStyle.SMALL, light, end, days);

    double t = StudyMotion.settle(StudyMotion.part(moved, 0.35, 1));
    double level = before + (data.level() - before) * t;
    double base = 78;
    double x = PAD;
    String number = ProgressTexts.number(level);
    x += ProgressStyle.text(g, number, true, ProgressStyle.GIANT, ProgressStyle.TEXT, x, base) + 12;
    x += ProgressStyle.text(g, texts.unit(level), true, 30, ProgressStyle.TEXT, x, base);
    change(g, x + 20, base);
    MyGame pointed = null;
    for (MyGame m : data.games()) if (m.id() == game) pointed = m;
    if (pointed == null) {
      double at =
          ProgressStyle.lines(
              g, next(), false, ProgressStyle.BODY, ProgressStyle.TEXT, PAD, base + 34, w);
      ProgressStyle.text(
          g, texts.get("pines"), false, ProgressStyle.BODY, ProgressStyle.TEXT, PAD, at);
    } else {
      String of =
          texts.format(
              "gameLine", texts.dayAndYear(pointed.day()), pointed.opponent(), verdict(pointed));
      double at =
          ProgressStyle.lines(
              g, of, false, ProgressStyle.BODY, ProgressStyle.TEXT, PAD, base + 34, w);
      open(g, pointed, PAD, at);
    }
    double y = SCENE + 32;
    spread(g, ranges(), range, PAD, y, w, this::choose);
    return y + 26;
  }

  /** The last seven days, as on the desktop, with more room between the lanterns and the names. */
  private double days(Graphics2D g, double x, double y, double w) {
    double tall = CARD + 10;
    ProgressStyle.card(g, x, y, w, tall, ProgressStyle.CARD);
    Shape clip = g.getClip();
    double names = y + CARD - 26;
    // the desktop's card without its foot, and then the names again further down
    g.clip(new Rectangle2D.Double(x, y, w, names - y));
    streak(g, x, y, w);
    g.setClip(clip);
    double step = (w - 40 - 28) / 6;
    for (int i = 0; i < 7; i++) {
      String name = texts.weekday(data.today().minusDays(6L - i));
      boolean today = i == 6;
      Color c = today ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      double cx = x + 34 + i * step;
      ProgressStyle.centred(g, name, today, ProgressStyle.SMALL, c, cx, y + tall - 12);
    }
    return y + tall;
  }

  /** The words that open a game. */
  private void open(Graphics2D g, MyGame game, double x, double y) {
    String words = "Open this game";
    double w = ProgressStyle.text(g, words, true, ProgressStyle.BODY, ProgressStyle.UP, x, y);
    zone(x - 10, y - 26, w + 20, 40, () -> host.openGame(game.id()));
  }

  /** This week against last week and the best one, as on the desktop; the names stand below. */
  private double week(Graphics2D g, double x, double y, double w) {
    Records.Race race = Records.race(data.ledger(), data.today());
    double in = w - 2 * SIDE;
    String standing = standing(race);
    List<String> lines =
        ProgressStyle.wrap(
            standing, part -> ProgressStyle.width(g, part, false, ProgressStyle.BODY), in);
    double chart = y + 60 + lines.size() * ProgressStyle.BODY * 1.4;
    boolean others = race.last() != null || race.best() != null;
    double tall = chart - y + CHART + 40 + (others ? 34 : 0);
    ProgressStyle.card(g, x, y, w, tall, ProgressStyle.CARD);
    long[] now = race.now();
    long points = now[now.length - 1];
    int head = ProgressStyle.HEAD - 2;
    ProgressStyle.text(g, texts.get("week.this"), true, head, ProgressStyle.TEXT, x + SIDE, y + 36);
    String sum = texts.format("points.sum", texts.count(points));
    ProgressStyle.right(g, sum, true, head, ProgressStyle.TEXT, x + w - SIDE, y + 36);
    ProgressStyle.lines(
        g, standing, false, ProgressStyle.BODY, ProgressStyle.TEXT, x + SIDE, y + 64, in);

    long most = Math.max(1000, points);
    for (long[] other : new long[][] {race.last(), race.best()}) {
      if (other != null) most = Math.max(most, other[6]);
    }
    double left = x + SIDE + 10;
    double each = (in - 20) / 6;
    double base = chart + CHART;
    LocalDate monday = Records.Span.WEEK.start(data.today());
    for (int i = 0; i < 7; i++) {
      double cx = left + i * each;
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(new Line2D.Double(cx, chart, cx, base));
      boolean today = i == now.length - 1;
      Color c = today ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      String name = texts.weekday(monday.plusDays(i));
      ProgressStyle.centred(g, name, today, ProgressStyle.SMALL, c, cx, base + 25);
    }
    g.setColor(ProgressStyle.LIP);
    g.draw(new Line2D.Double(left - 8, base, left + 6 * each + 8, base));
    double t = grows ? StudyMotion.settle(StudyMotion.part(moved, 0.1, 0.9)) : 1;
    double high = CHART - 10;
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(left - 10, y, (6 * each + 20) * t, tall));
    if (race.last() != null) week(g, race.last(), most, left, each, base, high, LAST_WEEK, 2.4f);
    if (race.best() != null) {
      week(g, race.best(), most, left, each, base, high, ProgressStyle.GOLD, 2.4f);
    }
    week(g, now, most, left, each, base, high, ProgressStyle.JADE, 5f);
    g.setClip(clip);
    if (t >= 1) {
      double px = left + (now.length - 1) * each;
      ProgressStyle.stone(g, px, base - high * points / most, 9, true);
    }
    double at = x + SIDE;
    double names = base + 58;
    if (race.last() != null) at = named(g, at, names, "week.last", race.last()[6], LAST_WEEK) + 18;
    if (race.best() != null) named(g, at, names, "week.best", race.best()[6], ProgressStyle.GOLD);
    return y + tall;
  }

  /** What a line stands for, with its sum. */
  private double named(Graphics2D g, double x, double y, String key, long points, Color line) {
    g.setColor(line);
    g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x + 2, y - 6, x + 16, y - 6));
    double at = x + 24;
    int size = ProgressStyle.SMALL;
    at += ProgressStyle.text(g, texts.get(key), true, size, ProgressStyle.TEXT, at, y) + 6;
    return at + ProgressStyle.text(g, texts.count(points), false, size, ProgressStyle.MUTED, at, y);
  }

  private double score(Graphics2D g, double left, double top, double wide) {
    int won = 0;
    int lost = 0;
    int open = 0;
    double opponents = 0;
    int known = 0;
    MyGame best = null;
    for (MyGame m : games()) {
      if (m.won()) won++;
      else if (m.outcome() < 0) lost++;
      else open++;
      if (!Double.isFinite(m.opponentLevel())) continue;
      opponents += m.opponentLevel();
      known++;
      if (m.won() && (best == null || m.opponentLevel() > best.opponentLevel())) best = m;
    }
    List<String> lines = new java.util.ArrayList<>();
    if (open > 0) lines.add(texts.format("open", open));
    if (known > 0) lines.add(texts.format("opponents", texts.level(opponents / known)));
    if (best != null) {
      lines.add(texts.format("bestWin", best.opponent(), texts.level(best.opponentLevel())));
    }
    double tall = 74 + lines.size() * 28 + (lines.isEmpty() ? 0 : 8);
    ProgressStyle.card(g, left, top, wide, tall, ProgressStyle.CARD);
    double x = left + SIDE;
    double w = wide - 2 * SIDE;
    double y = top + 33;
    ProgressStyle.text(
        g, texts.format("won", won), true, ProgressStyle.BODY, ProgressStyle.UP, x, y);
    ProgressStyle.right(
        g, texts.format("lost", lost), true, ProgressStyle.BODY, ProgressStyle.DOWN, x + w, y);
    double bar = top + 45;
    double share = won + lost == 0 ? 0.5 : won / (double) (won + lost);
    double t = StudyMotion.settle(StudyMotion.part(moved, 0, 0.7));
    double split = w * (0.5 + (share - 0.5) * t);
    RoundRectangle2D whole = new RoundRectangle2D.Double(x, bar, w, 14, 14, 14);
    g.setColor(LOST);
    g.fill(whole);
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(x, bar, split, 14));
    g.setColor(ProgressStyle.JADE);
    g.fill(whole);
    g.setClip(clip);
    g.setColor(ProgressStyle.CARD);
    g.fill(new Rectangle2D.Double(x + split - 1.5, bar, 3, 14));
    double at = bar + 44;
    for (String line : lines) {
      ProgressStyle.fitted(g, line, false, ProgressStyle.BODY, ProgressStyle.TEXT, x, at, w);
      at += 28;
    }
    return top + tall;
  }

  private double played(Graphics2D g, double left, double top, double wide) {
    List<MyGame> games = games();
    int rows = all ? games.size() : Math.min(FEW, games.size());
    boolean more = rows < games.size();
    double tall = 52 + rows * LINE + (more ? 56 : 8);
    ProgressStyle.card(g, left, top, wide, tall, ProgressStyle.CARD);
    double x = left + SIDE;
    double end = left + wide - SIDE;
    ProgressStyle.text(
        g, texts.get("games"), true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, top + 38);
    String about = "You played at";
    ProgressStyle.right(g, about, false, ProgressStyle.SMALL, ProgressStyle.MUTED, end, top + 38);
    double at = top + 52;
    java.awt.Rectangle seen = g.getClipBounds();
    for (int i = 0; i < rows; i++, at += LINE) {
      if (seen != null && (at > seen.y + seen.height || at + LINE < seen.y)) continue;
      row(g, games.get(i), i > 0, x, at, end);
    }
    if (more) {
      String words = texts.format("showAll", games.size());
      ProgressStyle.centred(
          g, words, true, ProgressStyle.BODY, ProgressStyle.UP, left + wide / 2, at + 32);
      zone(
          left,
          at,
          wide,
          56,
          () -> {
            all = true;
            changed();
          });
    }
    return top + tall;
  }

  private void row(Graphics2D g, MyGame m, boolean line, double x, double y, double end) {
    if (line) {
      g.setColor(ProgressStyle.TRACK);
      g.fill(new Rectangle2D.Double(x, y, end - x, 1.2));
    }
    int body = ProgressStyle.BODY;
    ProgressStyle.stone(g, x + 13, y + LINE / 2.0, 13, m.black());
    double tx = x + 38;
    double first = y + 29;
    double second = y + 53;
    String level = texts.level(m.shown());
    double lw = ProgressStyle.width(g, level, true, body);
    ProgressStyle.right(g, level, true, body, ProgressStyle.TEXT, end, first);
    ProgressStyle.fitted(
        g, m.opponent(), true, body, ProgressStyle.TEXT, tx, first, end - lw - 12 - tx);
    String points = counts(m) ? "+" + texts.count(m.points()) : "";
    boolean good = m.points() > featurecat.lizzie.progress.Points.EVEN * 1.4;
    double pw = ProgressStyle.width(g, points, true, body);
    ProgressStyle.right(
        g, points, true, body, good ? ProgressStyle.HONEY : ProgressStyle.TEXT, end, second);
    Color c =
        m.won() ? ProgressStyle.UP : m.outcome() < 0 ? ProgressStyle.DOWN : ProgressStyle.MUTED;
    double room = end - pw - 12 - tx;
    double at = tx + ProgressStyle.fitted(g, verdict(m), false, body, c, tx, second, room);
    double left = tx + room - at - 12;
    String day = texts.day(m.day());
    String whole = texts.dayAndYear(m.day());
    if (older(m) && ProgressStyle.width(g, whole, false, body) <= left) day = whole;
    if (ProgressStyle.width(g, day, false, body) <= left) {
      ProgressStyle.text(g, day, false, body, ProgressStyle.MUTED, at + 12, second);
    }
    zone(x - 8, y, end - x + 16, LINE, () -> host.openGame(m.id()));
  }
}
