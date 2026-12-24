package featurecat.lizzie.gui;

import featurecat.lizzie.progress.League;
import featurecat.lizzie.progress.LeagueBook;
import featurecat.lizzie.progress.LeagueWeek;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The league: nine steps up a mountain, and this week's table. When the player comes back, the rows
 * move from where they stood to where they stand now.
 */
final class ProgressLeaguePage extends ProgressPage {
  static final int HERO = 236;
  private static final int HEADING = 24;
  private static final int ROW = 47;
  private static final int CLIMB_MILLIS = 1100;
  private static final int SORT_MILLIS = 1500;

  /** Weeks back from this one. */
  private int back;

  private List<LeagueWeek.Line> table = List.of();
  private Map<String, LeagueWeek.Line> earlier = Map.of();
  private int climbFrom = -1;
  private int millis = 1;
  private boolean landed;

  ProgressLeaguePage(Host host) {
    super(host);
  }

  @Override
  void show(Progress progress) {
    super.show(progress);
    back = Math.min(back, progress.weeks().size() - 1);
    table = progress.table(week());
    if (isShowing() && back == 0) enter();
  }

  private LeagueBook.Result week() {
    return data.weeks().get(data.weeks().size() - 1 - back);
  }

  private static String key(LeagueWeek.Line l) {
    return l.me() ? "" : l.name() + "/" + l.self() + "/" + l.level();
  }

  @Override
  void enter() {
    if (data == null) return;
    back = 0;
    table = data.table(week());
    LeagueWeek w = week().week();
    String monday = w.monday().toString();
    boolean sameWeek = monday.equals(host.seen().text("league.week"));
    int step = w.league().ordinal();
    int seenStep = (int) host.seen().number("league.step", step);
    climbFrom = seenStep < step ? seenStep : -1;
    earlier = new HashMap<>();
    if (sameWeek) {
      java.time.LocalDate day = java.time.LocalDate.parse(host.seen().text("league.day"));
      int mine = (int) host.seen().number("league.points", 0);
      List<LeagueWeek.Line> then = new ArrayList<>();
      for (LeagueWeek.Line l : w.table("", 0, List.of(), day)) {
        then.add(
            new LeagueWeek.Line(
                0, l.name(), l.level(), l.me() ? mine : l.points(), l.games(), l.me(), l.self()));
      }
      place(then);
    } else {
      List<LeagueWeek.Line> then = new ArrayList<>();
      for (LeagueWeek.Line l : table) {
        then.add(new LeagueWeek.Line(0, l.name(), l.level(), 0, 0, l.me(), l.self()));
      }
      place(then);
    }
    boolean same = true;
    for (LeagueWeek.Line l : table) {
      LeagueWeek.Line e = earlier.get(key(l));
      same &= e != null && e.points() == l.points() && e.place() == l.place();
    }
    host.seen().put("league.week", monday);
    host.seen().put("league.day", data.today().toString());
    host.seen().put("league.points", week().points());
    host.seen().put("league.step", step);
    if (same && climbFrom < 0) return;
    landed = false;
    millis = (climbFrom >= 0 ? CLIMB_MILLIS : 0) + (same ? 0 : SORT_MILLIS);
    play(millis);
  }

  private void place(List<LeagueWeek.Line> lines) {
    lines.sort(
        java.util.Comparator.comparingInt((LeagueWeek.Line l) -> -l.points())
            .thenComparing(LeagueWeek.Line::me)
            .thenComparing(LeagueWeek.Line::name));
    int at = 1;
    for (LeagueWeek.Line l : lines) {
      earlier.put(
          key(l),
          new LeagueWeek.Line(at++, l.name(), l.level(), l.points(), l.games(), l.me(), l.self()));
    }
  }

  private double climb() {
    if (climbFrom < 0 || moved >= 1) return 1;
    return StudyMotion.part(moved * millis, 0, CLIMB_MILLIS);
  }

  private double sort() {
    if (moved >= 1 || back > 0) return 1;
    double from = climbFrom >= 0 ? CLIMB_MILLIS : 0;
    return millis <= from ? 1 : StudyMotion.part(moved * millis, from, millis);
  }

  @Override
  void moving(double t) {
    if (!landed && climbFrom >= 0 && climb() >= 0.9) {
      landed = true;
      host.knock();
    }
  }

  private void turn(int weeks) {
    back = Math.max(0, Math.min(data.weeks().size() - 1, back + weeks));
    motion.stop();
    moved = 1;
    climbFrom = -1;
    table = data.table(week());
    repaint();
  }

