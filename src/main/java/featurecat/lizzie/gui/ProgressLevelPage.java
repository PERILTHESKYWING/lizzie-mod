package featurecat.lizzie.gui;

import featurecat.lizzie.progress.LeagueBook;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Seal;
import featurecat.lizzie.progress.SealBook;
import featurecat.lizzie.progress.Streak;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The first page: the level now, how it got there, and the last games. */
final class ProgressLevelPage extends ProgressPage {
  static final int HERO = 420;
  private static final int CARD = 128;
  private static final int ROW = 54;
  private static final int FEW = 12;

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
    ridge = new ProgressRidge(data.track(), from, data.today());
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
    return HERO + 26 + CARD + 24 + 118 + 60 + rows * ROW + (n > rows ? 60 : 0) + 30;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    int pad = ProgressStyle.PAD;
    hero(g, width);
    double y = HERO + 26;
    double gap = 16;
    double w = (width - 2 * pad - 2 * gap) / 3;
    streak(g, pad, y, w);
    league(g, pad + w + gap, y, w);
    seal(g, pad + 2 * (w + gap), y, w);
    y += CARD + 24;
    results(g, pad, y, width - 2 * pad);
    y += 118;
    list(g, pad, y, width - 2 * pad);
  }

  private void hero(Graphics2D g, int width) {
    int pad = ProgressStyle.PAD;
    Rectangle2D area = new Rectangle2D.Double(0, 0, width, HERO);
    ProgressStyle.cover(g, ProgressStyle.picture("ridges"), 0, 0, width, HERO, 0.35, 1);
    double drawn = grows ? StudyMotion.settle(StudyMotion.part(moved, 0, 0.85)) : 1;
    int game = ridge.paint(g, texts, area, 200, HERO - 66, drawn, mouse);
    Color faint = StudyUi.alpha(ProgressStyle.TEXT, 0.8);
    double days = HERO - 18;
    ProgressStyle.text(g, day(ridge.start()), false, ProgressStyle.SMALL, faint, pad, days);
    ProgressStyle.centred(
        g,
        texts.get("today"),
        false,
        ProgressStyle.SMALL,
        faint,
        width - (double) ProgressRidge.AHEAD,
        days);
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
    tabs(g, width);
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
    String grade = texts.grade(ProgressTexts.gradeOf(next + 1e-6));
    String more = ProgressTexts.one(Math.max(0.1, next - level));
    if (!data.ranked() && level < 4) return texts.format("unranked", more, grade);
    return texts.format("toNext", more, grade, ProgressTexts.one(data.sd()));
  }

  private void change(Graphics2D g, double x, double base) {
    double change = ridge.last() - ridge.first();
    // the two ends share many games, so half of their doubt is common
    boolean clear = Math.abs(change) >= Math.max(0.1, data.track().sd());
    if (!clear) {
      ProgressStyle.text(
          g, texts.get("steady"), false, 22, StudyUi.alpha(ProgressStyle.TEXT, .75), x, base);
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

  private void tabs(Graphics2D g, int width) {
    double x = width - ProgressStyle.PAD;
    for (int i = RANGES.length - 1; i >= 0; i--) {
      String name = texts.get("range." + RANGES[i]);
      double w = ProgressStyle.width(g, name, true, ProgressStyle.BODY);
      x -= w;
      boolean chosen = i == range;
      boolean over = over(x - 10, 16, w + 20, 40);
      ProgressStyle.text(
          g,
          name,
          true,
          ProgressStyle.BODY,
          chosen || over ? ProgressStyle.TEXT : StudyUi.alpha(ProgressStyle.TEXT, 0.62),
          x,
          42);
      if (chosen) {
        g.setColor(ProgressStyle.TEXT);
        g.fill(new Rectangle2D.Double(x, 50, w, 2.5));
      }
      int index = i;
      zone(x - 10, 16, w + 20, 40, () -> choose(index));
      x -= 26;
    }
  }

  private void streak(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, ProgressStyle.CARD);
    Streak s = data.streak();
    double at = x + 20;
    String days = Integer.toString(s.days());
    at += ProgressStyle.text(g, days, true, ProgressStyle.BIG, ProgressStyle.TEXT, at, y + 46);
    at += 8;
    at +=
        ProgressStyle.text(
            g,
            texts.get(s.days() == 1 ? "streak.day" : "streak.days"),
            true,
            ProgressStyle.BODY,
            ProgressStyle.TEXT,
            at,
            y + 46);
    String best = texts.format("streak.best", s.best());
    // the longest row goes first when the window is narrow
    if (at + 14 + ProgressStyle.width(g, best, false, ProgressStyle.SMALL) <= x + w - 20) {
      ProgressStyle.right(
          g, best, false, ProgressStyle.SMALL, ProgressStyle.MUTED, x + w - 20, y + 46);
    }
    // the last seven days as stones on a line of the board
    double step = (w - 40 - 26) / 6;
    double line = y + 79;
    g.setColor(ProgressStyle.LINE);
    g.setStroke(new BasicStroke(1.5f));
    g.draw(new java.awt.geom.Line2D.Double(x + 20, line, x + w - 20, line));
    for (int i = 0; i < 7; i++) {
      double cx = x + 33 + i * step;
      Streak.Day day = s.week().get(i);
      switch (day) {
        case PLAYED -> ProgressStyle.stone(g, cx, line, 11, false);
        case REST -> ring(g, cx, line, 5, ProgressStyle.MUTED);
        case OPEN -> ring(g, cx, line, 10, ProgressStyle.WOOD);
        default -> {}
      }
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
          y + CARD - 15);
    }
    zone(new RoundRectangle2D.Double(x, y, w, CARD, 20, 20), null, texts.get("streak.tip"));
  }

  private static void ring(Graphics2D g, double x, double y, double r, Color c) {
    g.setColor(ProgressStyle.CARD);
    g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
    g.setColor(c);
    g.setStroke(new BasicStroke(2f));
    g.draw(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
  }

  private Color face(double x, double y, double w, double h) {
    return over(x, y, w, h) ? ProgressStyle.RAISED : ProgressStyle.CARD;
  }

  private void league(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, face(x, y, w, CARD));
    LeagueBook.Result week = data.week();
    ProgressPlates.plaque(g, week.week().league().seal, x + 26, y + 19, 62, 1, true);
    double tx = x + 112;
    double room = w - 124;
    String league = texts.format("league.name", texts.of(week.week().league().key()));
    boolean narrow = ProgressStyle.width(g, league, false, ProgressStyle.BODY) > room;
    ProgressStyle.fitted(
        g,
        week.games() == 0 ? texts.get("league.notYet") : texts.place(week.place()),
        true,
        week.games() == 0 ? ProgressStyle.HEAD : ProgressStyle.BIG,
        ProgressStyle.TEXT,
        tx,
        y + (narrow ? 48 : 60),
        room);
    ProgressStyle.lines(
        g,
        league,
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        tx,
        y + (narrow ? 78 : 90),
        room);
    zone(x, y, w, CARD, () -> go.accept(ProgressNav.Place.LEAGUE));
  }

  /** The newest seal, or the next grade's when there is none yet. */
  private void seal(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD, face(x, y, w, CARD));
    SealBook.Stamp newest = null;
    for (SealBook.Stamp s : data.stamps().values()) {
      if (newest == null
          || s.day() != null && (newest.day() == null || !s.day().isBefore(newest.day()))) {
        newest = s;
      }
    }
    double tx = x + 120;
    double room = w - 132;
    if (newest == null) {
      ProgressStyle.blindSeal(
          g, Seal.WINS_3.characters, x + 20, y + 24, 80, StudyUi.alpha(ProgressStyle.TEXT, .3));
      ProgressStyle.lines(
          g,
          texts.get("seal.none"),
          true,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          tx,
          y + 54,
          room);
    } else {
      ProgressStyle.seal(g, newest.seal().characters, x + 20, y + 24, 80, 1);
      double end =
          ProgressStyle.lines(
              g,
              ProgressSealsPage.name(texts, newest.seal()),
              true,
              ProgressStyle.HEAD - 2,
              ProgressStyle.TEXT,
              tx,
              y + 52,
              room);
      ProgressStyle.text(
          g,
          texts.dayAndYear(newest.day()),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.MUTED,
          tx,
          Math.min(end, y + CARD - 18));
    }
    zone(x, y, w, CARD, () -> go.accept(ProgressNav.Place.SEALS));
  }

  private void results(Graphics2D g, double x, double y, double w) {
    int won = 0;
    int lost = 0;
    double opponents = 0;
    int known = 0;
    MyGame best = null;
    for (MyGame m : games()) {
      if (m.won()) won++;
      if (m.outcome() < 0) lost++;
      if (Double.isFinite(m.opponentLevel())) {
        opponents += m.opponentLevel();
        known++;
        if (m.won() && (best == null || m.opponentLevel() > best.opponentLevel())) best = m;
      }
    }
    int decided = won + lost;
    double share = decided == 0 ? 0.5 : won / (double) decided;
    double bar = y + 28;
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
      g.setColor(ProgressStyle.DOWN);
      g.fill(new RoundRectangle2D.Double(x, bar, w, 10, 10, 10));
      java.awt.Shape clip = g.getClip();
      g.clip(new Rectangle2D.Double(x, bar, split, 10));
      g.setColor(ProgressStyle.UP);
      g.fill(new RoundRectangle2D.Double(x, bar, w, 10, 10, 10));
      g.setClip(clip);
      g.setColor(ProgressStyle.GROUND);
      g.fill(new Rectangle2D.Double(x + split - 1.5, bar, 3, 10));
    }
    double line = bar + 44;
    if (known > 0) {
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
      ProgressStyle.right(
          g,
          texts.format("bestWin", best.opponent(), texts.level(best.opponentLevel())),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + w,
          line);
    }
  }

  private void list(Graphics2D g, double x, double y, double w) {
    List<MyGame> games = games();
    int rows = all ? games.size() : Math.min(FEW, games.size());
    double played = x + w - 196;
    double points = x + w - 84;
    double day = x + w;
    ProgressStyle.text(
        g, texts.get("games"), true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, y + 24);
    ProgressStyle.right(
        g, texts.get("playedAt"), false, ProgressStyle.SMALL, ProgressStyle.MUTED, played, y + 24);
    ProgressStyle.right(
        g, texts.get("points"), false, ProgressStyle.SMALL, ProgressStyle.MUTED, points, y + 24);
    double at = y + 42;
    java.awt.Rectangle seen = g.getClipBounds();
    for (int i = 0; i < rows; i++, at += ROW) {
      if (seen != null && (at > seen.y + seen.height || at + ROW < seen.y)) continue;
      MyGame m = games.get(i);
      if (over(x - 12, at, w + 24, ROW)) {
        g.setColor(ProgressStyle.CARD);
        g.fill(new RoundRectangle2D.Double(x - 12, at, w + 24, ROW, 16, 16));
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
          "+" + m.points(),
          true,
          ProgressStyle.BODY,
          m.points() > featurecat.lizzie.progress.Points.EVEN + 4
              ? ProgressStyle.WOOD
              : ProgressStyle.TEXT,
          points,
          mid + 6);
      ProgressStyle.right(
          g, texts.day(m.day()), false, ProgressStyle.SMALL, ProgressStyle.MUTED, day, mid + 6);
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
          over ? ProgressStyle.TEXT : ProgressStyle.MUTED,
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
      String number = by == Math.rint(by) ? Integer.toString((int) by) : how;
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
