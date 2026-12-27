package featurecat.lizzie.gui;

import featurecat.lizzie.boss.DragonSpine;
import featurecat.lizzie.explorer.GoPosition;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The dragon's cutscenes. The river of a quiet valley is its body; it leaves the water, lies down on
 * the board and becomes the stones of the group that the fight is about. When the group is dead its
 * stones are the dragon again, and it goes back up the river.
 */
final class DragonFilms {
  private DragonFilms() {}

  /**
   * How the dragon comes.
   *
   * @param stones the points of its group
   * @param name its name, and {@code job} the fight in one line
   */
  static BossFilm entrance(GoPosition position, Set<Integer> stones, String name, String job) {
    return new Entrance(position, stones, name, job);
  }

  /** The same for a player who knows it: only how it lies down. */
  static BossFilm entrance(GoPosition position, Set<Integer> stones) {
    return new Landing(position, stones);
  }

  /** The curve from the river over the board and along the group, for one size of the stage. */
  private static final class Course {
    final DragonBody body;

    /** The river's part of the curve ends here. */
    final double bend;

    /** The tail's place when the dragon lies on its stones, and its head's. */
    final double tail;

    final double head;

    /** When the body is stones up to here, a stone has come: one place for each of them. */
    final double[] at;

    Course(BossFilm.Screen screen, Rectangle frame, DragonSpine spine, int[] stones) {
      StudyBoard.Grid grid = screen.grid();
      double square = grid.square();
      double thick = 1.5 * square;
      List<DragonBody.Node> nodes = new ArrayList<>(DragonFigure.bed(frame));
      double river = DragonBody.along(nodes).length();
      DragonBody.Node from = nodes.get(nodes.size() - 1);
      List<double[]> way = smooth(spine, grid);
      double[] first = way.get(0);
      double[] second = way.get(Math.min(way.size() - 1, 2));
      double turn = Math.atan2(second[1] - first[1], second[0] - first[0]);
      // It comes in from behind its tail, so that it only has to follow its own body.
      double before = 3.6 * square;
      double inX = first[0] - Math.cos(turn) * before;
      double inY = first[1] - Math.sin(turn) * before;
      double far = Math.hypot(inX - from.x(), inY - from.y());
      // It leaves the water the way it lies in it and turns in one wide bend.
      double[] end = DragonBody.along(nodes).point(river);
      double on = Math.min(far * 0.4, from.thick() * 2.2);
      double[] a = {from.x() + Math.cos(end[2]) * on, from.y() + Math.sin(end[2]) * on};
      double back = Math.min(far * 0.35, 5 * square);
      double[] b = {inX - Math.cos(turn) * back, inY - Math.sin(turn) * back};
      for (int i = 1; i < 6; i++) {
        double t = i / 6.0;
        nodes.add(
            new DragonBody.Node(
                bend(from.x(), a[0], b[0], inX, t),
                bend(from.y(), a[1], b[1], inY, t),
                between(from.thick(), thick, Math.min(1, t * 1.3))));
      }
      nodes.add(new DragonBody.Node(inX, inY, thick));
      for (double[] p : way) nodes.add(new DragonBody.Node(p[0], p[1], thick));
      body = DragonBody.along(nodes);
      bend = river;
      head = body.length();
      double landed = body.nearest(first[0], first[1], bend + 0.5);
      tail = Math.max(bend, landed - 0.9);
      at = new double[stones.length];
      for (int i = 0; i < stones.length; i++) {
        at[i] = body.nearest(grid.x(stones[i]), grid.y(stones[i]), tail);
      }
    }

    private static double bend(double a, double b, double c, double d, double t) {
      double u = 1 - t;
      return u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d;
    }

    /** The spine without its corners: a body does not turn on the spot. */
    private static List<double[]> smooth(DragonSpine spine, StudyBoard.Grid grid) {
      List<Integer> points = spine.spine();
      List<double[]> way = new ArrayList<>();
      int last = points.size() - 1;
      for (int i = 0; i <= last; i++) {
        int a = points.get(Math.max(0, i - 1));
        int b = points.get(i);
        int c = points.get(Math.min(last, i + 1));
        way.add(
            new double[] {
              (grid.x(a) + 2 * grid.x(b) + grid.x(c)) / 4,
              (grid.y(a) + 2 * grid.y(b) + grid.y(c)) / 4
            });
      }
      if (last == 0) {
        double[] only = way.get(0);
        way.add(0, new double[] {only[0] - grid.square(), only[1]});
      }
      return way;
    }
  }

