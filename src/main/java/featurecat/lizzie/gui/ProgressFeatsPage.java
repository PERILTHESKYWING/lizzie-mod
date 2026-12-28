package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Feat;
import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The achievements, enamel pins on white paper, each with its three stars and how far the next one
 * is. The one that is looked at stays large at the top with its whole way. New ones are pinned on
 * before the player's eyes.
 */
final class ProgressFeatsPage extends ProgressPage {
  private static final int STAMP_MILLIS = 620;

  /** The time to look at the page before the first one comes. */
  private static final int FIRST = 350;

  /** The most that are pinned on one after another. */
  private static final int MOST = 6;

  /** The painting with the achievement that is looked at; it stays while the others roll by. */
  static final int HERO = 226;

  private static final int LARGE = 164;
  private static final int LARGE_TOP = 31;
  private static final int GAP = 14;
  private static final int INSIDE = 24;
  private static final int IN_ROW = 7;
  private static final int PIN = 92;
  private static final int HEADING = 44;
  private static final int ROW = 186;

  /** The rows of the card: a heading, and the groups that share it. */
  private static final List<List<Feat.Group>> SECTIONS =
      List.of(
          List.of(Feat.Group.TRAINING),
          List.of(Feat.Group.GAMES),
          List.of(Feat.Group.LEVEL, Feat.Group.HIDDEN),
          List.of(Feat.Group.HABIT));

  private static final Color STAR = new Color(0xF4, 0xC2, 0x3E);
  private static final Color STAR_EDGE = new Color(0xB6, 0x7F, 0x14);

  private List<Feat> stamping = List.of();
  private Feat chosen;
  private int knocked;

  ProgressFeatsPage(Host host) {
    super(host);
  }

  static String name(ProgressTexts texts, Feat feat) {
    return texts.of(feat.key());
  }

  /** What an achievement counts. */
  static String how(ProgressTexts texts, Feat feat) {
    return texts.of(feat.key() + ".how");
  }

  private static String steps(Ledger ledger) {
    StringBuilder all = new StringBuilder("-");
    for (Ledger.Tally t : ledger.tallies().values()) {
      if (t.earned()) {
        all.append(',').append(t.feat().name()).append('=').append(t.steps().size());
      }
    }
    return all.toString();
  }

  private static Map<String, Integer> read(String steps) {
    Map<String, Integer> all = new HashMap<>();
    for (String part : steps.split(",")) {
      int at = part.indexOf('=');
      if (at > 0) all.put(part.substring(0, at), Integer.parseInt(part.substring(at + 1)));
    }
    return all;
  }

  /** New steps wait here until the page is looked at. */
  @Override
  void show(Progress progress) {
    super.show(progress);
    String known = host.seen().text("feats");
    if (known.isEmpty()) {
      known = steps(progress.ledger());
      host.seen().put("feats", known);
    }
    Map<String, Integer> then = read(known);
    List<Feat> fresh = new ArrayList<>();
    for (Ledger.Tally t : progress.ledger().tallies().values()) {
      if (t.steps().size() > then.getOrDefault(t.feat().name(), 0)) fresh.add(t.feat());
    }
    if (fresh.isEmpty() && moved < 1) return; // those that are coming down go on
    stamping = fresh.size() > MOST ? fresh.subList(fresh.size() - MOST, fresh.size()) : fresh;
    if (isShowing() && !stamping.isEmpty()) enter();
  }

  /** Achievements waiting to be pinned on. */
  int news() {
    return stamping.size();
  }

  @Override
  void enter() {
    if (data == null) return;
    host.seen().put("feats", steps(data.ledger()));
    knocked = 0;
    if (!stamping.isEmpty()) {
      chosen = null;
      play(length());
    } else {
      play(600);
    }
  }

  private int length() {
    return Math.max(1, FIRST + STAMP_MILLIS * stamping.size());
  }

  @Override
  void moving(double t) {
    if (stamping.isEmpty()) return;
    double millis = t * length() - FIRST;
    int down = (int) Math.floor((millis - STAMP_MILLIS * 0.45) / STAMP_MILLIS) + 1;
    if (down > knocked && knocked < stamping.size()) {
      knocked = down;
      host.knock();
      int at = Math.min(stamping.size(), down) - 1;
      reveal(stamping.get(at));
    }
    if (t >= 1) stamping = List.of();
  }

