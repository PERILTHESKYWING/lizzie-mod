package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages;
import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.ThenNow;
import featurecat.lizzie.progress.Trend;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The graphs: five things that change with time, one of them large; the player of some time ago
 * beside the player of today; and what the games say on average.
 */
final class ProgressGraphsPage extends ProgressPage {
  /** What can be looked at over time. */
  enum Graph {
    LEVEL,
    MISTAKES,
    POINTS,
    GAMES,
    TRAINING
  }

  /** Room for the words over the averages. */
  private static final int AVERAGES = 44;

  static final Color LOST = new Color(0xE0, 0x6A, 0x50);
  private static final Color OTHER = new Color(0xB9, 0xAF, 0x97);
  private static final Color[] STAGES = {
    new Color(0x2F, 0x94, 0x68), new Color(0x3F, 0x82, 0xB8), new Color(0xC7, 0x6B, 0x1E)
  };

  static final int PAINTING = 92;
  private static final int TILE = 118;
  private static final int GAP = 18;

  /** The large graph takes what a tall window leaves over, but no more than this. */
  private static final int TALLEST = 420;

  /** The large graph and the old self beside today's are both on the first screen. */
  private static final int CHART = 284;

  private static final int THEN = 232;

  /** How far back the player looks at themself, in days; the last one is the beginning. */
  private static final int[] AGO = {90, 180, 365, 0};

  private int range = 1;
  private Graph graph = Graph.LEVEL;
  private int ago = -1;
  private LocalDate from;
  private ProgressChart chart;
  private List<ThenNow> then = List.of();
  private final double[][] sparks = new double[Graph.values().length][];
  private final String[] values = new String[Graph.values().length];

  /** Whether the points lost got better (1) or worse (-1), 0 when that may be luck. */
  private int turn;

  ProgressGraphsPage(Host host) {
    super(host);
  }

  @Override
  void show(Progress progress) {
    boolean first = data == null;
    super.show(progress);
    if (first && games().size() < 5) range = ProgressLevelPage.RANGES.length - 1;
    lookBack();
    build();
  }

  @Override
  void enter() {
    if (data != null) play(900);
  }

  /** The players of earlier there is something to say about, each once. */
  private void lookBack() {
    List<ThenNow> all = new ArrayList<>();
    for (int days : AGO) {
      // the day before the span of the graphs begins, so that both begin at the same level
      LocalDate day = days == 0 ? LocalDate.of(1900, 1, 1) : data.today().minusDays(days + 1);
      ThenNow t = ThenNow.of(data.games(), data.track(), day);
      // looking back beyond the first games finds the first games again
      all.add(t != null && (days == 0 || !t.then().isAfter(day)) ? t : null);
    }
    then = all;
    if (ago < 0 || then.get(ago) == null) {
      ago = -1;
      for (int i = 0; i < AGO.length; i++) if (ago < 0 && then.get(i) != null) ago = i;
    }
  }

  private List<MyGame> games() {
    int days = ProgressLevelPage.RANGES[range];
    return Averages.since(data.games(), days == 0 ? null : data.today().minusDays(days));
  }

  /** The first day that is shown. */
  private LocalDate first() {
    int days = ProgressLevelPage.RANGES[range];
    LocalDate first = data.ledger().since();
    for (MyGame m : data.games()) {
      if (m.day() != null) {
        if (m.day().isBefore(first)) first = m.day();
        break;
      }
    }
    LocalDate least = data.today().minusDays(13);
    if (first.isAfter(least)) first = least;
    LocalDate wanted = data.today().minusDays(days);
    return days > 0 && wanted.isAfter(first) ? wanted : first;
  }