  /** What all of them share: the group, the river and where they lie at this size of the stage. */
  private abstract static class Film implements BossFilm {
    final int[] stones;
    final boolean black;
    private final Set<Integer> points;
    private final DragonSpine spine;
    private final DragonFigure figure = new DragonFigure();
    private Course course;
    private List<Object> courseFor;
    Rectangle frame;
    DragonBody river;

    Film(GoPosition position, Set<Integer> stones) {
      points = Set.copyOf(stones);
      this.stones = points.stream().mapToInt(Integer::intValue).sorted().toArray();
      spine = DragonSpine.of(position, points);
      black = points.stream().anyMatch(p -> position.get(p) == GoPosition.BLACK);
    }

    @Override
    public Set<Integer> stones() {
      return points;
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    final Course course(Screen screen) {
      frame = figure.frame(screen.art(), screen.view());
      List<Object> now = List.of(frame, screen.grid());
      if (!now.equals(courseFor)) {
        course = new Course(screen, frame, spine, stones);
        river = DragonBody.along(DragonFigure.bed(frame));
        courseFor = now;
      }
      return course;
    }

    /** The body from the tail up to {@code front} is stones, the rest is the dragon still. */
    final void paintLying(Graphics2D g, Screen screen, Course way, double front, double now) {
      double tail = Math.max(way.tail, front);
      for (int i = 0; i < stones.length; i++) {
        double in = Math.max(0, Math.min(1, (front - way.at[i] + 0.1) / 0.9));
        if (in > 0) screen.set(g, stones[i], black, Math.min(1, in * 1.6), in);
      }
      if (tail >= way.head) return;
      double left = way.head - tail;
      way.body.shadow(g, tail, way.head, screen.grid().square() * 0.13);
      way.body.paint(g, screen.art(), tail, way.head, way.tail, p -> DragonBody.Skin.DRY);
      double[] neck = way.body.point(way.head);
      DragonFigure.head(
          g, screen.art(), neck[0], neck[1], neck[2], neck[3], Math.min(1, left / 0.8));
    }

    /** The river up to {@code front} of its length is the dragon's body again. */
    final void paintRiver(Graphics2D g, Screen screen, double front) {
      if (front <= 0) return;
      double all = river.length();
      java.awt.Shape clip = g.getClip();
      g.clip(screen.view().scene());
      river.paint(g, screen.art(), 0, all * front, 0, DragonFigure::skin);
      if (front >= 0.92) {
        double[] neck = river.point(all);
        DragonFigure.head(
            g, screen.art(), neck[0], neck[1], neck[2], neck[3], (front - 0.92) / 0.08);
      }
      g.setClip(clip);
    }
  }

  /** The first meeting. */
  private static final class Entrance extends Film {
    private static final int SCALES = 1250;
    private static final int LEAVES = 2500;
    private static final int LIES = 4350;
    private static final int STONES = 4550;
    private static final int DONE = 5450;
    private static final int END = 5700;

    private final String name;
    private final String job;