  /** Rolls the page to a pin that comes down below it. */
  private void reveal(Feat feat) {
    Rectangle2D at = spot(feat, getWidth());
    Rectangle seen = getVisibleRect();
    if (at.getMaxY() > seen.getMaxY() || at.getY() < seen.y + HERO) {
      scrollRectToVisible(
          new Rectangle(
              0, (int) at.getY() - HERO - 30, getWidth(), (int) at.getHeight() + HERO + 60));
    }
  }

  @Override
  void leave() {
    super.leave();
    stamping = List.of();
  }

  /** How far a pin has come: below 0 before, 0 to 1 while it comes down, above after. */
  private double stamped(Feat feat) {
    int at = stamping.indexOf(feat);
    if (at < 0 || moved >= 1) return 2;
    double millis = moved * length() - FIRST;
    return (millis - at * STAMP_MILLIS) / (STAMP_MILLIS * 0.45);
  }

  private static List<Feat> in(List<Feat.Group> groups) {
    List<Feat> all = new ArrayList<>();
    for (Feat.Group group : groups) {
      for (Feat f : Feat.values()) if (f.group == group) all.add(f);
    }
    return all;
  }

  private static int rows(List<Feat.Group> section) {
    return (in(section).size() + IN_ROW - 1) / IN_ROW;
  }

  private static double card() {
    double tall = 24;
    for (List<Feat.Group> s : SECTIONS) tall += HEADING + rows(s) * ROW;
    return tall;
  }

  private static double each(int width) {
    return (width - 2.0 * ProgressStyle.PAD - 2 * INSIDE) / IN_ROW;
  }

  /** Where a pin with its name lies on the page. */
  private static Rectangle2D spot(Feat feat, int width) {
    double y = HERO + GAP + 12;
    double each = each(width);
    for (List<Feat.Group> s : SECTIONS) {
      int at = in(s).indexOf(feat);
      if (at < 0) {
        y += HEADING + rows(s) * ROW;
        continue;
      }
      double x = ProgressStyle.PAD + INSIDE + at % IN_ROW * each;
      return new Rectangle2D.Double(x, y + HEADING + at / IN_ROW * (double) ROW, each, ROW);
    }
    throw new IllegalStateException(feat.name());
  }

  @Override
  int heightFor(int width) {
    return (int) (HERO + GAP + card() + GAP + 8);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    ProgressStyle.card(g, pad, HERO + GAP, wide, card(), ProgressStyle.CARD);
    double hero = getVisibleRect().y;
    double y = HERO + GAP + 12;
    for (List<Feat.Group> s : SECTIONS) {
      String heading = texts.get("feats." + s.get(0).name().toLowerCase(Locale.ROOT));
      ProgressStyle.text(
          g, heading, true, ProgressStyle.HEAD, ProgressStyle.TEXT, pad + INSIDE, y + 30);
      y += HEADING + rows(s) * ROW;
    }
    String sum = texts.format("feats.count", data.ledger().badges(), data.ledger().stars());
    ProgressStyle.right(
        g,
        sum,
        true,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        pad + wide - INSIDE,
        HERO + GAP + 12 + 30);
    Feat pointed = null;
    for (Feat f : Feat.values()) {
      Rectangle2D at = spot(f, width);
      boolean over =
          moved >= 1
              && mouse != null
              && mouse.y > hero + HERO
              && over(at.getX(), at.getY(), at.getWidth(), at.getHeight() - 6);
      if (over) pointed = f;
      pin(g, f, over, at);
      zone(
          new Rectangle2D.Double(at.getX(), at.getY(), at.getWidth(), at.getHeight() - 6),
          () -> {
            chosen = f;
            repaint();
          },
          null);
    }
    large(g, shown(pointed), hero, width);
  }

  /** The one everything is said about: under the mouse, just coming, chosen, or the newest. */
  private Feat shown(Feat pointed) {
    if (pointed != null) return pointed;
    if (moved < 1 && !stamping.isEmpty()) {
      return stamping.get(Math.max(0, Math.min(stamping.size() - 1, knocked - 1)));
    }
    if (chosen != null) return chosen;
    Ledger.News latest = data.ledger().latest();
    return latest != null ? latest.feat() : data.ledger().closest(1).get(0).feat();
  }

  /** Whether an achievement is still a secret. */
  private boolean secret(Feat f) {
    return f.hidden() && !data.ledger().tally(f).earned();
  }

