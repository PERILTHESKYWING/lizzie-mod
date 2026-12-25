package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One player of the library: their level over time, with the player's own beside it, what their
 * games say about them, and the games.
 */
final class ProgressPlayerPage extends ProgressPage {
  private static final int PAINTING = 112;
  private static final int GAP = 18;
  private static final int CHART = 372;
  private static final int TILE = 98;
  private static final int TABLE_HEAD = 58;
  private static final int ROW = 44;

  /** A narrower table does without the AI's first choices, so that the names keep their room. */
  private static final int WIDE = 760;

  /** A move of the level this large is worth an arrow. */
  private static final double MOVED = 0.3;

  private final ProgressPlayersPage.Desk desk;
  private final Runnable back;
  private ProgressPeople people;
  private ProgressPeople.Person person;
  private String id = "";
  private ProgressFeed.Status status = ProgressFeed.Status.READING;
  private int range = ProgressLevelPage.RANGES.length - 1;
  private ProgressChart chart;
  private List<PlayerRatings.Performance> games = List.of();
  private final Map<Integer, PlayerRatings.Performance> byId = new HashMap<>();
  private boolean mine;
  private boolean onWall;

  /** Games the player won and lost against them. */
  private int won;

  private int lost;

  ProgressPlayerPage(Host host, ProgressPlayersPage.Desk desk, Runnable back) {
    super(host);
    this.desk = desk;
    this.back = back;
  }

  @Override
  boolean ready() {
    return person != null;
  }

  @Override
  void show(Progress progress) {
    super.show(progress);
    build();
  }

  void people(ProgressPeople now) {
    people = now;
    build();
  }

  void status(ProgressFeed.Status now) {
    status = now;
    repaint();
  }

  /** Turns to a player. */
  void look(String id) {
    this.id = id;
    build();
  }

  String id() {
    return id;
  }

  @Override
  void enter() {
    if (ready()) play(900);
  }

  private void build() {
    person = people == null ? null : people.person(id);
    if (person == null) return;
    mine = id.equals(people.me());
    onWall =
        people.hung().contains(id)
            || data != null && data.wall().stream().anyMatch(p -> p.id().equals(id));
    games = person.rated() == null ? List.of() : new ArrayList<>(person.rated().games());
    if (!games.isEmpty()) Collections.reverse(games);
    byId.clear();
    for (PlayerRatings.Performance p : games) byId.put(p.game().id(), p);
    won = 0;
    lost = 0;
    if (data != null && !mine) {
      for (MyGame m : data.games()) {
        if (!byId.containsKey(m.id())) continue;
        if (m.won()) won++;
        else if (m.outcome() != 0) lost++;
      }
    }
    chart = chart();
    revalidate();
    repaint();
  }

  private ProgressChart chart() {
    LocalDate today = data == null ? LocalDate.now() : data.today();
    SkillTrack theirs = people.tracks().get(id);
    int days = ProgressLevelPage.RANGES[range];
    LocalDate least = today.minusDays(13);
    LocalDate from = least;
    if (theirs != null) from = earlier(from, theirs);
    if (data != null) from = earlier(from, data.track());
    if (days > 0 && today.minusDays(days).isAfter(from)) from = today.minusDays(days);
    List<ProgressChart.Line> lines = new ArrayList<>();
    if (data != null && !mine) {
      lines.add(
          new ProgressChart.Line(
              ProgressGraphsPage.level(texts, data.track(), from, g -> List.of(data.name())),
              ProgressStyle.UP,
              texts.get("you")));
    }
    if (theirs != null) {
      lines.add(
          new ProgressChart.Line(
              ProgressGraphsPage.level(texts, theirs, from, this::about),
              mine ? ProgressStyle.UP : ProgressStyle.BLUE,
              mine || data == null ? "" : person.name()));
    }
    return new ProgressChart(texts, from, today).heights(texts::level, 0.5).lines(lines);
  }

