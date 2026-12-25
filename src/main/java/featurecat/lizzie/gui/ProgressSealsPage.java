package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.NextSeals;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Seal;
import featurecat.lizzie.progress.SealBook;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * The badges, enamel pins on white paper: the newest one large, or the one the mouse is on. New
 * ones are pinned on before the player's eyes.
 */
final class ProgressSealsPage extends ProgressPage {
  private static final int STAMP_MILLIS = 620;

  /** The time to look at the page before the first one comes. */
  private static final int FIRST = 350;

  /** The painting with the badge that is shown large. */
  static final int HERO = 160;

  private static final int LARGE = 128;
  private static final int LARGE_TOP = 14;
  private static final int GAP = 14;

  /** Room between the edge of the card and the first badge. */
  private static final int INSIDE = 24;

  /** A row of badges: its heading, the pins and two lines for their names. */
  private static final int HEADING = 40;

  private static final int NAMES = 50;

  private static final int GOALS = 118;

  /** The least room between two names. */
  private static final double APART = 8;

  /** Badges to come that are shown. */
  private static final int NEXT = 3;

  private List<Seal> stamping = List.of();
  private int knocked;

  ProgressSealsPage(Host host) {
    super(host);
  }

  /** What a seal is called: its own name, or the grade for the dan seals. */
  static String name(ProgressTexts texts, Seal seal) {
    return seal.dan() > 0 ? texts.grade(seal.dan()) : texts.of(seal.key());
  }

  /** How a seal is earned. */
  static String how(ProgressTexts texts, Seal seal) {
    return seal.dan() > 0
        ? texts.format("seal.dan.how", texts.grade(seal.dan()))
        : texts.of(seal.key() + ".how");
  }

  /** New stamps wait here until the page is looked at. */
  @Override
  void show(Progress progress) {
    super.show(progress);
    List<Seal> fresh = new ArrayList<>(stamping);
    String known = host.seen().text("seals");
    // everything at once is history, not news
    if (!known.isEmpty()) {
      List<String> seen = List.of(known.split(","));
      fresh.clear();
      for (Seal s : progress.stamps().keySet()) if (!seen.contains(s.name())) fresh.add(s);
    }
    stamping = fresh.size() > 6 ? fresh.subList(fresh.size() - 6, fresh.size()) : fresh;
    if (!isShowing() || stamping.isEmpty()) return;
    enter();
  }

  boolean hasNews() {
    return !stamping.isEmpty();
  }

  @Override
  void enter() {
    if (data == null) return;
    StringBuilder all = new StringBuilder();
    for (Seal s : data.stamps().keySet()) all.append(all.isEmpty() ? "" : ",").append(s.name());
    host.seen().put("seals", all.isEmpty() ? "-" : all.toString());
    knocked = 0;
    if (!stamping.isEmpty()) play(length());
    else moved = 1;
  }

  private int length() {
    return Math.max(1, FIRST + STAMP_MILLIS * stamping.size());
  }

  @Override
  void moving(double t) {
    double millis = t * length() - FIRST;
    int down = (int) Math.floor((millis - STAMP_MILLIS * 0.45) / STAMP_MILLIS) + 1;
    if (down > knocked && knocked < stamping.size()) {
      knocked = down;
      host.knock();
    }
    if (t >= 1) stamping = List.of();
  }

  @Override
  void leave() {
    super.leave();
    stamping = List.of();
  }

  /** How far a badge has come: below 0 before, 0 to 1 while it comes down, above after. */
  private double stamped(Seal seal) {
    int at = stamping.indexOf(seal);
    if (at < 0 || moved >= 1) return 2;
    double millis = moved * length() - FIRST;
    return (millis - at * STAMP_MILLIS) / (STAMP_MILLIS * 0.45);
  }

  /** The size of a pin in the rows. */
  private static double size(int width) {
    double room = width - 2.0 * ProgressStyle.PAD - 2 * INSIDE;
    return Math.min(92, (room - 14 * 8) / 9);
  }

  /** The card with all the badges. */
  private static double card(int width) {
    return 3 * (HEADING + size(width) + NAMES) + 26;
  }

