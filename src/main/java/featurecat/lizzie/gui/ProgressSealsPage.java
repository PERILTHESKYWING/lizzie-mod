package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.NextSeals;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Seal;
import featurecat.lizzie.progress.SealBook;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/** The seals on one sheet of old paper. New ones are stamped before the player's eyes. */
final class ProgressSealsPage extends ProgressPage {
  private static final int STAMP_MILLIS = 620;
  private static final int UNROLL_MILLIS = 900;

  private List<Seal> stamping = List.of();

  /** Where the paper hangs, and how long it is. */
  private static final double TOP = 80;

  private static final double TALL = 466;

  /** The least room between two names. */
  private static final double APART = 8;

  /** Seals to come that are shown. */
  private static final int NEXT = 3;

  private int knocked;
  private int unroll = UNROLL_MILLIS;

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
    // the scroll lies open already
    unroll = 0;
    play(length());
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
    unroll = UNROLL_MILLIS;
    play(length());
  }

  private int length() {
    return Math.max(1, unroll + STAMP_MILLIS * stamping.size());
  }

  /** How far the scroll is open. */
  private double unrolled() {
    if (moved >= 1 || unroll == 0) return 1;
    double t = StudyMotion.part(moved * length(), 0, unroll - 100);
    return t * t * (3 - 2 * t);
  }

  @Override
  void moving(double t) {
    double millis = t * length() - unroll;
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

  /** How far a seal's stamping is: below 0 before, 0 to 1 while it comes down, above after. */
  private double stamped(Seal seal) {
    int at = stamping.indexOf(seal);
    if (at < 0 || moved >= 1) return 2;
    double millis = moved * length() - unroll;
    return (millis - at * STAMP_MILLIS) / (STAMP_MILLIS * 0.45);
  }

  @Override
  int heightFor(int width) {
    return (int) (TOP + TALL) + 216;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    ProgressStyle.cover(
        g, ProgressStyle.picture("wall"), 0, 0, width, Math.max(height, 960), 0.6, 0.2);
    double open = unrolled();
    double pad = ProgressStyle.PAD + 10;
    double full = width - 2 * pad;
    double top = TOP;
    double tall = TALL;
    ProgressStyle.text(
        g,
        texts.format("seals.count", data.stamps().size(), Seal.values().length),
        true,
        ProgressStyle.HEAD + 2,
        ProgressStyle.TEXT,
        ProgressStyle.PAD,
        48);
    double pw = Math.max(40, full * open);
    // the paper, let down between its two rollers
    g.setColor(new Color(0, 0, 0, 100));
    g.fill(new Rectangle2D.Double(pad + 4, top + 9, pw, tall));
    java.awt.Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(pad, top, pw, tall));
    ProgressStyle.cover(g, ProgressStyle.picture("paper"), pad, top, full, tall, 0, 0);
    double left = pad + (full < 760 ? 32 : 48);
    double room = full - 2 * (left - pad);
    double y = top + 20;
    Seal pointed = null;
    double gap = 18;
    double size = Math.min(78, (room - gap * 8) / 9);
    for (Seal.Kind kind : Seal.Kind.values()) {
      ProgressStyle.text(
          g,
          texts.get("seals." + kind.name().toLowerCase(java.util.Locale.ROOT)),
          true,
          ProgressStyle.BODY + 2,
          ProgressStyle.BRUSH,
          left,
          y + 16);
      y += 32;
      double x = left;
      double step = step(g, kind, size + gap, room + gap);
      int lines = 1;
      for (Seal s : Seal.values()) {
        if (s.kind != kind) continue;
        boolean over = open >= 1 && over(x - 6, y - 6, size + 12, size + 12);
        if (over) pointed = s;
        SealBook.Stamp stamp = data.stamps().get(s);
        paintSeal(g, s, stamp != null, over, x, y, size);
        List<String> name = lines(g, s, step);
        for (int i = 0; i < name.size(); i++) {
          ProgressStyle.centred(
              g,
              name.get(i),
              false,
              ProgressStyle.SMALL,
              StudyUi.alpha(ProgressStyle.BRUSH, stamp != null || over ? 0.95 : 0.78),
              x + size / 2,
              y + size + 21 + i * 19);
        }
        lines = Math.max(lines, name.size());
        if (open >= 1 && stamp != null && has(stamp.gameId())) {
          zone(x - 6, y - 6, size + 12, size + 12, () -> host.openGame(stamp.gameId()));
        }
        x += step;
      }
      y += size + 21 + lines * 19;
    }
    g.setClip(clip);
    roller(g, pad - 9, top, tall);
    roller(g, pad + pw - 9, top, tall);
    if (pointed == null)
      next(g, ProgressStyle.PAD, top + tall + 44, width - 2.0 * ProgressStyle.PAD);
    else words(g, pointed, ProgressStyle.PAD, top + tall + 44, width - 2.0 * ProgressStyle.PAD);
  }

  /**
   * How far apart the seals of a row stand: as in the row above, or as far as the paper is wide
   * when a name needs it.
   */
  private double step(Graphics2D g, Seal.Kind kind, double usual, double room) {
    int seals = 0;
    double longest = 0;
    for (Seal s : Seal.values()) {
      if (s.kind != kind) continue;
      seals++;
      String name = name(texts, s);
      longest = Math.max(longest, ProgressStyle.width(g, name, false, ProgressStyle.SMALL));
    }
    return Math.max(usual, Math.min(longest + APART, room / seals));
  }

  /** A seal's name, on two lines when the next one is too near. */
  private List<String> lines(Graphics2D g, Seal s, double step) {
    String name = name(texts, s);
    // one long Latin word stays whole, its neighbours leave it the room; other scripts can break
    double word = 0;
    if (name.chars().allMatch(c -> c < 0x370)) {
      for (String part : name.split(" ")) {
        word = Math.max(word, ProgressStyle.width(g, part, false, ProgressStyle.SMALL));
      }
    }
    return ProgressStyle.wrap(
        name,
        part -> ProgressStyle.width(g, part, false, ProgressStyle.SMALL),
        Math.max(step - APART, Math.min(word, step + 6)));
  }

  private boolean has(int gameId) {
    return gameId >= 0 && data.games().stream().anyMatch(m -> m.id() == gameId);
  }

  private static void roller(Graphics2D g, double x, double top, double tall) {
    double w = 18;
    g.setColor(new Color(0, 0, 0, 110));
    g.fill(new RoundRectangle2D.Double(x + 4, top - 8, w, tall + 24, 6, 6));
    g.setColor(new Color(0x2E, 0x1C, 0x12));
    g.fill(new RoundRectangle2D.Double(x + 3, top - 20, w - 6, tall + 40, 5, 5));
    g.setColor(new Color(0x57, 0x37, 0x22));
    g.fill(new Rectangle2D.Double(x, top - 6, w, tall + 12));
    g.setColor(new Color(0x7A, 0x51, 0x34));
    g.fill(new Rectangle2D.Double(x + 4, top - 6, 3, tall + 12));
    g.setColor(new Color(0x3C, 0x25, 0x17));
    g.fill(new Rectangle2D.Double(x + w - 5, top - 6, 5, tall + 12));
  }

  private void paintSeal(
      Graphics2D g, Seal s, boolean earned, boolean over, double x, double y, double size) {
    double t = earned ? stamped(s) : 2;
    if (!earned || t < 1) {
      ProgressStyle.blindSeal(
          g, s.characters, x, y, size, StudyUi.alpha(ProgressStyle.BRUSH, over ? 0.55 : 0.36));
    }
    if (!earned || t < 0) return;
    if (t < 1) {
      // the stone comes down on the paper
      double fall = 1 - t * t;
      double lift = fall * size * 0.55;
      double grown = size * (1 + 0.28 * fall);
      double bx = x - (grown - size) / 2 + lift * 0.25;
      double by = y - (grown - size) / 2 - lift;
      g.setColor(new Color(40, 24, 8, (int) (70 * (1 - fall * 0.6))));
      g.fill(
          new RoundRectangle2D.Double(
              x + lift * 0.4 - 2, y + lift * 0.3, size + 4 + lift * 0.3, size + 4, 14, 14));
      g.setColor(new Color(0x4C, 0x58, 0x4C));
      g.fill(new RoundRectangle2D.Double(bx, by, grown, grown, 12, 12));
      g.setColor(new Color(0x66, 0x73, 0x64));
      g.fill(
          new RoundRectangle2D.Double(
              bx + grown * 0.16, by + grown * 0.14, grown * 0.68, grown * 0.68, 10, 10));
      return;
    }
    // the paper gives a little under the press
    double shake = t < 1.35 ? Math.sin((t - 1) * 60) * 1.6 * (1.35 - t) / 0.35 : 0;
    ProgressStyle.seal(g, s.characters, x + shake, y, size, 1);
  }

  /** The seals that are nearest, and how much of each is there already. */
  private void next(Graphics2D g, double x, double y, double room) {
    List<NextSeals.Goal> goals =
        NextSeals.of(
            data.stamps().keySet(),
            data.ranked() ? data.level() : Double.NaN,
            data.track().points().get(0).hindsight(),
            data.games(),
            data.streak().days(),
            NEXT);
    if (goals.isEmpty()) return;
    ProgressStyle.text(
        g, texts.get("seals.next"), true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, y + 20);
    double each = (room - 28 * (NEXT - 1)) / NEXT;
    double size = 72;
    double t = StudyMotion.settle(StudyMotion.part(moved * length(), 0, UNROLL_MILLIS));
    for (NextSeals.Goal goal : goals) {
      double top = y + 44;
      ProgressStyle.blindSeal(
          g, goal.seal().characters, x, top, size, StudyUi.alpha(ProgressStyle.TEXT, 0.5));
      double tx = x + size + 18;
      double wide = each - size - 18;
      ProgressStyle.fitted(
          g,
          name(texts, goal.seal()),
          true,
          ProgressStyle.BODY + 2,
          ProgressStyle.TEXT,
          tx,
          top + 19,
          wide);
      g.setColor(ProgressStyle.LIP);
      g.fill(new RoundRectangle2D.Double(tx, top + 32, wide, 9, 9, 9));
      if (goal.share() > 0) {
        g.setColor(ProgressStyle.WOOD);
        g.fill(
            new RoundRectangle2D.Double(
                tx, top + 32, Math.max(9, wide * goal.share() * t), 9, 9, 9));
      }
      String left =
          goal.seal().dan() > 0
              ? texts.format(
                  "seals.more", ProgressTexts.one(Math.max(0.1, goal.seal().dan() - data.level())))
              : texts.format(
                  "of", Integer.toString((int) goal.have()), Integer.toString((int) goal.need()));
      ProgressStyle.text(
          g, left, false, ProgressStyle.BODY, ProgressStyle.MUTED, tx, top + size - 6);
      Seal seal = goal.seal();
      zone(new RoundRectangle2D.Double(x, top, each, size, 8, 8), null, how(texts, seal));
      x += each + 28;
    }
  }

  private void words(Graphics2D g, Seal s, double x, double y, double room) {
    SealBook.Stamp stamp = data.stamps().get(s);
    double w =
        ProgressStyle.text(
            g, name(texts, s), true, ProgressStyle.HEAD + 2, ProgressStyle.TEXT, x, y + 20);
    if (stamp != null) {
      String line = texts.dayAndYear(stamp.day());
      for (MyGame m : data.games()) {
        if (m.id() == stamp.gameId()) line = texts.format("seal.game", line, m.opponent());
      }
      ProgressStyle.fitted(
          g,
          line,
          false,
          ProgressStyle.BODY,
          ProgressStyle.WOOD,
          x + w + 16,
          y + 20,
          room - w - 16);
    }
    ProgressStyle.fitted(
        g, how(texts, s), false, ProgressStyle.BODY, ProgressStyle.MUTED, x, y + 52, room);
  }
}