  private static LocalDate earlier(LocalDate from, SkillTrack track) {
    for (SkillTrack.Point p : track.points()) {
      if (p.day() == featurecat.lizzie.rating.SkillModel.NO_DAY) continue;
      LocalDate day = LocalDate.ofEpochDay(p.day());
      return day.isBefore(from) ? day : from;
    }
    return from;
  }

  private List<String> about(int game) {
    PlayerRatings.Performance p = byId.get(game);
    if (p == null) return List.of();
    return List.of(
        texts.format("against", p.opponent(), p.game().date()),
        texts.format("chart.game", texts.level(p.shown())));
  }

  @Override
  int heightFor(int width) {
    if (person == null) return 0;
    int buttons = ProgressPage.BUTTON + 2 * GAP;
    if (person.rated() == null) return PAINTING + buttons + 60;
    return PAINTING
        + buttons
        + CHART
        + GAP
        + TILE
        + GAP
        + TABLE_HEAD
        + games.size() * ROW
        + 12
        + GAP;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    // so large that its mountain stands between the name and the level
    ProgressStyle.cover(g, ProgressStyle.picture("valley"), 0, 0, width * 1.6, PAINTING, 0, 0.17);
    head(g, pad, wide);
    double y = PAINTING + GAP;
    buttons(g, pad, y, wide);
    y += BUTTON + GAP;
    if (person.rated() == null) {
      ProgressStyle.fitted(
          g,
          texts.get("people.ungradedAbout"),
          false,
          ProgressStyle.BODY + 2,
          ProgressStyle.TEXT,
          pad,
          y + 30,
          wide);
      return;
    }
    graph(g, pad, y, wide);
    y += CHART + GAP;
    tiles(g, pad, y, wide);
    y += TILE + GAP;
    table(g, pad, y, wide);
  }

  private void head(Graphics2D g, double x, double w) {
    turnButton(g, x, 38, true, true, back);
    ProgressArt.face(g, person.name(), x + 88, 56, 31, mine);
    double left = x + 136;
    double right = x + w;
    if (person.rated() != null) {
      String doubt = "\u00B1 " + ProgressTexts.one(person.rated().margin());
      double dw = ProgressStyle.width(g, doubt, false, ProgressStyle.BODY + 2);
      ProgressStyle.text(
          g, doubt, false, ProgressStyle.BODY + 2, ProgressStyle.TEXT, right - dw, 68);
      right -= dw + 14;
      String level = texts.level(person.level());
      double lw = ProgressStyle.width(g, level, true, ProgressStyle.BIG);
      ProgressStyle.text(g, level, true, ProgressStyle.BIG, ProgressStyle.TEXT, right - lw, 69);
      right -= lw + 24;
    }
    String under = under();
    ProgressStyle.fitted(
        g,
        person.name(),
        true,
        34,
        ProgressStyle.TEXT,
        left,
        under.isEmpty() ? 68 : 54,
        right - left);
    if (!under.isEmpty()) {
      ProgressStyle.fitted(
          g, under, false, ProgressStyle.BODY, ProgressStyle.TEXT, left, 84, right - left);
    }
  }

  /** Their rank in the records and the other names they go by. */
  private String under() {
    PlayerRatings.Player rated = person.rated();
    if (rated == null) return "";
    List<String> all = new ArrayList<>();
    if (!rated.declared().isEmpty()) all.add(texts.format("people.declared", rated.declared()));
    for (String n : rated.names()) if (!n.equals(person.name())) all.add(n);
    return String.join(", ", all);
  }

