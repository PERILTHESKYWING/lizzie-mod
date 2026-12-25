package featurecat.lizzie.gui;

import featurecat.lizzie.progress.League;
import featurecat.lizzie.progress.LeagueBook;
import featurecat.lizzie.progress.LeagueWeek;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The league: a way of nine crests over the hills, and this week's table. When the player comes
 * back, the rows move from where they stood to where they stand now.
 */
final class ProgressLeaguePage extends ProgressPage {
  /** The painting, and the card with the nine crests that lies over its foot. */
  private static final int PAINTING = 176;

  private static final int WAY = 128;
  private static final int WAY_TALL = 126;
  static final int HERO = WAY + WAY_TALL;

  private static final int HEADING = 22;
  private static final int ROW = 44;

  /** Room for the line under the three who move up. */
  private static final int CUT = 26;

  private static final int GAP = 14;

  /** The names of the columns above the table. */
  private static final int COLUMNS = 36;

  /** The league's own crest beside its name. */
  private static final int CREST = 104;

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

  /** Where the last of the ten places ends. */
  static int lastRow() {
    return HERO + GAP + COLUMNS + LeagueWeek.TABLE * ROW + CUT;
  }

  @Override
  int heightFor(int width) {
    return lastRow() + 8 + 78;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    hero(g, width);
    double card = width - 2.0 * ProgressStyle.PAD;
    double tall = COLUMNS + LeagueWeek.TABLE * ROW + CUT + 8;
    ProgressStyle.card(g, ProgressStyle.PAD, HERO + GAP, card, tall, ProgressStyle.CARD);
    int pad = ProgressStyle.PAD + 10;
    double y = HERO + GAP + COLUMNS;
    double w = card - 20;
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
    double cut = y + LeagueWeek.UP * ROW + CUT / 2.0;
    if (!top) {
      g.setColor(StudyUi.alpha(ProgressStyle.JADE, 0.6));
      g.setStroke(new BasicStroke(1.5f));
      String words = texts.get("league.up");
      double tw = ProgressStyle.width(g, words, true, ProgressStyle.SMALL);
      g.draw(new java.awt.geom.Line2D.Double(pad + 12, cut, pad + w - tw - 44, cut));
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
        double gap = top ? 0 : CUT * Math.max(0, Math.min(1, place - LeagueWeek.UP));
        row(g, l, (int) Math.round(place), points, pad, y + (place - 1) * ROW + gap, w);
      }
    }
    ProgressStyle.lines(
        g,
        about(),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        ProgressStyle.PAD,
        HERO + GAP + tall + 32,
        card);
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
      g.setColor(ProgressStyle.RAISED);
      g.fill(new RoundRectangle2D.Double(x, y + 1, w, ROW - 2, 18, 18));
    }
    double mid = y + ROW / 2.0;
    double base = mid + 6;
    ProgressArt.place(g, place, x + 32, mid, 15);
    String name = name(l);
    face(g, l, name, x + 82, mid);
    double nw =
        ProgressStyle.fitted(
            g, name, true, ProgressStyle.BODY + 1, ProgressStyle.TEXT, x + 114, base, w * 0.36);
    ProgressStyle.text(
        g,
        texts.level(l.level()),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        x + 114 + nw + 14,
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
        g,
        Integer.toString(points),
        true,
        ProgressStyle.BODY + 2,
        ProgressStyle.TEXT,
        x + w - 16,
        base);
  }

  /** Who it is at a glance: a letter for a player, a leaf of the calendar for a week. */
  private void face(Graphics2D g, LeagueWeek.Line l, String name, double cx, double cy) {
    LeagueWeek week = week().week();
    if (l.me() && weeksOnly(week)) {
      ProgressArt.leaf(g, Integer.toString(week.monday().getDayOfMonth()), cx, cy, 17, true);
    } else if (l.self() != null) {
      ProgressArt.leaf(g, Integer.toString(l.self().getDayOfMonth()), cx, cy, 17, false);
    } else if (!l.me() && l.name().isEmpty()) {
      ProgressArt.nobody(g, cx, cy, 15);
    } else {
      ProgressArt.face(g, name, cx, cy, 17, l.me());
    }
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
    int pad = ProgressStyle.PAD;
    ProgressStyle.cover(g, ProgressStyle.picture("path"), 0, 0, width, PAINTING, 1, 0.5);
    way(g, pad, width - 2.0 * pad);
    LeagueBook.Result week = week();
    League now = week.week().league();
    // the new crest takes the old one's place when it has landed on the way below
    League shown = climb() < 0.9 && climbFrom >= 0 ? League.values()[climbFrom] : now;
    ProgressPins.crest(g, shown, true, pad, 13, CREST);
    double left = pad + CREST + 18;
    double end = width - pad;
    String name = texts.format("league.name", texts.of(shown.key()));
    boolean turns = data.weeks().size() > 1;
    ProgressStyle.fitted(
        g, name, true, 36, ProgressStyle.TEXT, left, 50, end - left - (turns ? 100 : 0));
    if (turns) {
      turnButton(g, end - 88, 20, true, back < data.weeks().size() - 1);
      turnButton(g, end - 42, 20, false, back > 0);
    }
    String under;
    double x = left;
    if (back == 0) {
      long days = ChronoUnit.DAYS.between(data.today(), week.week().sunday()) + 1;
      under = days <= 1 ? texts.get("league.lastDay") : texts.format("league.daysLeft", days);
      String place = week.games() == 0 ? texts.get("league.notYet") : texts.place(week.place());
      x += 16 + ProgressStyle.text(g, place, true, HEADING, ProgressStyle.TEXT, x, 82);
      if (now != League.SPIRIT && week.games() > 0) {
        int missing = missing(table);
        String toGo =
            missing == 0 ? texts.get("league.isUp") : texts.format("league.toUp", missing);
        ProgressStyle.fitted(g, toGo, true, HEADING - 3, ProgressStyle.TEXT, left, 111, end - left);
      }
    } else {
      under =
          texts.format(
              week.up() ? "league.endedUp" : "league.ended",
              texts.day(week.week().monday()),
              texts.day(week.week().sunday()),
              week.games() == 0 ? "-" : texts.place(week.place()));
    }
    ProgressStyle.fitted(
        g, under, false, ProgressStyle.BODY + 2, ProgressStyle.TEXT, x, 82, end - x);
  }

  /** The nine crests in a row, those still to be reached without their colours. */
  private void way(Graphics2D g, double left, double w) {
    ProgressStyle.card(g, left, WAY, w, WAY_TALL, ProgressStyle.CARD);
    int n = League.values().length;
    int now = week().week().league().ordinal();
    double climb = climb();
    double each = (w - 20) / n;
    double middle = WAY + 50;
    double first = left + 10 + each / 2;
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(ProgressStyle.TRACK);
    g.draw(new java.awt.geom.Line2D.Double(first, middle, first + (n - 1) * each, middle));
    double usual = Math.min(58, each - 8);
    double large = Math.min(80, each + 6);
    double stands = climb < 1 ? climbFrom + (now - climbFrom) * hop(climb) : now;
    if (stands > 0) {
      g.setColor(ProgressStyle.GOLD);
      g.draw(new java.awt.geom.Line2D.Double(first, middle, first + stands * each, middle));
    }
    for (int i = 0; i < n; i++) {
      League l = League.values()[i];
      boolean here = i == now && climb >= 1;
      double size = here ? large : usual;
      double cx = first + i * each;
      ProgressPins.crest(g, l, i < now || here, cx - size / 2, middle - size / 2, size);
      String name = texts.of(l.key());
      Color c = i == now ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      double room = each - 6;
      if (ProgressStyle.width(g, name, i == now, ProgressStyle.SMALL) <= room) {
        ProgressStyle.centred(g, name, i == now, ProgressStyle.SMALL, c, cx, WAY + 111);
      } else {
        ProgressStyle.fitted(
            g, name, i == now, ProgressStyle.SMALL, c, cx - room / 2, WAY + 111, room);
      }
      zone(new Rectangle2D.Double(cx - each / 2, WAY, each, WAY_TALL), null, name);
    }
    if (climb >= 1) return;
    double t = climb < 0.9 ? climb / 0.9 : 1;
    double size = large * (1 + 0.18 * Math.sin(Math.PI * t));
    double cy = middle - Math.sin(Math.PI * t) * 46;
    ProgressPins.crest(
        g, League.values()[now], first + stands * each - size / 2, cy - size / 2, size, large);
  }

  /** The way of a crest from one place to the next, begun and ended gently. */
  private static double hop(double climb) {
    double t = climb < 0.9 ? climb / 0.9 : 1;
    return t * t * (3 - 2 * t);
  }

  private void turnButton(Graphics2D g, double x, double y, boolean left, boolean can) {
    boolean over = can && over(x, y, 42, 36);
    g.setColor(over ? ProgressStyle.RAISED : ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x, y, 42, 36, 14, 14));
    chevron(g, x + 21, y + 18, left, can ? ProgressStyle.TEXT : ProgressStyle.LINE);
    if (can) zone(x, y, 42, 36, () -> turn(left ? 1 : -1));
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