  @Override
  int heightFor(int width) {
    return (int) (HERO + GAP + GOALS + GAP + card(width) + GAP + 8);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    ProgressStyle.cover(g, ProgressStyle.picture("cranes"), 0, 0, width, HERO, 0.2, 0.15);
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    List<NextSeals.Goal> goals = goals();
    double top = HERO + GAP + (goals.isEmpty() ? 0 : GOALS + GAP);
    ProgressStyle.card(g, pad, top, wide, card(width), ProgressStyle.CARD);
    double left = pad + INSIDE;
    double room = wide - 2 * INSIDE;
    ProgressStyle.right(
        g,
        texts.format("seals.count", data.stamps().size(), Seal.values().length),
        true,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        left + room,
        top + 36);
    double y = top + 10;
    Seal pointed = null;
    double size = size(width);
    double gap = (room - 9 * size) / 8;
    for (Seal.Kind kind : Seal.Kind.values()) {
      ProgressStyle.text(
          g,
          texts.get("seals." + kind.name().toLowerCase(java.util.Locale.ROOT)),
          true,
          ProgressStyle.HEAD - 2,
          ProgressStyle.TEXT,
          left,
          y + 26);
      y += HEADING;
      double step = step(g, kind, size + gap, room + gap);
      double x = left + (step - size - gap) / 2;
      for (Seal s : Seal.values()) {
        if (s.kind != kind) continue;
        boolean over = moved >= 1 && over(x - 6, y - 6, size + 12, size + NAMES);
        if (over) pointed = s;
        SealBook.Stamp stamp = data.stamps().get(s);
        paintBadge(g, s, stamp != null, over, x, y, size);
        List<String> name = lines(g, s, step);
        for (int i = 0; i < name.size(); i++) {
          ProgressStyle.centred(
              g,
              name.get(i),
              stamp != null,
              ProgressStyle.SMALL,
              stamp != null || over ? ProgressStyle.TEXT : ProgressStyle.MUTED,
              x + size / 2,
              y + size + 21 + i * 19);
        }
        if (moved >= 1 && stamp != null && has(stamp.gameId())) {
          zone(x - 6, y - 6, size + 12, size + NAMES, () -> host.openGame(stamp.gameId()));
        }
        x += step;
      }
      y += size + NAMES;
    }
    large(g, pointed, pad, width);
    next(g, goals, pad, HERO + GAP, wide);
  }

  /** The badge everything is said about: under the mouse, just coming, or the newest one. */
  private Seal shown(Seal pointed) {
    if (pointed != null) return pointed;
    if (moved < 1 && !stamping.isEmpty()) {
      return stamping.get(Math.max(0, Math.min(stamping.size() - 1, knocked - 1)));
    }
    Seal newest = null;
    java.time.LocalDate day = null;
    for (SealBook.Stamp s : data.stamps().values()) {
      if (newest == null || s.day() != null && (day == null || !s.day().isBefore(day))) {
        newest = s.seal();
        day = s.day();
      }
    }
    return newest;
  }

  private void large(Graphics2D g, Seal pointed, double pad, int width) {
    Seal s = shown(pointed);
    SealBook.Stamp stamp = s == null ? null : data.stamps().get(s);
    String name = s == null ? texts.get("seal.none") : name(texts, s);
    String day = "";
    if (stamp != null) {
      day = texts.dayAndYear(stamp.day());
      for (MyGame m : data.games()) {
        if (m.id() == stamp.gameId()) day = texts.format("seal.game", day, m.opponent());
      }
    }
    // the words on a slip of paper that is stuck to the hills with the badge
    double x = pad + LARGE + 18;
    double most = width - pad - x - 24;
    List<String> how =
        s == null
            ? List.of()
            : ProgressStyle.wrap(
                how(texts, s),
                part -> ProgressStyle.width(g, part, false, ProgressStyle.BODY + 2),
                most);
    double room = ProgressStyle.width(g, name, true, 34);
    for (String line : how) {
      room = Math.max(room, ProgressStyle.width(g, line, false, ProgressStyle.BODY + 2));
    }
    room = Math.max(room, ProgressStyle.width(g, day, true, ProgressStyle.BODY));
    room = Math.min(most, room + 4);
    double tall = 66 + 27 * how.size() + (day.isEmpty() ? 0 : 28);
    double top = LARGE_TOP + LARGE / 2.0 - tall / 2;
    double from = pad + LARGE / 2.0;
    ProgressStyle.card(g, from, top, x + room + 24 - from, tall, ProgressStyle.CARD);
    ProgressPins.badge(
        g, s == null ? Seal.WINS_3 : s, stamp != null && stamped(s) >= 0, pad, LARGE_TOP, LARGE);
    double y = top + 44;
    ProgressStyle.fitted(g, name, true, 34, ProgressStyle.TEXT, x, y, room);
    y += 31;
    for (String line : how) {
      ProgressStyle.text(g, line, false, ProgressStyle.BODY + 2, ProgressStyle.TEXT, x, y);
      y += 27;
    }
    if (day.isEmpty()) return;
    ProgressStyle.fitted(g, day, true, ProgressStyle.BODY, ProgressStyle.HONEY, x, y + 2, room);
  }