  private void buttons(Graphics2D g, double x, double y, double w) {
    double at = x;
    if (status.busy()) {
      at = button(g, texts.get("stop"), at, y, true, desk::stop, 12);
      ProgressStyle.fitted(
          g,
          ProgressWindow.words(texts, status),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          at + 4,
          y + 28,
          x + w - at - 4);
      return;
    }
    if (person.waiting() > 0) {
      String grade =
          person.waiting() == 1
              ? texts.get("people.gradeOne")
              : texts.format("people.grade", texts.count(person.waiting()));
      at = button(g, grade, at, y, true, () -> desk.gradePlayer(id), 12);
    }
    if (!mine) {
      if (people.hung().contains(id)) {
        at = button(g, texts.get("people.takeDown"), at, y, false, () -> desk.takeDown(id), 12);
      } else if (!onWall && !people.me().isEmpty()) {
        at = button(g, texts.get("people.hang"), at, y, false, () -> desk.hang(person.name()), 12);
      }
      at = button(g, texts.get("people.me"), at, y, false, () -> desk.me(person.name()), 12);
    }
    String same = texts.get("people.same");
    if (at + buttonWidth(g, same) <= x + w) {
      button(g, same, at, y, false, () -> desk.alsoIs(person));
    }
  }

  /** A button and the gap after it; returns where the next one begins. */
  private double button(
      Graphics2D g, String words, double x, double y, boolean main, Runnable press, int gap) {
    button(g, words, x, y, main, press);
    return x + buttonWidth(g, words) + gap;
  }

  private void graph(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CHART, ProgressStyle.CARD);
    double tabs = tabsWidth(g, ranges());
    tabs(
        g,
        ranges(),
        range,
        x + w - 24,
        y + 38,
        i -> {
          range = i;
          chart = chart();
          play(700);
        });
    String about =
        won + lost > 0
            ? texts.format("people.between", person.name(), won, lost)
            : texts.get("graph.level.about");
    ProgressStyle.fitted(
        g, about, true, ProgressStyle.HEAD - 2, ProgressStyle.TEXT, x + 24, y + 38, w - 78 - tabs);
    if (chart.empty()) {
      ProgressStyle.fitted(
          g,
          texts.get("chart.nothing"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + 24,
          y + 80,
          w - 48);
      return;
    }
    int game = chart.paint(g, x + 12, y + 64, w - 24, CHART - 74, moved, mouse);
    if (game < 0) return;
    zone(new Rectangle2D.Double(x, y + 50, w, CHART - 50), () -> host.openGame(game), null);
  }

  private void tiles(Graphics2D g, double x, double y, double w) {
    PlayerRatings.Player p = person.rated();
    double each = (w - 3 * 12) / 4;
    double at = x;
    String range = texts.range(p.low(), p.high());
    tile(g, "people.range", range, 0, at, y, each);
    at += each + 12;
    double by = p.strength() - p.earlier();
    tile(
        g,
        "people.earlier",
        Double.isNaN(p.earlier()) ? "\u2013" : texts.level(p.earlier()),
        Math.abs(by) >= MOVED ? by : 0,
        at,
        y,
        each);
    at += each + 12;
    tile(g, "people.firstChoice", Math.round(100 * p.firstChoice()) + "%", 0, at, y, each);
    at += each + 12;
    tile(g, "people.record", p.wins() + " \u2013 " + p.losses(), 0, at, y, each);
  }