    Entrance(GoPosition position, Set<Integer> stones, String name, String job) {
      super(position, stones);
      this.name = name;
      this.job = job;
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Integer> shots() {
      return List.of(LEAVES, STONES);
    }

    @Override
    public List<Cue> cues() {
      List<Cue> cues = new ArrayList<>();
      cues.add(new Cue(SCALES, "dragon.1"));
      cues.add(new Cue(SCALES + 420, "dragon.2"));
      cues.add(new Cue(LEAVES, "dragon.3"));
      for (int at = STONES; at < DONE; at += 90) cues.add(new Cue(at, "stone"));
      return cues;
    }

    @Override
    public boolean isOver(double now) {
      return now > LEAVES;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      Course way = course(screen);
      BossView view = screen.view();
      double comes = StudyMotion.part(now, LEAVES - 100, LEAVES + 900);
      if (comes < 1) {
        java.awt.Shape clip = g.getClip();
        g.clipRect(0, 0, view.width(), Math.max(0, BossMist.line(view.height(), comes)));
        paintValley(g, screen, now);
        g.setClip(clip);
        BossMist.rise(g, screen.art(), view.width(), view.height(), comes);
      }
      if (now < LEAVES) return;
      if (now < LIES) {
        double t = smooth(StudyMotion.part(now, LEAVES, LIES));
        double head = between(way.bend, way.head, t);
        double tail = between(0, way.tail, Math.pow(t, 1.15));
        fly(g, screen, way, tail, head, now);
      } else {
        double t = StudyMotion.part(now, STONES, DONE);
        double front = between(way.tail - 0.5, way.head + 1.4, t);
        paintLying(g, screen, way, t <= 0 ? way.tail : front, now);
        // What lies on the board lies in the river too: from now on it shows how the fight goes.
        paintRiver(g, screen, t);
      }
    }

    private void fly(
        Graphics2D g, Screen screen, Course way, double tail, double head, double now) {
      double high = Math.sin(Math.PI * StudyMotion.part(now, LEAVES, LIES));
      double[] at = way.body.point(head);
      way.body.shadow(g, Math.max(tail, way.bend), head, at[3] * (0.09 + 0.5 * high));
      way.body.paint(
          g,
          screen.art(),
          tail,
          head,
          tail,
          p -> p < way.bend ? DragonFigure.skin(p) : DragonBody.Skin.DRY);
      double comes = StudyMotion.part(now, LEAVES, LEAVES + 200);
      DragonFigure.head(g, screen.art(), at[0], at[1], at[2], at[3], comes);
    }

    /** The valley alone, in the morning mist; then scales run down the river. */
    private void paintValley(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      double slide = smooth(StudyMotion.part(now, 700, LEAVES - 150));
      int x = (int) Math.round(frame.x * slide);
      int y = (int) Math.round(frame.y * slide);
      screen.art().draw(g, DragonFigure.SCENERY, x, y, frame.width, frame.height);
      double shown = StudyMotion.part(now, SCALES, LEAVES - 250);
      if (shown > 0 && now < LEAVES) {
        Graphics2D moved = (Graphics2D) g.create();
        moved.translate(x - frame.x, y - frame.y);
        river.paint(moved, screen.art(), 0, river.length() * smooth(shown), 0, DragonFigure::skin);
        moved.dispose();
      }
      Rectangle band = view.band();
      BossMist.open(g, screen.art(), view.width(), band.y, StudyMotion.part(now, 0, 1500));
      paintBand(g, view, now);
    }

    private void paintBand(Graphics2D g, BossView view, double now) {
      Rectangle band = view.band();
      g.setColor(XianjingStyle.LACQUER);
      g.fillRect(band.x, band.y, band.width, band.height);
      int large = view.isSlim() ? 34 : 44;
      int small = view.isSlim() ? 20 : 26;
      line(g, name, true, large, band, band.y + band.height * 0.34, XianjingStyle.PAPER, now, 1250);
      line(g, job, false, small, band, band.y + band.height * 0.72, XianjingStyle.BRASS, now, 1700);
    }

    private static void line(
        Graphics2D g,
        String text,
        boolean strong,
        int size,
        Rectangle band,
        double middle,
        Color colour,
        double now,
        int from) {
      double in = StudyMotion.part(now, from, from + 300);
      if (in <= 0) return;
      int fits = size;
      g.setFont(StudyUi.font(text, strong, fits));
      while (fits > 14 && g.getFontMetrics().stringWidth(text) > band.width - 40) {
        g.setFont(StudyUi.font(text, strong, --fits));
      }
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(StudyUi.mix(XianjingStyle.LACQUER, colour, in));
      g.drawString(
          text,
          (float) (band.getCenterX() - metrics.stringWidth(text) / 2.0),
          StudyUi.baseline(metrics, (float) middle));
    }
  }

  /** Every other meeting: it lies down and is its stones. */
  private static final class Landing extends Film {
    private static final int LIES = 850;
    private static final int END = 1500;

    Landing(GoPosition position, Set<Integer> stones) {
      super(position, stones);
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Cue> cues() {
      return List.of(
          new Cue(0, "dragon.3"),
          new Cue(LIES + 60, "stone"),
          new Cue(LIES + 210, "stone"),
          new Cue(LIES + 360, "stone"));
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      Course way = course(screen);
      if (now < LIES) {
        double t = StudyMotion.settle(StudyMotion.part(now, 0, LIES));
        double head = between(way.bend, way.head, t);
        double tail = between(0, way.tail, Math.pow(t, 1.15));
        double[] at = way.body.point(head);
        way.body.shadow(g, Math.max(tail, way.bend), head, at[3] * 0.2);
        way.body.paint(
            g,
            screen.art(),
            tail,
            head,
            tail,
            p -> p < way.bend ? DragonFigure.skin(p) : DragonBody.Skin.DRY);
        DragonFigure.head(g, screen.art(), at[0], at[1], at[2], at[3], 1);
      } else {
        double t = StudyMotion.part(now, LIES, END - 60);
        paintLying(g, screen, way, between(way.tail, way.head + 1.4, t), now);
        paintRiver(g, screen, t);
      }
    }
  }

  static double between(double a, double b, double t) {
    return a + (b - a) * t;
  }

  static double smooth(double t) {
    return t * t * (3 - 2 * t);
  }
}