  @Override
  int heightFor(int width) {
    return HERO + 34 + LeagueWeek.TABLE * ROW + 26 + 62;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    hero(g, width);
    int pad = ProgressStyle.PAD;
    double y = HERO + 34;
    double w = width - 2.0 * pad;
    ProgressStyle.right(
        g,
        texts.get("playedGames"),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        pad + w - 130,
        y - 8);
    ProgressStyle.right(
        g,
        texts.get("points"),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        pad + w - 16,
        y - 8);
    boolean top = week().week().league() == League.SPIRIT;
    double cut = y + LeagueWeek.UP * ROW + 13;
    if (!top) {
      g.setColor(StudyUi.alpha(ProgressStyle.UP, 0.5));
      g.setStroke(new BasicStroke(1.5f));
      String words = texts.get("league.up");
      double tw = ProgressStyle.width(g, words, true, ProgressStyle.SMALL);
      g.draw(new java.awt.geom.Line2D.Double(pad, cut, pad + w - tw - 44, cut));
      ProgressLevelPage.arrow(g, pad + w - tw - 32, cut - 7, 13, true, ProgressStyle.UP);
      ProgressStyle.text(
          g, words, true, ProgressStyle.SMALL, ProgressStyle.UP, pad + w - tw - 14, cut + 5.5);
    }
    double t = StudyMotion.settle(sort());
    // the player's row last, so it passes over the others
    for (int pass = 0; pass < 2; pass++) {
      for (LeagueWeek.Line l : table) {
        if (l.me() != (pass == 1)) continue;
        LeagueWeek.Line e = earlier.getOrDefault(key(l), l);
        double place = e.place() + (l.place() - e.place()) * t;
        int points = (int) Math.round(e.points() + (l.points() - e.points()) * t);
        double gap = top ? 0 : 26 * Math.max(0, Math.min(1, place - LeagueWeek.UP));
        row(g, l, (int) Math.round(place), points, pad, y + (place - 1) * ROW + gap, w);
      }
    }
    ProgressStyle.lines(
        g,
        about(),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        pad,
        y + LeagueWeek.TABLE * ROW + 26 + 28,
        w);
  }

  /** Who sits at this table, as far as it is so. */
  private String about() {
    List<LeagueWeek.Seat> seats = week().week().seats();
    List<String> words = new ArrayList<>(List.of(texts.get("league.about")));
    if (seats.stream().anyMatch(s -> !s.standIn() && s.self() == null)) {
      words.add(texts.get("league.aboutPlayers"));
    }
    if (seats.stream().anyMatch(s -> s.self() != null)) words.add(texts.get("league.aboutWeeks"));
    if (seats.stream().anyMatch(LeagueWeek.Seat::standIn)) {
      words.add(texts.get("league.aboutStandIns"));
    }
    return texts.sentences(words);
  }

  /** Whether nobody but the player, in earlier weeks, sits at the table. */
  static boolean weeksOnly(LeagueWeek week) {
    return week.seats().stream().allMatch(s -> s.self() != null);
  }

  /** Points the player still needs to stand above the line, 0 when they do. */
  static int missing(List<LeagueWeek.Line> table) {
    int mine = 0;
    int cut = 0;
    for (LeagueWeek.Line l : table) {
      if (l.me() && l.place() <= LeagueWeek.UP) return 0;
      if (l.me()) mine = l.points();
      if (l.place() == LeagueWeek.UP) cut = l.points();
    }
    return cut - mine + 1;
  }

  private void row(
      Graphics2D g, LeagueWeek.Line l, int place, int points, double x, double y, double w) {
    if (l.me()) {
      g.setColor(ProgressStyle.LIP);
      g.fill(new RoundRectangle2D.Double(x, y + 4, w, ROW - 5, 16, 16));
      g.setColor(ProgressStyle.RAISED);
      g.fill(new RoundRectangle2D.Double(x, y + 1, w, ROW - 5, 16, 16));
    }
    double base = y + ROW / 2.0 + 5;
    Color c = l.me() ? ProgressStyle.TEXT : new Color(0xDD, 0xD7, 0xCC);
    ProgressStyle.right(
        g,
        Integer.toString(place),
        true,
        ProgressStyle.BODY,
        place <= LeagueWeek.UP ? ProgressStyle.UP : ProgressStyle.MUTED,
        x + 40,
        base);
    String name = name(l);
    double nw =
        ProgressStyle.fitted(
            g,
            name,
            true,
            ProgressStyle.BODY + 1,
            l.me() ? ProgressStyle.WOOD : c,
            x + 62,
            base,
            w * 0.42);
    ProgressStyle.text(
        g,
        texts.level(l.level()),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        x + 62 + nw + 14,
        base);
    ProgressStyle.right(
        g,
        Integer.toString(l.games()),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        x + w - 130,
        base);
    ProgressStyle.right(
        g, Integer.toString(points), true, ProgressStyle.BODY + 2, c, x + w - 16, base);
  }

  private String name(LeagueWeek.Line l) {
    if (l.me()) {
      LeagueWeek week = week().week();
      // among nothing but their own earlier weeks the player is a week too
      if (!weeksOnly(week)) return data.name();
      return back == 0
          ? texts.get("league.thisWeek")
          : texts.format("league.self", texts.day(week.monday()));
    }
    if (l.self() != null) return texts.format("league.self", texts.day(l.self()));
    return l.name().isEmpty() ? texts.get("league.standIn") : l.name();
  }