  /**
   * How far apart the badges of a row stand: as in the row above, or as far as the card is wide
   * when a name needs it.
   */
  private double step(Graphics2D g, Seal.Kind kind, double usual, double room) {
    int seals = 0;
    double longest = 0;
    for (Seal s : Seal.values()) {
      if (s.kind != kind) continue;
      seals++;
      String name = name(texts, s);
      longest = Math.max(longest, ProgressStyle.width(g, name, true, ProgressStyle.SMALL));
    }
    return Math.max(usual, Math.min(longest + APART, room / seals));
  }

  /** A badge's name, on two lines when the next one is too near. */
  private List<String> lines(Graphics2D g, Seal s, double step) {
    String name = name(texts, s);
    // one long Latin word stays whole, its neighbours leave it the room; other scripts can break
    double word = 0;
    if (name.chars().allMatch(c -> c < 0x370)) {
      for (String part : name.split(" ")) {
        word = Math.max(word, ProgressStyle.width(g, part, true, ProgressStyle.SMALL));
      }
    }
    return ProgressStyle.wrap(
        name,
        part -> ProgressStyle.width(g, part, true, ProgressStyle.SMALL),
        Math.max(step - APART, Math.min(word, step + 6)));
  }

  private boolean has(int gameId) {
    return gameId >= 0 && data.games().stream().anyMatch(m -> m.id() == gameId);
  }

  private void paintBadge(
      Graphics2D g, Seal s, boolean earned, boolean over, double x, double y, double size) {
    double t = earned ? stamped(s) : 2;
    if (!earned || t < 1) ProgressPins.badge(g, s, false, x, y, size);
    if (!earned || t < 0) return;
    double grown = size;
    double shown = 1;
    if (t < 1) {
      // it comes down from above the page
      grown = size * (1 + 1.1 * (1 - t * t));
      shown = Math.min(1, t * 3);
    } else if (t < 1.6) {
      // and springs back once from the paper
      double u = (t - 1) / 0.6;
      grown = size * (1 - 0.09 * Math.sin(Math.PI * u) * (1 - u));
    }
    double lift = over ? 5 : 0;
    double off = (grown - size) / 2;
    ProgressPins.badge(g, s, x - off, y - off - lift, grown, size, shown);
  }

  private List<NextSeals.Goal> goals() {
    return NextSeals.of(
        data.stamps().keySet(),
        data.ranked() ? data.level() : Double.NaN,
        data.track().points().get(0).hindsight(),
        data.games(),
        data.streak().days(),
        NEXT);
  }

  /** The badges that are nearest, and how much of each is there already. */
  private void next(Graphics2D g, List<NextSeals.Goal> goals, double x, double y, double room) {
    if (goals.isEmpty()) return;
    ProgressStyle.card(g, x, y, room, GOALS, ProgressStyle.CARD);
    ProgressStyle.text(
        g,
        texts.get("seals.next"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + INSIDE,
        y + 30);
    double each = (room - 2 * INSIDE - 20 * (NEXT - 1)) / NEXT;
    double r = 33;
    double at = x + INSIDE;
    for (NextSeals.Goal goal : goals) {
      double cy = y + 77;
      ProgressArt.ring(g, at + r + 4, cy, r, goal.share());
      double size = 2 * r - 14;
      ProgressPins.badge(g, goal.seal(), false, at + 4 + 7, cy - size / 2, size);
      double tx = at + 2 * r + 24;
      double wide = each - 2 * r - 24;
      ProgressStyle.fitted(
          g,
          name(texts, goal.seal()),
          true,
          ProgressStyle.BODY + 2,
          ProgressStyle.TEXT,
          tx,
          cy - 3,
          wide);
      String left =
          goal.seal().dan() > 0
              ? texts.format(
                  "seals.more", ProgressTexts.one(Math.max(0.1, goal.seal().dan() - data.level())))
              : texts.format(
                  "of", Integer.toString((int) goal.have()), Integer.toString((int) goal.need()));
      ProgressStyle.fitted(
          g, left, false, ProgressStyle.BODY, ProgressStyle.MUTED, tx, cy + 23, wide);
      Seal seal = goal.seal();
      zone(
          new RoundRectangle2D.Double(at, cy - r - 4, each, 2 * r + 8, 8, 8),
          null,
          how(texts, seal));
      at += each + 20;
    }
  }
}
