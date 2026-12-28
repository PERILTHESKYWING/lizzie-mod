package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * The white wall of a Go club in the morning, bamboo at its window: everybody's plate under the
 * plate of their grade, the strongest first. When the player's grade changes, their plate is taken
 * down and hung in its new place.
 */
final class ProgressWallPage extends ProgressPage {
  private static final int PLATE = 46;
  private static final int GAP = 11;
  private static final int TALL = 188;
  private static final int RAIL = 226;
  private static final int TOP = 110;

  /** How much larger the player's own plate is, and how much lower it hangs. */
  static final int OWN = 10;

  /** Room the player's plate keeps to its neighbours besides. */
  private static final int APART = 6;

  /** The cord between the rod and a plate. */
  static final int HOOK = 15;

  /** A plate and where it hangs; {@code plate} is null for the plate of a grade. */
  private record Spot(Progress.Plate plate, String words, double x, double y) {}

  private List<Spot> spots = List.of();
  private int laidFor = -1;
  private Point movedFrom;
  private boolean knocked;
  private double turned;
  private boolean flipping;

  ProgressWallPage(Host host) {
    super(host);
  }

  @Override
  void show(Progress progress) {
    super.show(progress);
    laidFor = -1;
    if (!isShowing()) return;
    if (host.seen().number("wall.grade", grade(data.level())) != grade(data.level())) enter();
    else motion.finish();
  }

  /** What the plate of a grade says. */
  static String gradeWords(int grade) {
    if (grade >= 11) return "名人";
    if (grade == 10) return "職業";
    String numbers = "一二三四五六七八九";
    if (grade >= 1) return grade == 1 ? "初段" : numbers.charAt(grade - 1) + "段";
    int kyu = 1 - grade;
    String n =
        kyu < 10
            ? numbers.substring(kyu - 1, kyu)
            : kyu == 10
                ? "十"
                : kyu < 20 ? "十" + numbers.charAt(kyu - 11) : "二十" + (kyu > 20 ? "余" : "");
    return n + "級";
  }

  static int grade(double level) {
    return Math.min(11, ProgressTexts.gradeOf(level));
  }

  /**
   * Hangs the plates.
   *
   * @param mine the grade to hang the player's own plate under
   */
  private List<Spot> hang(int width, int mine) {
    List<Progress.Plate> plates = new ArrayList<>(data.wall());
    int now = grade(data.level());
    if (mine != now) {
      Progress.Plate me = plates.stream().filter(Progress.Plate::own).findFirst().orElseThrow();
      plates.remove(me);
      int at = 0;
      while (at < plates.size() && grade(plates.get(at).level()) >= mine) at++;
      plates.add(at, me);
    }
    List<Spot> all = new ArrayList<>();
    double left = ProgressStyle.PAD + 4;
    double right = width - ProgressStyle.PAD - 4;
    double x = left;
    double y = TOP;
    int last = Integer.MIN_VALUE;
    for (Progress.Plate p : plates) {
      int grade = p.own() ? mine : grade(p.level());
      boolean first = grade != last;
      double need = first ? 2 * PLATE + GAP + (x > left ? 20 : 0) : PLATE;
      if (p.own()) need += 2 * APART;
      if (x + need > right) {
        x = left;
        y += RAIL;
      } else if (first && x > left) {
        x += 20;
      }
      if (first) {
        all.add(new Spot(null, gradeWords(grade), x, y));
        x += PLATE + GAP;
        last = grade;
      }
      if (p.own()) x += APART;
      all.add(new Spot(p, p.name(), x, y));
      x += PLATE + GAP + (p.own() ? APART : 0);
    }
    return all;
  }

  private void lay(int width) {
    if (laidFor == width) return;
    spots = hang(width, grade(data.level()));
    laidFor = width;
  }

  private Spot mine() {
    return spots.stream().filter(s -> s.plate != null && s.plate.own()).findFirst().orElseThrow();
  }