  private void pin(Graphics2D g, Feat f, boolean over, Rectangle2D at) {
    Ledger.Tally tally = data.ledger().tally(f);
    double cx = at.getCenterX();
    double top = at.getY() + 6;
    double cy = top + PIN / 2.0;
    double pin = Math.min(PIN, at.getWidth() - 20);
    boolean earned = tally.earned();
    double t = earned ? stamped(f) : 2;
    if (over) {
      g.setColor(ProgressStyle.RAISED);
      g.fill(
          new java.awt.geom.RoundRectangle2D.Double(
              at.getX() + 2, at.getY() - 4, at.getWidth() - 4, ROW - 6, 22, 22));
    }
    if (secret(f)) {
      secret(g, cx, cy, pin);
    } else {
      // the first step of one that is just coming was not there before
      boolean before = earned && (t >= 0 || tally.steps().size() > 1);
      way(g, tally, cx, cy, pin / 2 + 5);
      paintPin(g, f, before, t, over, cx - pin / 2, cy - pin / 2, pin);
      ProgressArt.stars(
          g, t < 0 ? Math.max(0, tally.stars() - 1) : tally.stars(), cx, top + PIN + 17, 7.5);
    }
    String name = secret(f) ? texts.get("feat.secret") : name(texts, f);
    List<String> lines =
        ProgressStyle.wrap(
            name,
            part -> ProgressStyle.width(g, part, earned, ProgressStyle.SMALL),
            at.getWidth() - 8);
    for (int i = 0; i < Math.min(2, lines.size()); i++) {
      ProgressStyle.centred(
          g,
          lines.get(i),
          earned,
          ProgressStyle.SMALL,
          earned || over ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          cx,
          top + PIN + (secret(f) ? 24 : 44) + i * 19);
    }
    if (secret(f) || tally.next() == Feat.STEPS) return;
    String left = texts.count(tally.have()) + " / " + texts.count(tally.need());
    if (ProgressStyle.width(g, left, false, ProgressStyle.SMALL) > at.getWidth() - 8) return;
    ProgressStyle.centred(
        g,
        left,
        false,
        ProgressStyle.SMALL,
        ProgressStyle.MUTED,
        cx,
        top + PIN + 44 + Math.min(2, lines.size()) * 19);
  }

  /** How much of the next step is there, around the pin. */
  private void way(Graphics2D g, Ledger.Tally tally, double cx, double cy, double r) {
    g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(ProgressStyle.TRACK);
    g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    double share = tally.share() * (stamping.isEmpty() ? StudyMotion.settle(moved) : 1);
    if (share <= 0) return;
    g.setColor(tally.next() == Feat.STEPS ? ProgressStyle.GOLD : ProgressStyle.JADE);
    g.draw(new Arc2D.Double(cx - r, cy - r, 2 * r, 2 * r, 90, -360 * share, Arc2D.OPEN));
  }

  static void secret(Graphics2D g, double cx, double cy, double size) {
    double r = size / 2 - 2;
    g.setColor(ProgressStyle.TRACK);
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setColor(ProgressStyle.LIP);
    g.setStroke(new BasicStroke(3f));
    g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    ProgressStyle.centred(
        g, "?", true, (int) (size * 0.5), ProgressStyle.MUTED, cx, cy + size * 0.17);
  }

  private void paintPin(
      Graphics2D g,
      Feat f,
      boolean before,
      double t,
      boolean over,
      double x,
      double y,
      double pin) {
    boolean earned = data.ledger().tally(f).earned();
    if (!earned || t < 1) ProgressPins.badge(g, f, before && t < 1 && earned, x, y, pin);
    if (!earned || t < 0) return;
    double grown = pin;
    double shown = 1;
    if (t < 1) {
      // it comes down from above the page
      grown = pin * (1 + 1.1 * (1 - t * t));
      shown = Math.min(1, t * 3);
    } else if (t < 1.6) {
      // and springs back once from the paper
      double u = (t - 1) / 0.6;
      grown = pin * (1 - 0.09 * Math.sin(Math.PI * u) * (1 - u));
    }
    double off = (grown - pin) / 2;
    ProgressPins.badge(g, f, x - off, y - off - (over ? 3 : 0), grown, pin, shown);
  }

  // ---- the one that is looked at

