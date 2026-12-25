package featurecat.lizzie.gui;

import featurecat.lizzie.progress.PocketPlayer;
import featurecat.lizzie.rating.PlayerRatings;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;

/** One player: their level over time beside the player's own, and the games it comes from. */
final class PhonePlayerPage extends ProgressPlayerPage {
  /** How wide the plate is. */
  private static final int PLATE = 36;

  private static final int SCENE = 148;
  private static final int PLOT = 268;
  private static final int BOX = 84;
  private static final int LINE = 68;
  private static final int SIDE = 16;

  /** What is said while the computer has not answered. */
  private String said = "";

  PhonePlayerPage(Host host, ProgressPlayersPage.Desk desk, Runnable back) {
    super(host, desk, back);
  }

  /** The computer's answer about the player this page is on. */
  void heard(JSONObject o) {
    PlayerRatings.Player rated = null;
    Map<String, featurecat.lizzie.rating.SkillTrack> tracks = Map.of();
    JSONObject packed = o.optJSONObject("player");
    if (packed != null) {
      rated = PocketPlayer.player(packed);
      tracks = Map.of(rated.id(), PocketPlayer.track(packed));
    }
    ProgressPeople.Person person =
        new ProgressPeople.Person(
            o.getString("who"), o.getString("name"), o.getInt("games"), o.getInt("waiting"), rated);
    Set<String> hung = o.optBoolean("hung") ? Set.of(person.id()) : Set.of();
    people(new ProgressPeople(person, o.optString("me"), hung, tracks));
    changed();
  }

  void says(String words) {
    said = words;
    changed();
  }

  @Override
  void look(String id) {
    said = texts.get("loading");
    super.look(id);
    changed();
  }

  @Override
  void status(ProgressFeed.Status now) {
    super.status(now);
    changed();
  }

  @Override
  boolean ready() {
    return true;
  }

  @Override
  void enter() {
    hangs = false;
    play(900);
  }

  @Override
  int heightFor(int width) {
    return measured(width);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    lay(g, width);
  }