  private void build() {
    from = first();
    chart = chart(graph);
    List<Trend.Bar> bars = Trend.bars(data.ledger(), data.games(), from, data.today());
    Ledger.Day sum = data.ledger().between(from, data.today());
    List<Trend.Dot> loss = recent(Trend.of(Trend.Loss.ALL, data.games()));
    turn = Trend.turn(loss);
    set(
        Graph.LEVEL,
        texts.level(data.level()),
        level(data.track(), from).stream().mapToDouble(ProgressChart.Spot::value).toArray());
    set(
        Graph.MISTAKES,
        loss.isEmpty() ? "-" : two(loss.get(loss.size() - 1).smooth()),
        loss.stream().mapToDouble(d -> -d.smooth()).toArray());
    set(
        Graph.POINTS,
        texts.count(sum.points()),
        bars.stream().mapToDouble(b -> b.earned().points()).toArray());
    set(
        Graph.GAMES,
        texts.count(games().size()),
        bars.stream().mapToDouble(Trend.Bar::played).toArray());
    set(
        Graph.TRAINING,
        texts.count(sum.right()),
        bars.stream().mapToDouble(b -> b.earned().right()).toArray());
  }

  private void set(Graph g, String value, double[] spark) {
    values[g.ordinal()] = value;
    sparks[g.ordinal()] = spark;
  }

  /** Points lost, which hang below zero in the graphs: up is always better. */
  static String two(double v) {
    return String.format(Locale.US, "%.2f", Math.abs(v));
  }

  private List<Trend.Dot> recent(List<Trend.Dot> all) {
    return all.stream().filter(d -> !d.day().isBefore(from)).toList();
  }

  private MyGame game(int id) {
    for (MyGame m : data.games()) if (m.id() == id) return m;
    return null;
  }

  /** The level as spots, the games of one day side by side. */
  private List<ProgressChart.Spot> level(SkillTrack track, LocalDate since) {
    return level(
        texts,
        track,
        since,
        id -> {
          MyGame m = game(id);
          return m == null
              ? List.of()
              : List.of(
                  texts.format("against", m.opponent(), texts.dayAndYear(m.day())),
                  texts.format("chart.game", texts.level(m.shown())));
        });
  }

  /** A player's level over time, for a chart. */
  static List<ProgressChart.Spot> level(
      ProgressTexts texts,
      SkillTrack track,
      LocalDate since,
      java.util.function.IntFunction<List<String>> about) {
    List<ProgressChart.Spot> spots = new ArrayList<>();
    List<SkillTrack.Point> points = track.points();
    SkillTrack.Point before = null;
    for (int i = 0; i < points.size(); ) {
      int end = i;
      while (end < points.size() && points.get(end).day() == points.get(i).day()) end++;
      for (int k = i; k < end; k++) {
        SkillTrack.Point p = points.get(k);
        if (p.day() < since.toEpochDay()) {
          before = p;
          continue;
        }
        if (before != null) {
          spots.add(
              new ProgressChart.Spot(
                  since.toEpochDay(),
                  before.hindsight(),
                  before.hindsightSd(),
                  Double.NaN,
                  List.of(texts.level(before.hindsight())),
                  -1));
          before = null;
        }
        List<String> words = new ArrayList<>(List.of(texts.level(p.hindsight())));
        words.addAll(about.apply(p.gameId()));
        spots.add(
            new ProgressChart.Spot(
                p.day() + (k - i + 1) / (double) (end - i + 1),
                p.hindsight(),
                p.hindsightSd(),
                p.shown(),
                words,
                p.gameId()));
      }
      i = end;
    }
    if (before != null) {
      spots.add(
          new ProgressChart.Spot(
              since.toEpochDay(),
              before.hindsight(),
              before.hindsightSd(),
              Double.NaN,
              List.of(texts.level(before.hindsight())),
              -1));
    }
    return spots;
  }