  private void large(Graphics2D g, Feat f, double hero, int width) {
    double pad = ProgressStyle.PAD;
    ProgressStyle.cover(g, ProgressStyle.picture("cranes"), 0, hero, width, HERO, 0.2, 0.15);
    g.setColor(StudyUi.alpha(ProgressStyle.BRUSH, 0.10));
    if (hero > 0) g.fill(new Rectangle2D.Double(0, hero + HERO, width, 3));
    Ledger.Tally tally = data.ledger().tally(f);
    boolean secret = secret(f);
    double from = pad + LARGE / 2.0;
    double top = hero + 20;
    double tall = HERO - 40;
    ProgressStyle.card(g, from, top, width - pad - from, tall, ProgressStyle.CARD);
    if (secret) {
      secret(g, pad + LARGE / 2.0, hero + LARGE_TOP + LARGE / 2.0, LARGE);
    } else {
      ProgressPins.badge(g, f, tally.earned(), pad, hero + LARGE_TOP, LARGE);
    }
    double x = pad + LARGE + 22;
    double end = width - pad - 26;
    String have = texts.count(tally.have());
    double hw = ProgressStyle.width(g, have, true, 40);
    if (!secret) {
      ProgressStyle.text(g, have, true, 40, ProgressStyle.TEXT, end - hw, top + 50);
    }
    double room = end - x - (secret ? 0 : hw + 20);
    ProgressStyle.fitted(
        g,
        secret ? texts.get("feat.secret") : name(texts, f),
        true,
        32,
        ProgressStyle.TEXT,
        x,
        top + 46,
        room);
    ProgressStyle.lines(
        g,
        secret ? texts.get("feat.secret.how") : how(texts, f),
        false,
        ProgressStyle.BODY + 1,
        ProgressStyle.TEXT,
        x,
        top + 76,
        secret ? room : room);
    if (!secret) track(g, tally, x, top + 116, end - x);
    // nothing under the painting answers the mouse
    zone(new Rectangle2D.Double(0, hero, width, HERO), null, null);
  }

  /** The whole way of an achievement: four steps, when they were reached or what they bring. */
  private void track(Graphics2D g, Ledger.Tally tally, double x, double y, double w) {
    int n = Feat.STEPS;
    double each = w / n;
    double r = 11;
    double line = y;
    double first = x;
    g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.setColor(ProgressStyle.TRACK);
    double last = first + n * each - r;
    g.draw(new Line2D.Double(first + 3, line, last, line));
    double at = first + 3;
    int next = tally.next();
    if (next == n) {
      at = last;
    } else {
      int below = next == 0 ? 0 : tally.feat().need(next - 1);
      double share = (tally.have() - below) / (double) (tally.feat().need(next) - below);
      at += (next + Math.max(0, Math.min(1, share))) * (last - first - 3) / n;
    }
    if (tally.have() > 0) {
      g.setColor(next == n ? ProgressStyle.GOLD : ProgressStyle.JADE);
      g.draw(new Line2D.Double(first + 3, line, at, line));
    }
    for (int i = 0; i < n; i++) {
      double cx = first + 3 + (i + 1) * (last - first - 3) / n;
      boolean reached = i < next;
      step(g, i, reached, cx, line, r);
      String need = texts.count(tally.feat().need(i));
      ProgressStyle.right(g, need, true, ProgressStyle.BODY, ProgressStyle.TEXT, cx + r, line + 34);
      String under =
          reached
              ? day(g, tally.steps().get(i).day(), (last - first - 3) / n - 14)
              : texts.format("bonus", texts.count(tally.feat().bonus(i)));
      ProgressStyle.right(
          g,
          under,
          false,
          ProgressStyle.SMALL,
          reached ? ProgressStyle.HONEY : ProgressStyle.MUTED,
          cx + r,
          line + 55);
    }
  }

  private String day(Graphics2D g, LocalDate day, double room) {
    String whole = texts.dayAndYear(day);
    boolean fits = ProgressStyle.width(g, whole, false, ProgressStyle.SMALL) <= room;
    return fits ? whole : texts.day(day);
  }

  /** A step on the way: a plain disc for the badge, a star for the others. */
  private static void step(Graphics2D g, int i, boolean reached, double cx, double cy, double r) {
    if (i == 0) {
      g.setColor(reached ? STAR_EDGE : new Color(0xD3, 0xCA, 0xB2));
      g.fill(new Ellipse2D.Double(cx - r + 1, cy - r + 1, 2 * r - 2, 2 * r - 2));
      double in = r - 3.4;
      g.setColor(reached ? STAR : ProgressStyle.CARD);
      g.fill(new Ellipse2D.Double(cx - in, cy - in, 2 * in, 2 * in));
      return;
    }
    g.setColor(reached ? STAR_EDGE : new Color(0xD3, 0xCA, 0xB2));
    g.fill(ProgressArt.star(cx, cy, r + 4));
    g.setColor(reached ? STAR : ProgressStyle.CARD);
    g.fill(ProgressArt.star(cx, cy, r + 0.6));
  }
}