  private void hero(Graphics2D g, int width) {
    ProgressStyle.cover(g, ProgressStyle.picture("peaks"), 0, 0, width, HERO, 0.5, 0.92);
    LeagueBook.Result week = week();
    int pad = ProgressStyle.PAD;
    // the way up, one seal for every league
    List<Point2D.Double> steps = new ArrayList<>();
    int n = League.values().length;
    for (int i = 0; i < n; i++) {
      double t = i / (double) (n - 1);
      double x = pad + 46 + t * (width - 2 * pad - 92);
      double y = HERO - 52 - 112 * Math.pow(t, 1.25);
      steps.add(new Point2D.Double(x, y));
    }
    Path2D.Double way = new Path2D.Double();
    way.moveTo(steps.get(0).x, steps.get(0).y);
    for (int i = 1; i < n; i++) way.lineTo(steps.get(i).x, steps.get(i).y);
    g.setColor(StudyUi.alpha(ProgressStyle.TEXT, 0.22));
    g.setStroke(new BasicStroke(1.6f));
    g.draw(way);
    int now = week.week().league().ordinal();
    double climb = climb();
    for (int i = 0; i < n; i++) {
      League l = League.values()[i];
      Point2D.Double p = steps.get(i);
      boolean here = i == now && climb >= 1;
      boolean reached = i < now || here;
      double w = here ? 58 : 38;
      double h = w * 1.42;
      ProgressPlates.plaque(
          g, l.seal, p.x - w / 2, p.y - h / 2, w, here ? 1 : reached ? 0.62 : 0, here);
      zone(new Rectangle2D.Double(p.x - w / 2, p.y - h / 2, w, h), null, texts.of(l.key()));
    }
    if (climb < 1) {
      Point2D.Double a = steps.get(climbFrom);
      Point2D.Double b = steps.get(now);
      double t = climb < 0.9 ? climb / 0.9 : 1;
      double e = t * t * (3 - 2 * t);
      double x = a.x + (b.x - a.x) * e;
      double y = a.y + (b.y - a.y) * e - Math.sin(Math.PI * t) * 40;
      double w = 58 + Math.sin(Math.PI * t) * 10;
      ProgressPlates.plaque(g, League.values()[now].seal, x - w / 2, y - w * 0.71, w, 1, true);
    }
    String name = texts.format("league.name", texts.of(week.week().league().key()));
    ProgressStyle.text(g, name, true, 34, ProgressStyle.TEXT, pad, 54);
    // the line under it ends before the first seal that hangs as high
    double end = width - pad;
    for (int i = 0; i < n; i++) {
      double w = i == now ? 58 : 38;
      if (steps.get(i).y - w * 0.71 < 100) end = Math.min(end, steps.get(i).x - w / 2 - 12);
    }
    String under;
    double x = pad;
    if (back == 0) {
      long days = ChronoUnit.DAYS.between(data.today(), week.week().sunday()) + 1;
      under = days <= 1 ? texts.get("league.lastDay") : texts.format("league.daysLeft", days);
      String place = week.games() == 0 ? texts.get("league.notYet") : texts.place(week.place());
      x += 18 + ProgressStyle.text(g, place, true, HEADING, ProgressStyle.WOOD, x, 90);
      if (week.week().league() != League.SPIRIT && week.games() > 0) {
        int missing = missing(table);
        String toGo =
            missing == 0 ? texts.get("league.isUp") : texts.format("league.toUp", missing);
        x +=
            18
                + ProgressStyle.fitted(
                    g, toGo, true, HEADING - 4, ProgressStyle.TEXT, x, 90, end - x);
      }
    } else {
      under =
          texts.format(
              week.up() ? "league.endedUp" : "league.ended",
              texts.day(week.week().monday()),
              texts.day(week.week().sunday()),
              week.games() == 0 ? "-" : texts.place(week.place()));
    }
    // without room the days left are not said: half a sentence helps nobody
    if (back > 0 || ProgressStyle.width(g, under, false, ProgressStyle.BODY + 2) <= end - x) {
      Color c = StudyUi.alpha(ProgressStyle.TEXT, .85);
      ProgressStyle.fitted(g, under, false, ProgressStyle.BODY + 2, c, x, 90, end - x);
    }
    if (data.weeks().size() > 1) {
      turnButton(g, pad, 108, true, back < data.weeks().size() - 1);
      turnButton(g, pad + 44, 108, false, back > 0);
    }
  }

  private void turnButton(Graphics2D g, double x, double y, boolean left, boolean can) {
    boolean over = can && over(x, y, 38, 32);
    g.setColor(over ? ProgressStyle.RAISED : StudyUi.alpha(ProgressStyle.CARD, 0.92));
    g.fill(new RoundRectangle2D.Double(x, y, 38, 32, 10, 10));
    chevron(g, x + 19, y + 16, left, can ? ProgressStyle.TEXT : ProgressStyle.LINE);
    if (can) zone(x, y, 38, 32, () -> turn(left ? 1 : -1));
  }

  static void chevron(Graphics2D g, double cx, double cy, boolean left, Color c) {
    g.setColor(c);
    g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    double d = left ? 1 : -1;
    Path2D.Double p = new Path2D.Double();
    p.moveTo(cx + 3.5 * d, cy - 6);
    p.lineTo(cx - 3 * d, cy);
    p.lineTo(cx + 3.5 * d, cy + 6);
    g.draw(p);
  }
}