  private ProgressChart chart(Graph graph) {
    ProgressChart c =
        new ProgressChart(texts, from, data.today())
            .mark(new ProgressChart.Mark(data.ledger().since(), texts.get("chart.dayOne")));
    return switch (graph) {
      case LEVEL ->
          c.heights(texts::level, 0.5)
              .mark(null)
              .lines(
                  List.of(new ProgressChart.Line(level(data.track(), from), ProgressStyle.UP, "")));
      case MISTAKES -> {
        List<ProgressChart.Line> lines = new ArrayList<>();
        Trend.Loss[] stages = {Trend.Loss.OPENING, Trend.Loss.MIDDLE, Trend.Loss.ENDGAME};
        for (int i = 0; i < stages.length; i++) {
          String name = texts.of("Progress.group." + stages[i].name().toLowerCase(Locale.ROOT));
          List<ProgressChart.Spot> spots = new ArrayList<>();
          List<Trend.Dot> dots = recent(Trend.of(stages[i], data.games()));
          for (Trend.Dot d : dots) {
            MyGame m = game(d.gameId());
            spots.add(
                new ProgressChart.Spot(
                    d.day().toEpochDay() + 0.5,
                    -d.smooth(),
                    0,
                    Double.NaN,
                    List.of(
                        texts.format("chart.loss", name, two(d.value())),
                        m == null
                            ? texts.dayAndYear(d.day())
                            : texts.format("against", m.opponent(), texts.dayAndYear(d.day()))),
                    d.gameId()));
          }
          lines.add(new ProgressChart.Line(spots, STAGES[i], name));
        }
        yield c.heights(v -> two(v), 0.05).mark(null).lines(lines);
      }
      case POINTS -> {
        List<ProgressChart.Bar> bars = new ArrayList<>();
        for (Trend.Bar b : bars()) {
          Ledger.Day e = b.earned();
          List<String> words = new ArrayList<>(List.of(span(b)));
          words.add(texts.format("points.sum", texts.count(e.points())));
          bars.add(
              new ProgressChart.Bar(
                  b.from(), b.to(), new double[] {e.games(), e.training(), e.bonus()}, words));
        }
        yield c.heights(v -> texts.count(Math.round(v)), 100)
            .bars(bars, ProgressStyle.JADE, ProgressStyle.BLUE, ProgressStyle.GOLD);
      }
      case GAMES -> {
        List<ProgressChart.Bar> bars = new ArrayList<>();
        for (Trend.Bar b : bars()) {
          bars.add(
              new ProgressChart.Bar(
                  b.from(),
                  b.to(),
                  new double[] {b.won(), b.lost(), b.played() - b.won() - b.lost()},
                  List.of(span(b), texts.format("won", b.won()), texts.format("lost", b.lost()))));
        }
        yield c.heights(v -> texts.count(Math.round(v)), 1)
            .mark(null)
            .bars(bars, ProgressStyle.JADE, LOST, OTHER);
      }
      case TRAINING -> {
        List<ProgressChart.Bar> bars = new ArrayList<>();
        for (Trend.Bar b : bars()) {
          Ledger.Day e = b.earned();
          bars.add(
              new ProgressChart.Bar(
                  b.from(),
                  b.to(),
                  new double[] {e.right(), e.asked() - e.right()},
                  List.of(
                      span(b),
                      texts.format(
                          "chart.right", texts.count(e.right()), texts.count(e.asked())))));
        }
        yield c.heights(v -> texts.count(Math.round(v)), 1).bars(bars, ProgressStyle.JADE, OTHER);
      }
    };
  }

  private List<Trend.Bar> bars() {
    return Trend.bars(data.ledger(), data.games(), from, data.today());
  }

  private String span(Trend.Bar b) {
    return switch (Trend.span(from, data.today())) {
      case DAY -> texts.day(b.from());
      case WEEK -> texts.format("week.of", texts.day(b.from()));
      case MONTH -> texts.month(YearMonth.from(b.from()));
    };
  }

  private void choose(int index) {
    range = index;
    build();
    play(700);
  }

  void look(Graph g) {
    graph = g;
    chart = chart(g);
    play(700);
  }

  Graph graph() {
    return graph;
  }

  /** How tall the large graph is in the window as it stands. */
  private int large() {
    int seen = getParent() == null ? 0 : getParent().getHeight();
    int left = seen - (PAINTING + GAP + TILE + GAP + GAP + THEN + 6);
    return Math.max(CHART, Math.min(TALLEST, left));
  }