  /** Two names have no room beside the lines: the colours are explained above them. */
  @Override
  ProgressChart chart() {
    ProgressChart chart = super.chart();
    List<ProgressChart.Line> lines = new ArrayList<>();
    for (ProgressChart.Line l : chart.lines) {
      lines.add(new ProgressChart.Line(l.spots(), l.colour(), "", l.faint()));
    }
    return chart.lines(lines);
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    // the hills without the trees at their edge, which would stand behind the level
    ProgressStyle.cover(
        g, ProgressStyle.picture("valley"), -0.36 * width, 0, width * 1.7, SCENE, 0, 0.2);
    turnButton(g, PAD, 16, true, true, back);
    if (person == null) {
      double end =
          ProgressStyle.lines(
              g,
              said,
              false,
              ProgressStyle.BODY,
              ProgressStyle.TEXT,
              PAD + 4,
              SCENE + 36,
              w - 8);
      return end + GAP;
    }
    head(g, PAD, w);
    double y = keys(g, PAD, SCENE + GAP, w);
    if (person.rated() == null) {
      return ProgressStyle.lines(
          g,
          texts.get("people.ungradedAbout"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          PAD + 4,
          y + 24,
          w - 8);
    }
    y = plot(g, PAD, y, w) + GAP;
    y = boxes(g, PAD, y, w);
    return games(g, PAD, y, w) + GAP;
  }

  @Override
  void head(Graphics2D g, double x, double w) {
    double left = x + 62;
    double right = x + w;
    if (mine || onWall) {
      plate(g, right - 42);
      right -= 54;
    }
    String under = under();
    ProgressStyle.fitted(
        g,
        person.name(),
        true,
        30,
        ProgressStyle.TEXT,
        left,
        under.isEmpty() ? 48 : 40,
        right - left);
    ProgressStyle.fitted(
        g, under, false, ProgressStyle.BODY, ProgressStyle.TEXT, left, 66, right - left);
    if (person.rated() == null) return;
    double at = x + 4;
    String level = texts.level(person.level());
    at += ProgressStyle.text(g, level, true, 44, ProgressStyle.TEXT, at, SCENE - 18) + 14;
    String doubt = "\u00B1 " + ProgressTexts.one(person.rated().margin());
    ProgressStyle.text(g, doubt, false, 20, ProgressStyle.TEXT, at, SCENE - 18);
  }

  /** Larger than on the desktop, where most names would be cut off at this size. */
  @Override
  void plate(Graphics2D g, double x) {
    double fall = hangs ? StudyMotion.settle(StudyMotion.part(moved, 0, 0.35)) : 1;
    double swing =
        hangs && moved < 1 ? 0.2 * Math.exp(-4.2 * moved) * Math.cos(moved * 19) * (1 - moved) : 0;
    java.awt.geom.AffineTransform old = g.getTransform();
    g.translate(0, -SCENE * (1 - fall));
    g.rotate(swing, x + PLATE / 2.0, NAIL);
    double top = NAIL + ProgressWallPage.HOOK;
    ProgressPlates.paint(
        g,
        person.name(),
        person.id().hashCode(),
        x,
        top,
        PLATE,
        118,
        mine ? ProgressPlates.Kind.MINE : ProgressPlates.Kind.PLAYER);
    if (mine && data != null) {
      ProgressPins.crest(g, data.ledger().title(), true, x + 4, top + 86, PLATE - 8);
    }
    g.setTransform(old);
    if (fall < 1) return;
    g.setColor(ProgressStyle.HONEY);
    g.fill(new java.awt.geom.Ellipse2D.Double(x + PLATE / 2.0 - 3.5, NAIL - 3.5, 7, 7));
  }

  /** The buttons, in as many lines as they need; returns where they end. */
  private double keys(Graphics2D g, double x, double y, double w) {
    if (status.busy()) {
      String stop = texts.get("stop");
      button(g, stop, x, y, true, desk::stop);
      double at = x + buttonWidth(g, stop) + 14;
      ProgressStyle.fitted(
          g,
          status.words(),
          false,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          at,
          y + 28,
          x + w - at);
      return y + BUTTON + 3 + GAP;
    }
    double[] at = {x, y};
    String id = person.id();
    if (person.waiting() > 0) {
      String grade =
          person.waiting() == 1
              ? texts.get("people.gradeOne")
              : texts.format("people.grade", texts.count(person.waiting()));
      key(g, grade, at, x, w, true, () -> desk.gradePlayer(id));
    }
    if (!mine) {
      if (people.hung().contains(id)) {
        key(g, texts.get("people.takeDown"), at, x, w, false, () -> desk.takeDown(id));
      } else if (!onWall && !people.me().isEmpty()) {
        key(g, texts.get("people.hang"), at, x, w, false, () -> desk.hang(person.name()));
      }
      key(g, texts.get("people.me"), at, x, w, false, () -> desk.me(person.name()));
    }
    return at[0] == x && at[1] == y ? y : at[1] + BUTTON + 3 + GAP;
  }

  private void key(
      Graphics2D g, String words, double[] at, double x, double w, boolean main, Runnable press) {
    double bw = buttonWidth(g, words);
    if (at[0] > x && at[0] + bw > x + w) {
      at[0] = x;
      at[1] += BUTTON + 12;
    }
    button(g, words, at[0], at[1], main, press);
    at[0] += bw + 10;
  }

  private double plot(Graphics2D g, double x, double y, double w) {
    double in = w - 2 * SIDE;
    String about =
        won + lost > 0
            ? texts.format("people.between", person.name(), won, lost)
            : texts.get("graph.level.about");
    boolean both = data != null && !mine;
    double top = 0;
    for (Graphics2D on : new Graphics2D[] {Graphics2D.blind(0, 0, 1, 1), g}) {
      if (on == g) ProgressStyle.card(g, x, y, w, top + PLOT + 12 - y, ProgressStyle.CARD);
      int size = ProgressStyle.HEAD - 2;
      top = ProgressStyle.lines(on, about, true, size, ProgressStyle.TEXT, x + SIDE, y + 36, in);
      if (both) {
        double at = colour(on, ProgressStyle.UP, texts.get("you"), x + SIDE, top, in);
        colour(on, ProgressStyle.BLUE, person.name(), at, top, x + w - SIDE - at);
        top += 20;
      }
      top += 24;
      spread(on, ranges(), range, x + SIDE, top, in, this::choose);
      top += 24;
    }
    if (chart.empty()) {
      ProgressStyle.lines(
          g,
          texts.get("chart.nothing"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + SIDE,
          top + 30,
          in);
      return top + PLOT + 12;
    }
    graph(x, top, w, PLOT);
    int game = chart.paint(g, x + 2, top, w - 8, PLOT, hangs ? 1 : moved, mouse);
    double end = top + PLOT + 12;
    if (game < 0) return end;
    String words = "Open this game";
    button(
        g,
        words,
        x + (w - buttonWidth(g, words)) / 2,
        end + 12,
        false,
        () -> host.openGame(game));
    return end + 12 + BUTTON + 4;
  }

  private double colour(Graphics2D g, Color c, String words, double x, double y, double room) {
    g.setColor(c);
    g.fill(new RoundRectangle2D.Double(x, y - 12, 13, 13, 5, 5));
    double tw =
        ProgressStyle.fitted(
            g, words, false, ProgressStyle.SMALL, ProgressStyle.TEXT, x + 19, y, room - 19);
    return x + 19 + tw + 18;
  }

  private void choose(int i) {
    range = i;
    mouse = null;
    chart = chart();
    hangs = false;
    changed();
    play(700);
  }

  private double boxes(Graphics2D g, double x, double y, double w) {
    PlayerRatings.Player p = person.rated();
    double each = (w - 12) / 2;
    int n = 0;
    if (!few()) {
      box(g, "people.range", texts.range(p.low(), p.high()), 0, n++, x, y, each);
      if (!Double.isNaN(p.earlier())) {
        double by = p.strength() - p.earlier();
        String then = texts.level(p.earlier());
        box(g, "people.earlier", then, Math.abs(by) >= MOVED ? by : 0, n++, x, y, each);
      }
    }
    String first = Math.round(100 * p.firstChoice()) + "%";
    box(g, "people.firstChoice", first, 0, n++, x, y, each);
    box(g, "people.record", p.wins() + " \u2013 " + p.losses(), 0, n++, x, y, each);
    return y + (n + 1) / 2 * (BOX + 12) + 2;
  }

  private void box(
      Graphics2D g, String key, String value, double by, int n, double x, double y, double w) {
    double bx = x + n % 2 * (w + 12);
    double top = y + n / 2 * (BOX + 12);
    double in = w - 26;
    ProgressStyle.card(g, bx, top, w, BOX, ProgressStyle.CARD);
    ProgressStyle.fitted(
        g, texts.get(key), true, ProgressStyle.BODY, ProgressStyle.MUTED, bx + 14, top + 30, in);
    double vw =
        ProgressStyle.fitted(
            g, value, true, 22, ProgressStyle.TEXT, bx + 14, top + 62, by == 0 ? in : in - 48);
    if (by == 0) return;
    Color c = by > 0 ? ProgressStyle.UP : ProgressStyle.DOWN;
    double ax = bx + 14 + vw + 16;
    ProgressArt.arrow(g, ax, top + 55, by > 0, c);
    String moved = ProgressTexts.one(Math.abs(by));
    ProgressStyle.text(g, moved, true, ProgressStyle.BODY, c, ax + 12, top + 62);
  }

  /** The games, the newest first, two lines each. */
  private double games(Graphics2D g, double x, double y, double w) {
    double tall = 56 + games.size() * LINE + 8.0;
    ProgressStyle.card(g, x, y, w, tall, ProgressStyle.CARD);
    String head = texts.games(games.size());
    ProgressStyle.text(
        g, head, true, ProgressStyle.HEAD - 2, ProgressStyle.TEXT, x + SIDE, y + 38);
    ProgressStyle.right(
        g,
        texts.get("playedAt"),
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        x + w - SIDE,
        y + 38);
    double top = y + 56;
    Rectangle seen = g.getClipBounds();
    for (int i = 0; i < games.size(); i++) {
      double at = top + i * LINE;
      if (seen == null || seen.intersects(x, at, w, LINE)) line(g, games.get(i), i, x, at, w);
    }
    return y + tall;
  }

  private void line(
      Graphics2D g, PlayerRatings.Performance p, int i, double x, double y, double w) {
    double right = x + w - SIDE;
    if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.2f));
      g.draw(new Line2D.Double(x + SIDE, y, right, y));
    }
    int body = ProgressStyle.BODY;
    ProgressStyle.stone(g, x + SIDE + 10, y + 24, 9, p.black());
    String level = texts.level(p.shown());
    ProgressStyle.right(g, level, true, body, ProgressStyle.TEXT, right, y + 30);
    double left = x + SIDE + 28;
    double room = right - ProgressStyle.width(g, level, true, body) - 14 - left;
    ProgressStyle.fitted(g, p.opponent(), true, body, ProgressStyle.TEXT, left, y + 30, room);
    if (p.outcome() != 0) {
      Color c = p.outcome() > 0 ? ProgressStyle.UP : ProgressStyle.DOWN;
      String how = texts.get(p.outcome() > 0 ? "legend.won" : "legend.lost");
      ProgressStyle.right(g, how, true, body, c, right, y + 55);
    }
    List<String> under = new ArrayList<>();
    under.add(p.game().date());
    if (p.aiLike()) under.add(texts.get("people.aiLike"));
    if (p.game().partial()) under.add(texts.get("people.partial"));
    ProgressStyle.fitted(
        g,
        String.join(", ", under),
        false,
        body,
        ProgressStyle.MUTED,
        left,
        y + 55,
        right - 60 - left);
    int id = p.game().id();
    zone(x, y, w, LINE, () -> host.openGame(id));
  }
}
