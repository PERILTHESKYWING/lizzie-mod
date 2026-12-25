package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.ThenNow;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The graphs: the small ones to choose from, below them the large one. */
final class PhoneGraphsPage extends ProgressGraphsPage {
  private static final int PLOT = 240;
  private static final int SMALL_TILE = 92;
  private static final int SCENE = 2 * SMALL_TILE + 34;
  private static final int SIDE = 16;
  private static final int BETWEEN = 8;

  /** The line that says what the lower slopes stand for. */
  private static final int LOSSES = 36;

  PhoneGraphsPage(Host host) {
    super(host);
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
  void look(Graph g) {
    mouse = null;
    super.look(g);
    changed();
    scrollRectToVisible(new Rectangle(0, SCENE, getWidth(), PLOT + 150));
  }

  @Override
  void choose(int index) {
    mouse = null;
    super.choose(index);
    changed();
  }

  /** Three names have no room beside a phone's graph: the colours are explained above it. */
  @Override
  ProgressChart chart(Graph graph) {
    ProgressChart chart = super.chart(graph);
    List<ProgressChart.Line> lines = new ArrayList<>();
    for (ProgressChart.Line l : chart.lines) {
      lines.add(new ProgressChart.Line(l.spots(), l.colour(), "", l.faint()));
    }
    return chart.lines(lines);
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    ProgressStyle.cover(g, ProgressStyle.picture("lake"), 0, 0, width, SCENE, 0.2, 0.5);
    double each = (w - BETWEEN) / 2;
    small(g, Graph.LEVEL, PAD, 13, each);
    small(g, Graph.MISTAKES, PAD + each + BETWEEN, 13, each);
    each = (w - 2 * BETWEEN) / 3;
    double x = PAD;
    for (Graph k : new Graph[] {Graph.POINTS, Graph.GAMES, Graph.TRAINING}) {
      small(g, k, x, 13 + SMALL_TILE + BETWEEN, each);
      x += each + BETWEEN;
    }
    spread(g, ranges(), range, PAD, SCENE + 32, w, this::choose);
    double y = SCENE + 60;
    y = plot(g, PAD, y, w) + GAP;
    double t = StudyMotion.settle(moved);
    y = compared(g, PAD, y, w, t) + GAP;
    List<MyGame> games = games();
    ProgressStyle.lines(
        g,
        texts.format("averages.over", texts.count(games.size())),
        true,
        ProgressStyle.HEAD,
        ProgressStyle.TEXT,
        PAD + 4,
        y + 24,
        w);
    y += 44;
    return new PhoneAverages(texts, data).lay(g, games, PAD, y, w, t) + GAP;
  }

  /** A value to choose, lower than on the desktop: the graph has to be on the screen with them. */
  private void small(Graphics2D g, Graph k, double x, double y, double w) {
    boolean on = k == graph;
    int in = 12;
    ProgressStyle.card(
        g, x, y, w, SMALL_TILE - 4, on ? ProgressStyle.RAISED : ProgressStyle.CARD);
    double room = w - 2 * in;
    int body = ProgressStyle.BODY;
    ProgressStyle.fitted(g, name(k), true, body, ProgressStyle.TEXT, x + in, y + 25, room);
    String value = values[k.ordinal()];
    double wide =
        ProgressStyle.fitted(g, value, true, 24, ProgressStyle.TEXT, x + in, y + 51, room);
    if (k == Graph.LEVEL) change(g, x + in + wide + 10, y + 50, x + w - in);
    spark(g, sparks[k.ordinal()], k, x + in, y + 60, room, 16);
    if (on) {
      g.setColor(ProgressStyle.JADE);
      g.fill(new RoundRectangle2D.Double(x + in, y + SMALL_TILE - 9, room, 4, 4, 4));
    }
    zone(x, y, w, SMALL_TILE, () -> look(k));
  }

  private double plot(Graphics2D g, double x, double y, double w) {
    double in = w - 2 * SIDE;
    String about = texts.get("graph." + graph.name().toLowerCase(Locale.ROOT) + ".about");
    int head = ProgressStyle.HEAD - 2;
    double at = y + 36;
    double top = 0;
    // once to see how high it gets, once on its card
    Graphics2D blind = Graphics2D.blind(0, 0, 1, 1);
    for (Graphics2D on : new Graphics2D[] {blind, g}) {
      if (on == g) ProgressStyle.card(g, x, y, w, top - y + PLOT + 12, ProgressStyle.CARD);
      top = ProgressStyle.lines(on, about, true, head, ProgressStyle.TEXT, x + SIDE, at, in);
      top = key(on, x + SIDE, top) + 2;
    }
    if (chart.empty()) {
      String none = texts.get(graph == Graph.TRAINING ? "chart.noTraining" : "chart.nothing");
      ProgressStyle.lines(
          g, none, false, ProgressStyle.BODY, ProgressStyle.MUTED, x + SIDE, top + 20, in);
      return top + PLOT + 12;
    }
    graph(x, top - 20, w, PLOT + 20);
    int game = chart.paint(g, x + 2, top, w - 8, PLOT, moved, mouse);
    double end = top + PLOT + 12;
    if (game < 0) return end;
    String words = "Open this game";
    double ww = buttonWidth(g, words);
    button(g, words, x + (w - ww) / 2, end + 12, false, () -> host.openGame(game));
    return end + 12 + BUTTON + 4;
  }

  /** What the colours say, in one line; returns where the graph may begin. */
  private double key(Graphics2D g, double x, double y) {
    String[] keys =
        switch (graph) {
          case MISTAKES -> new String[] {"group.opening", "group.middle", "group.endgame"};
          case POINTS -> new String[] {"legend.games", "legend.training", "legend.bonus"};
          case GAMES -> new String[] {"legend.won", "legend.lost"};
          case TRAINING -> new String[] {"legend.right", "legend.wrong"};
          default -> new String[0];
        };
    if (keys.length == 0) return y - 12;
    Color[] colours =
        switch (graph) {
          case MISTAKES -> STAGES;
          case POINTS -> new Color[] {ProgressStyle.JADE, ProgressStyle.BLUE, ProgressStyle.GOLD};
          case GAMES -> new Color[] {ProgressStyle.JADE, LOST};
          default -> new Color[] {ProgressStyle.JADE, OTHER};
        };
    double at = x;
    for (int i = 0; i < keys.length; i++) {
      g.setColor(colours[i]);
      g.fill(new RoundRectangle2D.Double(at, y - 12, 13, 13, 5, 5));
      String words = texts.get(keys[i]);
      at += 19;
      at += ProgressStyle.text(g, words, false, ProgressStyle.SMALL, ProgressStyle.TEXT, at, y);
      at += 16;
    }
    return y + 16;
  }

  /** The player of some time ago beside the player of today. */
  private double compared(Graphics2D g, double x, double y, double w, double t) {
    double in = w - 2 * SIDE;
    double left = x + SIDE;
    ThenNow now = ago < 0 ? null : then.get(ago);
    List<Integer> of = new ArrayList<>();
    Set<LocalDate> days = new HashSet<>();
    for (int i = 0; i < AGO.length; i++) {
      if (then.get(i) != null && days.add(then.get(i).then())) of.add(i);
    }
    String about =
        now == null
            ? texts.get("then.none")
            : texts.format("then.about", texts.month(YearMonth.from(now.then())), now.games());
    int size = ProgressStyle.SMALL;
    double base = y + (now == null ? 70 : 352 + LOSSES);
    double end =
        ProgressStyle.lines(
            Graphics2D.blind(0, 0, 1, 1), about, false, size, ProgressStyle.MUTED, left, base, in);
    ProgressStyle.card(g, x, y, w, end - y - 4, ProgressStyle.CARD);
    ProgressStyle.text(
        g, texts.get("then"), true, ProgressStyle.HEAD - 2, ProgressStyle.TEXT, left, y + 36);
    ProgressStyle.lines(g, about, false, size, ProgressStyle.MUTED, left, base, in);
    if (now == null) return end - 4;
    // the times to look back to, one after the other
    double middle = y + 76;
    int place = Math.max(0, of.indexOf(ago));
    if (of.size() > 1) {
      turnButton(g, x + 6, middle - 28, true, place + 1 < of.size(), () -> back(of, place + 1));
      turnButton(g, x + w - 54, middle - 28, false, place > 0, () -> back(of, place - 1));
    }
    ProgressStyle.centred(
        g,
        texts.get("then.ago." + AGO[ago]),
        true,
        ProgressStyle.BODY,
        ProgressStyle.TEXT,
        x + w / 2,
        middle);
    double lost = left;
    double sure = left;
    for (ThenNow.Row r : now.rows()) {
      if (r.measure().isLoss()) {
        // the middle game has the longest name
        double each = in * (r.measure() == ThenNow.Measure.MIDDLE ? 0.38 : 0.31);
        slope(g, r, lost, y + 142 + LOSSES, each, t);
        lost += each;
      } else {
        slope(g, r, sure, y + 12, in / 2, t);
        sure += in / 2;
      }
    }
    if (lost > left) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(new Line2D.Double(left, y + 214, left + in, y + 214));
      String what = texts.get("graph.mistakes.about");
      ProgressStyle.fitted(g, what, false, size, ProgressStyle.MUTED, left, y + 239, in);
    }
    return end - 4;
  }

  private void back(List<Integer> of, int place) {
    ago = of.get(place);
    play(600);
    changed();
  }
}