  @Override
  int heightFor(int width) {
    int graphs = PAINTING + GAP + TILE + GAP + large() + GAP + THEN + GAP;
    return graphs + AVERAGES + ProgressAverages.HEIGHT + 14;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    // on a narrow page the boat would lie under the words
    ProgressStyle.cover(
        g,
        ProgressStyle.picture("lake"),
        0,
        0,
        width < 860 ? 1280 : Math.max(width, 980),
        PAINTING,
        0.2,
        0.5);
    double tabs = tabsWidth(g, ranges());
    ProgressStyle.fitted(
        g, texts.get("page.graphs"), true, 34, ProgressStyle.TEXT, pad, 58, wide - tabs - 30);
    tabs(g, ranges(), range, width - pad, 54, this::choose);
    double y = PAINTING + GAP;
    double t = StudyMotion.settle(moved);
    int n = Graph.values().length;
    double each = (wide - (n - 1) * 12) / n;
    for (Graph k : Graph.values()) tile(g, k, pad + k.ordinal() * (each + 12), y, each);
    y += TILE + GAP;
    int large = large();
    large(g, pad, y, wide, large);
    y += large + GAP;
    then(g, pad, y, wide, t);
    y += THEN + GAP;
    List<MyGame> games = games();
    ProgressStyle.fitted(
        g,
        texts.format("averages.over", texts.count(games.size())),
        true,
        ProgressStyle.HEAD,
        ProgressStyle.TEXT,
        pad,
        y + 26,
        wide);
    new ProgressAverages(texts, data).paint(g, games, pad, y + AVERAGES, wide, t);
  }

  private String name(Graph k) {
    return texts.get("graph." + k.name().toLowerCase(Locale.ROOT));
  }

  private void tile(Graphics2D g, Graph k, double x, double y, double w) {
    boolean on = k == graph;
    boolean over = over(x, y, w, TILE);
    ProgressStyle.card(
        g, x, y, w, TILE - 4, on || over ? ProgressStyle.RAISED : ProgressStyle.CARD);
    ProgressStyle.fitted(
        g, name(k), true, ProgressStyle.BODY, ProgressStyle.TEXT, x + 16, y + 29, w - 28);
    double vw =
        ProgressStyle.fitted(
            g, values[k.ordinal()], true, 26, ProgressStyle.TEXT, x + 16, y + 60, w - 28);
    if (k == Graph.LEVEL) change(g, x + 16 + vw + 14, y + 59, x + w - 12);
    spark(g, sparks[k.ordinal()], k, x + 16, y + 72, w - 32, 26);
    if (on) {
      g.setColor(ProgressStyle.JADE);
      g.fill(new RoundRectangle2D.Double(x + 16, y + TILE - 10, w - 32, 4, 4, 4));
    }
    zone(x, y, w, TILE, () -> look(k));
  }

  /** How far the level moved in the time that is shown, 0 when that may be luck. */
  private double moved() {
    double[] course = sparks[Graph.LEVEL.ordinal()];
    if (course.length == 0) return 0;
    return ProgressLevelPage.moved(course[0], course[course.length - 1], data.track());
  }

  /** That change beside the level, where there is room for it. */
  private void change(Graphics2D g, double x, double base, double right) {
    double by = moved();
    String words = ProgressTexts.one(Math.abs(by));
    if (by == 0 || x + 17 + ProgressStyle.width(g, words, true, 18) > right) return;
    Color c = by > 0 ? ProgressStyle.UP : ProgressStyle.DOWN;
    ProgressLevelPage.arrow(g, x, base - 13, 12, by > 0, c);
    ProgressStyle.text(g, words, true, 18, c, x + 17, base);
  }

  /** The course of a value in one small stroke, or its bars. */
  private void spark(Graphics2D g, double[] v, Graph k, double x, double y, double w, double h) {
    if (v == null || v.length == 0) return;
    boolean line = k == Graph.LEVEL || k == Graph.MISTAKES;
    double low = line ? Double.POSITIVE_INFINITY : 0;
    double high = line ? Double.NEGATIVE_INFINITY : 0;
    for (double d : v) {
      low = Math.min(low, d);
      high = Math.max(high, d);
    }
    if (!line) {
      if (high <= 0) return;
      double each = w / v.length;
      g.setColor(StudyUi.alpha(ProgressStyle.JADE, 0.75));
      for (int i = 0; i < v.length; i++) {
        double bh = h * v[i] / high;
        if (bh <= 0) continue;
        g.fill(
            new Rectangle2D.Double(
                x + i * each, y + h - bh, Math.max(1, each - Math.min(2, each * 0.25)), bh));
      }
      return;
    }
    double way = k == Graph.LEVEL ? moved() : turn;
    Color c = way > 0 ? ProgressStyle.UP : way < 0 ? LOST : OTHER;
    spark(g, v, x, y, w, h, k == Graph.LEVEL ? 0.6 : 0.1, c);
  }