  @Override
  void enter() {
    if (data == null) return;
    // opened just now it has no size yet, or the one of the last visit
    java.awt.Container window = getParent();
    int width = window != null && window.getWidth() > 0 ? window.getWidth() : getWidth();
    if (width <= 0) width = 860;
    lay(width);
    int now = grade(data.level());
    int then = (int) host.seen().number("wall.grade", now);
    host.seen().put("wall.grade", now);
    movedFrom = null;
    if (then != now) {
      for (Spot s : hang(width, then)) {
        if (s.plate != null && s.plate.own()) movedFrom = new Point((int) s.x, (int) s.y);
      }
    }
    Spot me = mine();
    scrollRectToVisible(new Rectangle((int) me.x - 60, (int) me.y - 40, PLATE + 120, RAIL));
    knocked = false;
    flipping = false;
    turned = 0;
    play(movedFrom == null ? 1600 : 1700);
  }

  @Override
  void moving(double t) {
    if (flipping) {
      turned = t;
      return;
    }
    if (!knocked && t >= (movedFrom == null ? 0.02 : 0.93)) {
      knocked = true;
      host.knock();
    }
  }

  @Override
  int heightFor(int width) {
    lay(width);
    double last = spots.isEmpty() ? TOP : spots.get(spots.size() - 1).y;
    return (int) last + RAIL + 10;
  }

  /**
   * The player's plate can be turned over, like any plate: the back says when it was first hung.
   */
  @Override
  void click(Point p, int count) {
    super.click(p, count);
    if (plate().contains(p) && moved >= 1) {
      boolean back = turned > 0.5;
      flipping = true;
      motion.play(
          520,
          t -> {
            moved = 1;
            turned = back ? 1 - t : t;
            repaint();
          },
          () -> host.knock());
    }
  }

  /** Where the player's plate hangs: it is larger than the others, and lower. */
  Rectangle2D plate() {
    Spot me = mine();
    return new Rectangle2D.Double(me.x - OWN / 2.0, me.y, PLATE + OWN, TALL + 2 * OWN);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    lay(width);
    // the wall stays where it is while the plates go by
    Rectangle window = getVisibleRect();
    if (window.isEmpty()) window = new Rectangle(0, 0, width, height);
    ProgressStyle.cover(
        g,
        ProgressStyle.picture("plaster"),
        0,
        window.y,
        width,
        Math.max(window.height, 760),
        1,
        0);
    double last = spots.get(spots.size() - 1).y;
    heading(g, width);
    for (double y = TOP; y <= Math.max(last, height); y += RAIL) rail(g, y, width);
    Rectangle seen = g.getClipBounds();
    Spot pointed = null;
    Progress.Plate next = next(data.wall());
    for (Spot s : spots) {
      if (seen != null && (s.y + RAIL < seen.y || s.y - 60 > seen.y + seen.height)) continue;
      if (s.plate == null) {
        ProgressPlates.paint(g, s.words, 3, s.x, s.y, PLATE, TALL, ProgressPlates.Kind.GRADE);
        said(g, s);
        continue;
      }
      boolean over =
          s.plate.own()
              ? mouse != null && plate().contains(mouse)
              : over(s.x - GAP / 2.0, s.y, PLATE + GAP, TALL);
      if (over) pointed = s;
      if (s.plate.own()) continue;
      ProgressPlates.paint(
          g,
          s.words,
          s.plate.id().hashCode(),
          s.x,
          s.y + (over ? 5 : 0),
          PLATE,
          TALL,
          s.plate.then() != null
              ? ProgressPlates.Kind.PAST
              : s.plate == next ? ProgressPlates.Kind.NEXT : ProgressPlates.Kind.PLAYER);
      if (s.plate.then() != null) {
        String month = texts.monthShort(java.time.YearMonth.from(s.plate.then()));
        double wide = ProgressStyle.width(g, month, true, ProgressStyle.SMALL);
        ProgressStyle.fitted(
            g,
            month,
            true,
            ProgressStyle.SMALL,
            ProgressStyle.SIDE_TEXT,
            s.x + (PLATE - Math.min(wide, PLATE - 8)) / 2.0,
            s.y + (over ? 5 : 0) + TALL - 14,
            PLATE - 8);
      } else {
        String id = s.plate.id();
        zone(s.x - GAP / 2.0, s.y, PLATE + GAP, TALL, () -> host.player(id));
      }
    }
    own(g, pointed != null && pointed.plate.own());
    if (pointed != null && moved >= 1) tag(g, pointed, width);
  }

