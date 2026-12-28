package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Feat;
import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Records;
import featurecat.lizzie.progress.Streak;
import featurecat.lizzie.progress.Title;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The first page: the level now and how it got there, the row of days, the title, this week against
 * the player's own best, what is nearly earned, and the last games.
 */
final class ProgressLevelPage extends ProgressPage {
  static final int HERO = 352;
  private static final int CARD = 136;
  private static final int RACE = 256;
  private static final int RESULTS = 124;
  private static final int GAP = 18;
  private static final int ROW = 54;
  private static final int FEW = 12;

  private static final Color LOST = ProgressGraphsPage.LOST;
  private static final Color BAR = new Color(0xE6, 0xA5, 0x2A);
  private static final Color LAST_WEEK = new Color(0x9C, 0xBE, 0xD8);
  private static final Color LAST_WORDS = new Color(0x3C, 0x6D, 0x97);

  /** The stretches of time to look at, in days; the last one is everything. */
  static final int[] RANGES = {30, 90, 365, 0};

  private final Consumer<ProgressNav.Place> go;
  private int range = 1;
  private boolean all;
  private ProgressRidge ridge;
  private double before = Double.NaN;
  private boolean grows;

  ProgressLevelPage(Host host, Consumer<ProgressNav.Place> go) {
    super(host);
    this.go = go;
  }

  @Override
  void show(Progress progress) {
    before = data == null ? host.seen().number("level", progress.level()) : data.level();
    boolean more = data != null && progress.games().size() != data.games().size();
    super.show(progress);
    if (data.games().stream().noneMatch(g -> in(g, RANGES[range]))) range = RANGES.length - 1;
    build();
    if (!more || !isShowing()) return;
    // grades come in every few seconds: the number counts on, the ridge stands
    grows = false;
    play(700);
    host.seen().put("level", data.level());
  }

  private boolean in(MyGame g, int days) {
    return days == 0 || g.day() != null && !g.day().isBefore(data.today().minusDays(days));
  }

  private void build() {
    LocalDate first =
        data.games().stream()
            .map(MyGame::day)
            .filter(java.util.Objects::nonNull)
            .findFirst()
            .orElse(data.today().minusDays(30));
    LocalDate from = first.minusDays(2);
    LocalDate wanted = data.today().minusDays(RANGES[range]);
    // a player who began later than that has no ground before
    if (RANGES[range] > 0 && wanted.isAfter(from)) from = wanted;
    ridge =
        new ProgressRidge(data.track(), from, data.today()).pines(ProgressRidge.won(data.games()));
  }

  @Override
  void enter() {
    if (data == null) return;
    grows = true;
    play(1500);
    host.seen().put("level", data.level());
  }

  private void choose(int index) {
    range = index;
    build();
    before = data.level();
    grows = true;
    revalidate(); // the list of games is longer or shorter
    play(700);
  }

  private List<MyGame> games() {
    List<MyGame> chosen = new ArrayList<>();
    for (MyGame g : data.games()) if (in(g, RANGES[range])) chosen.add(g);
    java.util.Collections.reverse(chosen);
    return chosen;
  }

  @Override
  int heightFor(int width) {
    int n = games().size();
    int rows = all ? n : Math.min(FEW, n);
    return (int) (HERO + CARD + RACE + RESULTS + 5 * GAP + list(rows, n > rows) + 8);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    int pad = ProgressStyle.PAD;
    hero(g, width);
    double y = HERO + GAP;
    double w = (width - 2 * pad - 2 * GAP) / 3.0;
    streak(g, pad, y, w);
    title(g, pad + w + GAP, y, w);
    newest(g, pad + 2 * (w + GAP), y, w);
    y += CARD + GAP;
    double race = Math.round((width - 2.0 * pad - GAP) * 0.56);
    race(g, pad, y, race);
    goals(g, pad + race + GAP, y, width - 2.0 * pad - GAP - race);
    y += RACE + GAP;
    results(g, pad, y, width - 2 * pad);
    y += RESULTS + GAP;
    list(g, pad, y, width - 2 * pad);
  }