  /**
   * A small line.
   *
   * @param span the least difference that fills its height
   */
  static void spark(
      Graphics2D g, double[] v, double x, double y, double w, double h, double span, Color c) {
    double low = java.util.Arrays.stream(v).min().orElse(0);
    double high = java.util.Arrays.stream(v).max().orElse(0);
    double room = Math.max(span, high - low);
    double middle = (low + high) / 2;
    Path2D.Double p = new Path2D.Double();
    double lx = x;
    double ly = y + h / 2;
    for (int i = 0; i < v.length; i++) {
      lx = x + (v.length == 1 ? w : i * w / (v.length - 1));
      ly = y + h / 2 - (v[i] - middle) / room * h;
      if (i == 0) p.moveTo(v.length == 1 ? x : lx, ly);
      if (i > 0 || v.length == 1) p.lineTo(lx, ly);
    }
    g.setColor(c);
    g.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(p);
    g.fill(new Ellipse2D.Double(lx - 4, ly - 4, 8, 8));
  }

  private void large(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double legend = legend(g, x + w - 24, y + 38);
    ProgressStyle.fitted(
        g,
        texts.get("graph." + graph.name().toLowerCase(Locale.ROOT) + ".about"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 24,
        y + 38,
        w - 70 - legend);
    if (chart.empty()) {
      ProgressStyle.lines(
          g,
          texts.get(graph == Graph.TRAINING ? "chart.noTraining" : "chart.nothing"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + 24,
          y + 80,
          w - 48);
      return;
    }
    int game = chart.paint(g, x + 12, y + 60, w - 24, h - 66, moved, mouse);
    if (game < 0) return;
    zone(new Rectangle2D.Double(x, y + 50, w, h - 50), () -> host.openGame(game), null);
  }

  /** What the colours of the bars say; returns how wide it is. */
  private double legend(Graphics2D g, double right, double y) {
    String[] keys =
        switch (graph) {
          case POINTS -> new String[] {"legend.games", "legend.training", "legend.bonus"};
          case GAMES -> new String[] {"legend.won", "legend.lost"};
          case TRAINING -> new String[] {"legend.right", "legend.wrong"};
          default -> new String[0];
        };
    Color[] colours =
        switch (graph) {
          case POINTS -> new Color[] {ProgressStyle.JADE, ProgressStyle.BLUE, ProgressStyle.GOLD};
          case GAMES -> new Color[] {ProgressStyle.JADE, LOST};
          default -> new Color[] {ProgressStyle.JADE, OTHER};
        };
    double x = right;
    for (int i = keys.length - 1; i >= 0; i--) {
      String words = texts.get(keys[i]);
      double w = ProgressStyle.width(g, words, false, ProgressStyle.SMALL);
      x -= w;
      ProgressStyle.text(g, words, false, ProgressStyle.SMALL, ProgressStyle.TEXT, x, y);
      x -= 20;
      g.setColor(colours[i]);
      g.fill(new RoundRectangle2D.Double(x, y - 12, 13, 13, 5, 5));
      x -= 18;
    }
    return right - x;
  }

  // ---- then and now

  private void then(Graphics2D g, double x, double y, double w, double t) {
    ProgressStyle.card(g, x, y, w, THEN, ProgressStyle.CARD);
    ThenNow now = ago < 0 ? null : then.get(ago);
    List<String> names = new ArrayList<>();
    List<Integer> of = new ArrayList<>();
    Set<LocalDate> days = new HashSet<>();
    for (int i = 0; i < AGO.length; i++) {
      if (then.get(i) == null || !days.add(then.get(i).then())) continue;
      names.add(texts.get("then.ago." + AGO[i]));
      of.add(i);
    }
    double tabs = names.size() > 1 ? tabsWidth(g, names) : 0;
    ProgressStyle.fitted(
        g,
        texts.get("then"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 24,
        y + 38,
        w - 78 - tabs);
    if (now == null) {
      ProgressStyle.lines(
          g,
          texts.get("then.none"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + 24,
          y + 80,
          w - 48);
      return;
    }
    if (names.size() > 1) {
      tabs(
          g,
          names,
          Math.max(0, of.indexOf(ago)),
          x + w - 24,
          y + 38,
          i -> {
            ago = of.get(i);
            play(600);
          });
    }
    // the level is the longest to write
    double each = (w - 48) / (ThenNow.Measure.values().length + 0.35);
    double at = x + 24;
    double lost = -1;
    double end = -1;
    for (ThenNow.Row r : now.rows()) {
      double room = r.measure() == ThenNow.Measure.LEVEL ? 1.35 * each : each;
      if (r.measure().isLoss()) {
        if (lost < 0) lost = at;
        end = at + room;
      }
      slope(g, r, at, y, room, t);
      at += room;
    }
    if (lost >= 0) {
      // one heading for three columns: its line goes on to the end of the last
      double to = end - apart(each);
      double words =
          ProgressStyle.fitted(
              g,
              texts.get("graph.mistakes.about"),
              false,
              ProgressStyle.SMALL,
              ProgressStyle.MUTED,
              lost,
              y + 67,
              to - lost);
      if (lost + words + 26 < to) {
        g.setColor(ProgressStyle.LIP);
        g.setStroke(new BasicStroke(1.4f));
        g.draw(new Line2D.Double(lost + words + 12, y + 61.5, to, y + 61.5));
      }
    }
    ProgressStyle.fitted(
        g,
        texts.format("then.about", texts.month(YearMonth.from(now.then())), now.games()),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        x + 24,
        y + THEN - 16,
        w - 48);
  }

  /** What a full rise is for a measure. */
  private static double scale(ThenNow.Measure m) {
    return switch (m) {
      case LEVEL -> 2;
      case WON -> 0.4;
      default -> 0.6;
    };
  }

  private String value(ThenNow.Measure m, double v) {
    return switch (m) {
      case LEVEL -> texts.level(v);
      case WON -> Math.round(100 * v) + "%";
      default -> two(v);
    };
  }

  /** The empty room at the right of a column. */
  private static double apart(double column) {
    return Math.max(26, Math.min(58, column * 0.3));
  }

  /** One measure as a line from then to now; up is always better. */
  private void slope(Graphics2D g, ThenNow.Row r, double x, double y, double w, double t) {
    ProgressStyle.fitted(
        g,
        texts.of(r.measure().key()),
        true,
        ProgressStyle.BODY,
        ProgressStyle.TEXT,
        x,
        y + 91,
        w - 14);
    double by = (r.now() - r.then()) / scale(r.measure());
    if (r.measure().isLoss()) by = -by;
    by = Math.max(-1, Math.min(1, by));
    double middle = y + 131;
    double half = 22;
    double ax = x + 9;
    // the gap to the next measure is wider than any gap inside this one
    double foot = x + w - apart(w);
    double bx = foot - 9;
    double ay = middle + by * half;
    double end = middle - by * half;
    double px = ax + (bx - ax) * t;
    double py = ay + (end - ay) * t;
    Color c = !r.certain() ? OTHER : r.better() ? ProgressStyle.JADE : LOST;
    g.setColor(c);
    g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(ax, ay, px, py));
    g.setColor(ProgressStyle.CARD);
    g.fill(new Ellipse2D.Double(ax - 7, ay - 7, 14, 14));
    g.setColor(c);
    g.setStroke(new BasicStroke(3.4f));
    g.draw(new Ellipse2D.Double(ax - 6, ay - 6, 12, 12));
    g.fill(new Ellipse2D.Double(px - 9, py - 9, 18, 18));
    // what was under the hollow dot, what is under the full one
    double base = y + 187;
    double was =
        ProgressStyle.text(
            g,
            value(r.measure(), r.then()),
            false,
            ProgressStyle.BODY,
            ProgressStyle.MUTED,
            x,
            base);
    if (t < 0.6) return;
    String is = value(r.measure(), r.now());
    double iw = ProgressStyle.width(g, is, true, ProgressStyle.BODY + 2);
    double tx = Math.max(x + was + 8, foot - iw);
    Color words =
        !r.certain() ? ProgressStyle.TEXT : c == LOST ? ProgressStyle.DOWN : ProgressStyle.UP;
    ProgressStyle.text(g, is, true, ProgressStyle.BODY + 2, words, tx, base);
  }
}