  /** The grade in the reader's own letters, where those are not the characters on the plate. */
  private void said(Graphics2D g, Spot s) {
    if (texts.writesCharacters()) return;
    int grade = 0;
    for (int i = spots.indexOf(s) + 1; i < spots.size(); i++) {
      Progress.Plate p = spots.get(i).plate;
      if (p == null) break;
      grade = grade(p.level());
      if (!p.own()) break;
    }
    String words = grade >= 10 ? texts.get("unit.pro") : texts.grade(grade);
    ProgressStyle.centred(
        g,
        words,
        true,
        ProgressStyle.SMALL,
        ProgressStyle.SIDE_TEXT,
        s.x + PLATE / 2.0,
        s.y + TALL - 16);
  }

  /** The nearest plate above the player's that shows a stronger level, or null at the top. */
  static Progress.Plate next(List<Progress.Plate> wall) {
    int place = 0;
    while (place < wall.size() && !wall.get(place).own()) place++;
    if (place == wall.size()) return null;
    String mine = ProgressTexts.number(wall.get(place).level());
    for (int i = place - 1; i >= 0; i--) {
      if (!ProgressTexts.number(wall.get(i).level()).equals(mine)) return wall.get(i);
    }
    return null;
  }

  /** The player's place among everybody; who they were earlier does not count. */
  static int place(List<Progress.Plate> wall) {
    int at = 1;
    for (Progress.Plate p : wall) {
      if (p.own()) return at;
      if (p.then() == null) at++;
    }
    return at;
  }

  /** Who a plate is of: a player, or the player of some time ago. */
  private String who(Progress.Plate p) {
    return p.then() == null
        ? p.name()
        : texts.format("wall.then", texts.month(java.time.YearMonth.from(p.then())));
  }

  /** The place on the wall, and who is the next to pass. */
  private void heading(Graphics2D g, int width) {
    List<Progress.Plate> wall = data.wall();
    double x = ProgressStyle.PAD + 4;
    String add = texts.get("wall.add");
    double bw = buttonWidth(g, add);
    double room = width - 2 * x - bw - 24;
    int players = (int) wall.stream().filter(p -> p.then() == null).count();
    ProgressStyle.fitted(
        g,
        texts.format("of", texts.place(place(wall)), texts.count(players)),
        true,
        34,
        ProgressStyle.TEXT,
        x,
        46,
        room);
    Progress.Plate above = next(wall);
    String next =
        above == null
            ? texts.get("wall.top")
            : texts.format("wall.next", who(above), texts.level(above.level()));
    ProgressStyle.fitted(g, next, false, ProgressStyle.BODY + 2, ProgressStyle.TEXT, x, 78, room);
    button(g, add, width - x - bw, 24, true, host::addPlayers);
  }

  private void rail(Graphics2D g, double y, int width) {
    // a brass rod with its shadow on the plaster
    double rod = y - HOOK;
    g.setColor(new Color(0x5A, 0x44, 0x1C, 46));
    g.fill(new Rectangle2D.Double(0, rod + 5, width, 5));
    g.setColor(new Color(0xB9, 0x86, 0x2C));
    g.fill(new Rectangle2D.Double(0, rod - 3, width, 6));
    g.setColor(new Color(0xF0, 0xCE, 0x7E));
    g.fill(new Rectangle2D.Double(0, rod - 2, width, 1.8));
  }