  private void hero(Graphics2D g, int width) {
    int pad = ProgressStyle.PAD;
    Rectangle2D area = new Rectangle2D.Double(0, 0, width, HERO);
    ProgressStyle.cover(g, ProgressStyle.picture("hills"), 0, 0, width, HERO, 0.5, 0);
    double drawn = grows ? StudyMotion.settle(StudyMotion.part(moved, 0, 0.85)) : 1;
    int game = ridge.paint(g, texts, area, 186, HERO - 62, drawn, mouse);
    double days = HERO - 16;
    double first =
        ProgressStyle.text(
            g, day(ridge.start()), true, ProgressStyle.SMALL, ProgressStyle.SIDE_TEXT, pad, days);
    String today = texts.get("today");
    double last = width - (double) ProgressRidge.AHEAD;
    double end = last - 12;
    ProgressStyle.right(g, today, true, ProgressStyle.SMALL, ProgressStyle.SIDE_TEXT, end, days);
    String pines = texts.get("pines");
    double room = end - ProgressStyle.width(g, today, true, ProgressStyle.SMALL) - pad - first - 40;
    if (ProgressStyle.width(g, pines, false, ProgressStyle.SMALL) <= room) {
      ProgressStyle.centred(
          g,
          pines,
          false,
          ProgressStyle.SMALL,
          ProgressStyle.SIDE_TEXT,
          pad + first + 20 + room / 2,
          days);
    }
    // the number
    double t = StudyMotion.settle(StudyMotion.part(moved, 0.35, 1));
    double level = before + (data.level() - before) * t;
    MyGame pointed = null;
    for (MyGame m : data.games()) if (m.id() == game) pointed = m;
    double x = pad;
    double base = 106;
    x +=
        ProgressStyle.text(
            g, ProgressTexts.number(level), true, ProgressStyle.GIANT, ProgressStyle.TEXT, x, base);
    x += 12 + ProgressStyle.text(g, texts.unit(level), true, 30, ProgressStyle.TEXT, x + 12, base);
    change(g, x + 22, base);
    String under =
        pointed == null
            ? next()
            : texts.format(
                "gameLine", texts.dayAndYear(pointed.day()), pointed.opponent(), verdict(pointed));
    ProgressStyle.fitted(
        g, under, false, ProgressStyle.BODY, ProgressStyle.TEXT, pad, base + 36, width - 2.0 * pad);
    if (pointed != null) {
      int id = pointed.id();
      zone(new Rectangle2D.Double(0, 150, width, HERO - 150), () -> host.openGame(id), null);
    }
    tabs(g, ranges(), range, width - pad, 42, this::choose);
  }

  /** A day of this year without the year. */
  private String day(LocalDate day) {
    return day.getYear() == data.today().getYear() ? texts.day(day) : texts.dayAndYear(day);
  }

  /** What is still missing to the next grade. */
  private String next() {
    double level = data.level();
    if (level >= 11) return texts.format("give", ProgressTexts.one(data.sd()));
    int next = (int) Math.floor(level) + 1;
    // the height as it is written beside the hill, so that the numbers add up
    String grade = next >= 10 ? texts.grade(ProgressTexts.gradeOf(next + 1e-6)) : texts.level(next);
    String more = ProgressTexts.one(Math.max(0.1, next - level));
    if (!data.ranked() && level < 4) return texts.format("unranked", more, grade);
    return texts.format("toNext", more, grade, ProgressTexts.one(data.sd()));
  }

  /** How far a level moved between two days, or 0 where that is not more than the doubt. */
  static double moved(double first, double last, SkillTrack track) {
    double by = last - first;
    // the two ends share many games, so half of their doubt is common
    return Math.abs(by) >= Math.max(0.1, track.sd()) ? by : 0;
  }

  private void change(Graphics2D g, double x, double base) {
    double change = moved(ridge.first(), ridge.last(), data.track());
    if (change == 0) {
      ProgressStyle.text(g, texts.get("steady"), false, 22, ProgressStyle.MUTED, x, base);
      return;
    }
    Color c = change > 0 ? ProgressStyle.UP : ProgressStyle.DOWN;
    arrow(g, x, base - 19, 17, change > 0, c);
    ProgressStyle.text(g, ProgressTexts.one(Math.abs(change)), true, 28, c, x + 24, base);
  }