  /**
   * @param by how far the level has moved since, for the arrow beside it; 0 for none
   */
  private void tile(
      Graphics2D g, String key, String value, double by, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, TILE - 4, ProgressStyle.CARD);
    ProgressStyle.fitted(
        g, texts.get(key), true, ProgressStyle.BODY, ProgressStyle.MUTED, x + 18, y + 32, w - 32);
    double vw =
        ProgressStyle.fitted(
            g, value, true, 24, ProgressStyle.TEXT, x + 18, y + 68, w - (by == 0 ? 32 : 96));
    if (by == 0) return;
    Color c = by > 0 ? ProgressStyle.UP : ProgressStyle.DOWN;
    double ax = x + 18 + vw + 20;
    ProgressArt.arrow(g, ax, y + 60, by > 0, c);
    ProgressStyle.text(
        g, ProgressTexts.one(Math.abs(by)), true, ProgressStyle.BODY, c, ax + 13, y + 67);
  }

  // ---- the games

  private void table(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, TABLE_HEAD + games.size() * ROW + 12.0, ProgressStyle.CARD);
    double right = x + w - 24;
    if (w >= WIDE) {
      heading(g, texts.get("people.firstChoice"), right, y, 116);
      right -= 126;
    }
    heading(g, texts.get("people.zhangqi"), right, y, 116);
    heading(g, texts.get("playedAt"), right - 126, y, 116);
    ProgressStyle.fitted(
        g,
        texts.count(games.size()).equals("1")
            ? texts.get("wall.game")
            : texts.format("wall.games", texts.count(games.size())),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 24,
        y + 38,
        w - 48 - 440);
    double top = y + TABLE_HEAD;
    Rectangle seen = getVisibleRect();
    if (seen.isEmpty()) seen = new Rectangle(0, 0, getWidth(), getHeight());
    int first = (int) Math.max(0, (seen.y - top) / ROW);
    int last = (int) Math.min(games.size() - 1, (seen.y + seen.height - top) / ROW);
    for (int i = first; i <= last; i++) game(g, games.get(i), i, x, top + i * ROW, w);
  }

  private void heading(Graphics2D g, String words, double right, double y, double room) {
    double hw = Math.min(room, ProgressStyle.width(g, words, false, ProgressStyle.SMALL));
    ProgressStyle.fitted(
        g, words, false, ProgressStyle.SMALL, ProgressStyle.MUTED, right - hw, y + 38, room);
  }

  private void game(
      Graphics2D g, PlayerRatings.Performance p, int i, double x, double y, double w) {
    if (over(x, y, w, ROW)) {
      g.setColor(ProgressStyle.RAISED);
      g.fill(new RoundRectangle2D.Double(x + 8, y + 1, w - 16, ROW - 2, 16, 16));
    } else if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new java.awt.BasicStroke(1.2f));
      g.draw(new Line2D.Double(x + 24, y, x + w - 24, y));
    }
    double base = y + ROW / 2.0 + 6.5;
    int body = ProgressStyle.BODY;
    ProgressStyle.stone(g, x + 34, y + ROW / 2.0, 8.5, p.black());
    ProgressStyle.fitted(g, p.game().date(), false, body, ProgressStyle.MUTED, x + 54, base, 104);
    double right = x + w - 24;
    double grade = w < WIDE ? right : right - 126;
    double resultAt = grade - 126 - 90 - 72;
    List<String> notes = new ArrayList<>();
    if (p.aiLike()) notes.add(texts.get("people.aiLike"));
    if (p.game().partial()) notes.add(texts.get("people.partial"));
    double room = resultAt - 14 - (x + 164);
    double nw =
        ProgressStyle.fitted(g, p.opponent(), true, body, ProgressStyle.TEXT, x + 164, base, room);
    if (!notes.isEmpty() && room - nw > 60) {
      ProgressStyle.fitted(
          g,
          String.join(", ", notes),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.HONEY,
          x + 164 + nw + 10,
          base,
          room - nw - 10);
    }
    if (p.outcome() != 0) {
      ProgressStyle.fitted(
          g,
          texts.get(p.outcome() > 0 ? "legend.won" : "legend.lost"),
          true,
          body,
          p.outcome() > 0 ? ProgressStyle.UP : ProgressStyle.DOWN,
          resultAt,
          base,
          68);
    }
    ProgressStyle.right(
        g, texts.level(p.shown()), true, body, ProgressStyle.TEXT, grade - 126, base);
    ProgressStyle.right(
        g, texts.level(p.side().rank()), false, body, ProgressStyle.MUTED, grade, base);
    if (w >= WIDE) {
      ProgressStyle.right(
          g,
          Math.round(100 * p.side().firstChoice()) + "%",
          false,
          body,
          ProgressStyle.MUTED,
          right,
          base);
    }
    int id = p.game().id();
    zone(x, y, w, ROW, () -> host.openGame(id));
  }
}