  private void own(Graphics2D g, boolean over) {
    Spot me = mine();
    double x = me.x - OWN / 2.0;
    double y = me.y + OWN + (over && moved >= 1 ? 5 : 0);
    double t = moved;
    double swing = 0;
    if (t < 1 && movedFrom == null) {
      // it was just let go: it swings on its cord and comes to rest
      swing = 0.16 * Math.exp(-4.2 * t) * Math.cos(t * 19) * (1 - t);
    } else if (t < 1) {
      double out = StudyMotion.settle(StudyMotion.part(t, 0, 0.25));
      double go = StudyMotion.part(t, 0.2, 0.8);
      go = go * go * (3 - 2 * go);
      double down = StudyMotion.part(t, 0.8, 0.94);
      x = movedFrom.x + (me.x - movedFrom.x) * go - OWN / 2.0;
      y = movedFrom.y + (me.y - movedFrom.y) * go + OWN + 34 * out * (1 - down * down);
    }
    AffineTransform old = g.getTransform();
    g.rotate(swing, x + (PLATE + OWN) / 2.0, me.y - HOOK);
    boolean back = turned > 0.5;
    if (turned > 0 && turned < 1) {
      double squeeze = Math.max(0.03, Math.abs(Math.cos(Math.PI * turned)));
      g.translate(x + (PLATE + OWN) / 2.0, 0);
      g.scale(squeeze, 1);
      g.translate(-x - (PLATE + OWN) / 2.0, 0);
    }
    int grain = data.me().hashCode();
    if (back) {
      String day =
          data.games().stream()
              .map(featurecat.lizzie.progress.MyGame::day)
              .filter(java.util.Objects::nonNull)
              .findFirst()
              .map(texts::dayAndYear)
              .orElse("");
      ProgressPlates.paint(
          g, day, grain + 1, x, y, PLATE + OWN, TALL + OWN, ProgressPlates.Kind.PLAYER);
    } else {
      ProgressPlates.paint(
          g, data.name(), grain, x, y, PLATE + OWN, TALL + OWN, ProgressPlates.Kind.MINE);
      double pin = PLATE * 0.94;
      ProgressPins.crest(
          g,
          data.ledger().title(),
          true,
          x + (PLATE + OWN - pin) / 2,
          y + TALL + OWN - pin - 8,
          pin);
    }
    g.setTransform(old);
  }

  /** What is known about the player whose plate the mouse is on. */
  private void tag(Graphics2D g, Spot s, int width) {
    String level = texts.level(s.plate.level());
    String games = texts.games(s.plate.games());
    String score =
        s.plate.won() + s.plate.lost() == 0
            ? ""
            : texts.format("wall.score", s.plate.won(), s.plate.lost());
    String name = who(s.plate);
    List<String> lines = new ArrayList<>(List.of(level, games));
    if (!score.isEmpty()) lines.add(score);
    double w = ProgressStyle.width(g, name, true, ProgressStyle.HEAD);
    for (String l : lines) w = Math.max(w, ProgressStyle.width(g, l, false, ProgressStyle.BODY));
    w = Math.min(w + 36, 330);
    double h = 52 + lines.size() * 26;
    double x = Math.min(s.x + PLATE + 12, width - w - 12);
    if (x < s.x + PLATE + 12) x = s.x - w - 12;
    double y = s.y + 26;
    g.setColor(new Color(0x3A, 0x2C, 0x12, 60));
    g.fill(new java.awt.geom.RoundRectangle2D.Double(x + 2, y + 7, w, h, 28, 28));
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    ProgressStyle.fitted(
        g, name, true, ProgressStyle.HEAD, ProgressStyle.TEXT, x + 18, y + 34, w - 30);
    double at = y + 62;
    for (String l : lines) {
      ProgressStyle.text(g, l, false, ProgressStyle.BODY, ProgressStyle.MUTED, x + 18, at);
      at += 26;
    }
  }
}