  static void arrow(Graphics2D g, double x, double y, double h, boolean up, Color c) {
    g.setColor(c);
    g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    double mid = x + h * 0.42;
    double tip = up ? y : y + h;
    double back = up ? y + h * 0.42 : y + h * 0.58;
    java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
    p.moveTo(mid, up ? y + h : y);
    p.lineTo(mid, tip);
    p.moveTo(mid - h * 0.4, back);
    p.lineTo(mid, tip);
    p.lineTo(mid + h * 0.4, back);
    g.draw(p);
  }

  private void streak(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, ProgressStyle.CARD);
    Streak s = data.streak();
    double at = x + 20;
    String days = Integer.toString(s.days());
    at += ProgressStyle.text(g, days, true, ProgressStyle.BIG, ProgressStyle.TEXT, at, y + 45);
    at += 8;
    at +=
        ProgressStyle.text(
            g,
            texts.get(s.days() == 1 ? "streak.day" : "streak.days"),
            true,
            ProgressStyle.BODY,
            ProgressStyle.TEXT,
            at,
            y + 45);
    String best = texts.format("streak.best", s.best());
    // the longest row goes first when the window is narrow
    if (at + 14 + ProgressStyle.width(g, best, false, ProgressStyle.SMALL) <= x + w - 20) {
      ProgressStyle.right(
          g, best, false, ProgressStyle.SMALL, ProgressStyle.MUTED, x + w - 20, y + 45);
    }
    // the last seven days as lanterns on a cord, lit one after the other
    double step = (w - 40 - 28) / 6;
    double cord = y + 62;
    double sag = 5;
    double lamp = Math.min(46, step * 1.08);
    ProgressArt.cord(g, x + 16, cord, w - 32, sag);
    for (int i = 0; i < 7; i++) {
      double cx = x + 34 + i * step;
      Streak.Day day = s.week().get(i);
      ProgressArt.Lantern lantern =
          switch (day) {
            case PLAYED ->
                grows && StudyMotion.part(moved, 0.1 + i * 0.09, 0.2 + i * 0.09) < 1
                    ? ProgressArt.Lantern.OUT
                    : ProgressArt.Lantern.LIT;
            case REST -> ProgressArt.Lantern.REST;
            case OPEN -> ProgressArt.Lantern.WAITING;
            default -> ProgressArt.Lantern.OUT;
          };
      double hang = cord + ProgressArt.sag((cx - x - 16) / (w - 32), sag);
      ProgressArt.lantern(g, cx, hang, lamp, lantern);
      String name = texts.weekday(data.today().minusDays(6 - i));
      // a rest day says so, where it can: it is why a row can have a gap
      String rest = texts.get("streak.rest");
      if (day == Streak.Day.REST
          && ProgressStyle.width(g, rest, false, ProgressStyle.SMALL) + 24 < 2 * step) name = rest;
      ProgressStyle.centred(
          g,
          name,
          i == 6,
          ProgressStyle.SMALL,
          i == 6 ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          cx,
          y + CARD - 12);
    }
    zone(new RoundRectangle2D.Double(x, y, w, CARD, 20, 20), null, texts.get("streak.tip"));
  }

  private Color face(double x, double y, double w, double h) {
    return over(x, y, w, h) ? ProgressStyle.RAISED : ProgressStyle.CARD;
  }

  /** The size of a pin on a card of this width. */
  private static double pin(double w) {
    return Math.min(108, w * 0.41);
  }

  private void title(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, face(x, y, w, CARD));
    Ledger ledger = data.ledger();
    Title title = ledger.title();
    double pin = pin(w);
    ProgressPins.crest(g, title, true, x + 14, y + (CARD - pin) / 2, pin);
    double tx = x + pin + 26;
    double room = w - pin - 42;
    ProgressStyle.fitted(
        g,
        texts.of(title.key()),
        true,
        ProgressStyle.HEAD + 2,
        ProgressStyle.TEXT,
        tx,
        y + 52,
        room);
    String sum = texts.format("points.sum", texts.count(ledger.points()));
    if (ProgressStyle.width(g, sum, false, ProgressStyle.BODY) > room) {
      sum = texts.count(ledger.points());
    }
    ProgressStyle.fitted(g, sum, false, ProgressStyle.BODY, ProgressStyle.TEXT, tx, y + 80, room);
    double t = grows ? StudyMotion.settle(StudyMotion.part(moved, 0.2, 0.8)) : 1;
    ProgressArt.bar(g, tx, y + 96, room, 12, title.share(ledger.points()) * t, BAR);
    zone(x, y, w, CARD, () -> go.accept(ProgressNav.Place.TITLES));
  }

  /** The step reached last, or the place of the first badge while there is none. */
  private void newest(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, face(x, y, w, CARD));
    Ledger.News latest = data.ledger().latest();
    double pin = pin(w) - 4;
    double top = y + (CARD - pin) / 2;
    double tx = x + pin + 30;
    double room = w - pin - 42;
    zone(x, y, w, CARD, () -> go.accept(ProgressNav.Place.FEATS));
    if (latest == null) {
      ProgressPins.badge(g, data.ledger().closest(1).get(0).feat(), false, x + 16, top, pin);
      ProgressStyle.lines(
          g,
          texts.get("feat.none"),
          true,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          tx,
          y + 62,
          room);
      return;
    }
    ProgressPins.badge(g, latest.feat(), true, x + 16, top, pin);
    double at = y + (latest.step() > 0 ? 50 : 62);
    double end =
        ProgressStyle.lines(
            g,
            ProgressFeatsPage.name(texts, latest.feat()),
            true,
            ProgressStyle.HEAD - 2,
            ProgressStyle.TEXT,
            tx,
            at,
            room);
    if (latest.step() > 0) {
      ProgressArt.stars(g, latest.step(), tx + 26, end - 12, 9);
      end += 18;
    }
    ProgressStyle.fitted(
        g,
        day(latest.day()),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        tx,
        Math.min(end, y + CARD - 16),
        room);
  }

  /** This week's points, day by day, against last week and the best one there was. */
  private void race(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, RACE, ProgressStyle.CARD);
    Records.Race race = Records.race(data.ledger(), data.today());
    long[] now = race.now();
    long points = now[now.length - 1];
    ProgressStyle.text(
        g,
        texts.get("week.this"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 22,
        y + 38);
    String sum = texts.format("points.sum", texts.count(points));
    ProgressStyle.right(
        g, sum, true, ProgressStyle.HEAD - 2, ProgressStyle.TEXT, x + w - 22, y + 38);
    ProgressStyle.fitted(
        g, standing(race), false, ProgressStyle.BODY, ProgressStyle.TEXT, x + 22, y + 66, w - 44);
    // seven days wide, as high as the best week
    long most = Math.max(1000, points);
    for (long[] other : new long[][] {race.last(), race.best()}) {
      if (other != null) most = Math.max(most, other[6]);
    }
    double left = x + 30;
    double right = x + w - 132;
    double base = y + RACE - 42;
    double tall = base - y - 96;
    double each = (right - left) / 6;
    LocalDate monday = Records.Span.WEEK.start(data.today());
    for (int i = 0; i < 7; i++) {
      double cx = left + i * each;
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(new java.awt.geom.Line2D.Double(cx, base - tall - 6, cx, base));
      boolean today = i == now.length - 1;
      ProgressStyle.centred(
          g,
          texts.weekday(monday.plusDays(i)),
          today,
          ProgressStyle.SMALL,
          today ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          cx,
          base + 26);
    }
    g.setColor(ProgressStyle.LIP);
    g.draw(new java.awt.geom.Line2D.Double(left - 8, base, right + 8, base));
    double t = grows ? StudyMotion.settle(StudyMotion.part(moved, 0.1, 0.9)) : 1;
    java.awt.Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(left - 10, y, (right - left + 20) * t, RACE));
    if (race.last() != null) week(g, race.last(), most, left, each, base, tall, LAST_WEEK, 2.4f);
    if (race.best() != null) {
      week(g, race.best(), most, left, each, base, tall, ProgressStyle.GOLD, 2.4f);
    }
    week(g, now, most, left, each, base, tall, ProgressStyle.JADE, 5f);
    g.setClip(clip);
    // the names stand at the ends of the lines
    double free = Double.NEGATIVE_INFINITY;
    boolean bestFirst =
        race.best() != null && (race.last() == null || race.best()[6] >= race.last()[6]);
    for (int k = 0; k < 2; k++) {
      boolean best = (k == 0) == bestFirst;
      long[] week = best ? race.best() : race.last();
      if (week == null) continue;
      double ly = Math.max(free + 21, Math.min(base - 13, base - tall * week[6] / most + 6));
      ProgressStyle.fitted(
          g,
          texts.get(best ? "week.best" : "week.last"),
          true,
          ProgressStyle.SMALL,
          best ? ProgressStyle.HONEY : LAST_WORDS,
          right + 16,
          ly,
          x + w - 12 - right - 16);
      ly += 19;
      ProgressStyle.fitted(
          g,
          texts.count(week[6]),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.MUTED,
          right + 16,
          ly,
          x + w - 12 - right - 16);
      free = ly;
    }
    double px = left + (now.length - 1) * each;
    double py = base - tall * points / most;
    if (t >= 1) ProgressStyle.stone(g, px, py, 9, true);
    zone(new RoundRectangle2D.Double(x, y, w, RACE, 20, 20), null, texts.get("points.work"));
  }

  /** Who is ahead: this week, or the one it is measured against. */
  private String standing(Records.Race race) {
    boolean best = race.best() != null;
    long[] other = best ? race.best() : race.last();
    if (other == null) return texts.get("race.first");
    long by = race.ahead(other);
    if (by == 0) return texts.get("race.even");
    String key = (best ? "race.best." : "race.last.") + (by > 0 ? "ahead" : "behind");
    // week against week up to the same day: a whole week is more than what this one has so far
    return texts.format(key, texts.count(Math.abs(by)), texts.dayName(data.today()));
  }

  private static void week(
      Graphics2D g,
      long[] sums,
      long most,
      double left,
      double each,
      double base,
      double tall,
      Color c,
      float width) {
    java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
    for (int i = 0; i < sums.length; i++) {
      double sy = base - tall * sums[i] / most;
      if (i == 0) p.moveTo(left, sy);
      else p.lineTo(left + i * each, sy);
    }
    g.setColor(c);
    g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(p);
  }

  /** The achievements whose next step is nearest, and the way to the drills. */
  private void goals(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, RACE, ProgressStyle.CARD);
    String train = texts.get("train");
    double bw = buttonWidth(g, train);
    ProgressStyle.fitted(
        g,
        texts.get("goals"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 22,
        y + 38,
        w - 54 - bw);
    button(g, train, x + w - bw - 18, y + 14, true, host::train);
    double at = y + 66;
    double each = (RACE - 76) / 3.0;
    double t = grows ? StudyMotion.settle(StudyMotion.part(moved, 0.2, 1)) : 1;
    for (Ledger.Tally tally : data.ledger().closest(3)) {
      Feat f = tally.feat();
      if (over(x + 8, at, w - 16, each)) {
        g.setColor(ProgressStyle.RAISED);
        g.fill(new RoundRectangle2D.Double(x + 8, at + 1, w - 16, each - 2, 18, 18));
      }
      double cy = at + each / 2;
      double r = 25;
      ProgressArt.ring(g, x + 24 + r, cy, r, tally.share() * t);
      ProgressPins.badge(g, f, tally.earned(), x + 24 + 5, cy - r + 5, 2 * r - 10);
      double tx = x + 24 + 2 * r + 18;
      double room = x + w - 20 - tx;
      ProgressStyle.fitted(
          g,
          ProgressFeatsPage.name(texts, f),
          true,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          tx,
          cy - 3,
          room);
      String left = texts.format("of", texts.count(tally.have()), texts.count(tally.need()));
      ProgressStyle.fitted(
          g, left, false, ProgressStyle.BODY, ProgressStyle.MUTED, tx, cy + 20, room);
      zone(
          new Rectangle2D.Double(x + 8, at, w - 16, each),
          () -> go.accept(ProgressNav.Place.FEATS),
          ProgressFeatsPage.how(texts, f));
      at += each;
    }
  }

  private void results(Graphics2D g, double left, double top, double wide) {
    ProgressStyle.card(g, left, top, wide, RESULTS, ProgressStyle.CARD);
    double x = left + 22;
    double y = top + 20;
    double w = wide - 44;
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
      if (Double.isFinite(m.opponentLevel())) {
        opponents += m.opponentLevel();
        known++;
        if (m.won() && (best == null || m.opponentLevel() > best.opponentLevel())) best = m;
      }
    }
    int decided = won + lost;
    double share = decided == 0 ? 0.5 : won / (double) decided;
    double bar = y + 26;
    if (decided > 0) {
      double t = StudyMotion.settle(StudyMotion.part(moved, 0, 0.7));
      double split = w * (0.5 + (share - 0.5) * t);
      ProgressStyle.text(
          g, texts.format("won", won), true, ProgressStyle.BODY, ProgressStyle.UP, x, y + 14);
      ProgressStyle.right(
          g,
          texts.format("lost", lost),
          true,
          ProgressStyle.BODY,
          ProgressStyle.DOWN,
          x + w,
          y + 14);
      if (open > 0) {
        ProgressStyle.centred(
            g,
            texts.format("open", open),
            false,
            ProgressStyle.SMALL,
            ProgressStyle.MUTED,
            x + w / 2,
            y + 14);
      }
      g.setColor(LOST);
      g.fill(new RoundRectangle2D.Double(x, bar, w, 14, 14, 14));
      java.awt.Shape clip = g.getClip();
      g.clip(new Rectangle2D.Double(x, bar, split, 14));
      g.setColor(ProgressStyle.JADE);
      g.fill(new RoundRectangle2D.Double(x, bar, w, 14, 14, 14));
      g.setClip(clip);
      g.setColor(ProgressStyle.CARD);
      g.fill(new Rectangle2D.Double(x + split - 1.5, bar, 3, 14));
    }
    double line = bar + 48;
    double taken = 0;
    if (known > 0) {
      taken =
          ProgressStyle.text(
              g,
              texts.format("opponents", texts.level(opponents / known)),
              false,
              ProgressStyle.BODY,
              ProgressStyle.MUTED,
              x,
              line);
    }
    if (best != null) {
      String level = texts.level(best.opponentLevel());
      double words =
          ProgressStyle.width(g, texts.format("bestWin", "", level), false, ProgressStyle.BODY);
      // a long name is cut rather than written over the average
      String name =
          ProgressStyle.cut(g, best.opponent(), false, ProgressStyle.BODY, w - taken - 24 - words);
      ProgressStyle.right(
          g,
          texts.format("bestWin", name, level),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + w,
          line);
    }
  }

  /** The height of the card with the games. */
  private static double list(int rows, boolean more) {
    return 62 + rows * ROW + (more ? 58 : 14);
  }

  private void list(Graphics2D g, double left, double top, double wide) {
    List<MyGame> games = games();
    int rows = all ? games.size() : Math.min(FEW, games.size());
    ProgressStyle.card(g, left, top, wide, list(rows, rows < games.size()), ProgressStyle.CARD);
    double x = left + 22;
    double y = top + 14;
    double w = wide - 44;
    // games of other years say which: their dates are longer
    boolean years = games.subList(0, rows).stream().anyMatch(this::older);
    double dates =
        years
            ? 24
                + ProgressStyle.width(
                    g, texts.dayAndYear(LocalDate.of(2000, 12, 30)), false, ProgressStyle.SMALL)
            : 0;
    double points = x + w - Math.max(84, dates);
    double played = points - 112;
    double day = x + w;
    ProgressStyle.text(
        g, texts.get("games"), true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, y + 24);
    ProgressStyle.right(
        g, texts.get("playedAt"), false, ProgressStyle.SMALL, ProgressStyle.MUTED, played, y + 24);
    ProgressStyle.right(
        g, texts.get("points"), false, ProgressStyle.SMALL, ProgressStyle.MUTED, points, y + 24);
    double at = y + 44;
    java.awt.Rectangle seen = g.getClipBounds();
    for (int i = 0; i < rows; i++, at += ROW) {
      if (seen != null && (at > seen.y + seen.height || at + ROW < seen.y)) continue;
      MyGame m = games.get(i);
      if (over(x - 12, at, w + 24, ROW)) {
        g.setColor(ProgressStyle.RAISED);
        g.fill(new RoundRectangle2D.Double(x - 12, at, w + 24, ROW, 16, 16));
      } else if (i > 0 && !over(x - 12, at - ROW, w + 24, ROW)) {
        g.setColor(ProgressStyle.TRACK);
        g.fill(new Rectangle2D.Double(x, at, w, 1.2));
      }
      double mid = at + ROW / 2.0;
      ProgressStyle.stone(g, x + 13, mid, 13, m.black());
      double tx = x + 42;
      double room = played - 90 - tx;
      double nameRoom = room * 0.52;
      ProgressStyle.fitted(
          g, m.opponent(), true, ProgressStyle.BODY, ProgressStyle.TEXT, tx, mid + 6, nameRoom);
      ProgressStyle.fitted(
          g,
          verdict(m),
          true,
          ProgressStyle.BODY,
          m.won() ? ProgressStyle.UP : m.outcome() < 0 ? ProgressStyle.DOWN : ProgressStyle.MUTED,
          tx + nameRoom + 14,
          mid + 6,
          room - nameRoom - 14);
      ProgressStyle.right(
          g, texts.level(m.shown()), true, ProgressStyle.BODY, ProgressStyle.TEXT, played, mid + 6);
      ProgressStyle.right(
          g,
          counts(m) ? "+" + texts.count(m.points()) : "",
          true,
          ProgressStyle.BODY,
          m.points() > featurecat.lizzie.progress.Points.EVEN * 1.4
              ? ProgressStyle.HONEY
              : ProgressStyle.TEXT,
          points,
          mid + 6);
      ProgressStyle.right(
          g,
          older(m) ? texts.dayAndYear(m.day()) : texts.day(m.day()),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.MUTED,
          day,
          mid + 6);
      zone(x - 12, at, w + 24, ROW, () -> host.openGame(m.id()));
    }
    if (rows < games.size()) {
      String more = texts.format("showAll", games.size());
      boolean over = over(x, at, w, 56);
      ProgressStyle.centred(
          g,
          more,
          true,
          ProgressStyle.BODY,
          over ? ProgressStyle.TEXT : ProgressStyle.UP,
          x + w / 2,
          at + 36);
      zone(
          x,
          at,
          w,
          56,
          () -> {
            all = true;
            revalidate();
            repaint();
          });
    }
  }

  private boolean older(MyGame m) {
    return m.day() != null && m.day().getYear() != data.today().getYear();
  }

  /** Whether a game earned points: those of before the first day did not. */
  private boolean counts(MyGame m) {
    return m.day() != null && !m.day().isBefore(data.ledger().since());
  }

  /** "Won by 3.5", "Lost by resignation": the record's result from the player's side. */
  String verdict(MyGame m) {
    return verdict(texts, m);
  }

  static String verdict(ProgressTexts texts, MyGame m) {
    String side = m.outcome() > 0 ? "won." : m.outcome() < 0 ? "lost." : "";
    if (side.isEmpty()) return m.result() == null ? "" : m.result();
    String r = m.result() == null ? "" : m.result().trim().toUpperCase(java.util.Locale.ROOT);
    int plus = r.indexOf('+');
    String how = plus < 0 ? "" : r.substring(plus + 1).trim();
    if (how.startsWith("R")) return texts.get(side + "resign");
    if (how.startsWith("T")) return texts.get(side + "time");
    try {
      double by = Double.parseDouble(how);
      // Fox writes stones as China counts them, which come in quarters: two points each
      if (Math.abs(by % 0.5) == 0.25) by *= 2;
      String number = by == Math.rint(by) ? Integer.toString((int) by) : Double.toString(by);
      return texts.format(side + "points", number);
    } catch (NumberFormatException e) {
      return texts.get(side + "plain");
    }
  }

  ProgressRidge ridge() {
    return ridge;
  }

  int range() {
    return range;
  }
}
