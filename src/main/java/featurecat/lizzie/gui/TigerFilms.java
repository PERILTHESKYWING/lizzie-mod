package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoPosition;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * The tiger's cutscenes. It never walks before the player's eyes: mist drifts over the path, and
 * when it has passed the tiger is nearer, or has turned round, or is gone.
 */
final class TigerFilms {
  private TigerFilms() {}

  /**
   * How the tiger comes: along an empty path, and then the group it hunts gets its mark.
   *
   * @param stones the points of the player's group
   * @param name its name, and {@code job} the fight in one line
   */
  static BossFilm entrance(GoPosition position, Set<Integer> stones, String name, String job) {
    return new Entrance(position, stones, name, job);
  }

  /** The same for a player who knows it. */
  static BossFilm entrance(GoPosition position, Set<Integer> stones) {
    return new Again(position, stones);
  }

  /**
   * How it goes when the group lives: the tiger turns round and goes back into the mist.
   *
   * @param last the move that saved the group: from there on its marks turn to the colour of life
   */
  static BossFilm won(GoPosition position, Set<Integer> stones, int last) {
    return new Won(position, stones, last);
  }

  /**
   * How it goes when the group is dead: one step, and the tiger and the stones are gone.
   *
   * @param progress how far the tiger had drawn back
   */
  static BossFilm lost(GoPosition position, Set<Integer> stones, double progress) {
    return new Lost(position, stones, progress);
  }

  /**
   * A moment at which mist hides the tiger, and what is there when it has passed.
   *
   * @param at when nothing can be seen of it
   * @param picture the tiger from then on, or null when it is gone
   * @param far where it stands from then on
   */
  private record Step(int at, String picture, double far) {
    static final int HALF = 420;

    /** Where the mist is thickest the tiger fades within this time, and comes again. */
    static final int FADE = 110;
  }

  private abstract static class Film implements BossFilm {
    final TigerFigure figure = new TigerFigure();
    final int[] stones;
    final boolean black;

    /**
     * @param from the points come in the order of their distance from here; -1 for the edge
     */
    Film(GoPosition position, Set<Integer> group, int from) {
      int columns = position.width();
      stones =
          group.stream()
              .sorted(Comparator.comparingDouble(p -> apart(p, from, columns)))
              .mapToInt(Integer::intValue)
              .toArray();
      black = group.stream().anyMatch(p -> position.get(p) == GoPosition.BLACK);
    }

    private static double apart(int point, int from, int columns) {
      if (from < 0) return point % columns + point / columns * 0.001;
      return Math.hypot(
          point % columns - from % columns, point / columns - from / columns);
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    /** The tiger and the mist that passes, for the last step that was reached and the next one. */
    static void walk(
        Graphics2D g,
        Screen screen,
        Rectangle frame,
        double now,
        String picture,
        double far,
        List<Step> steps) {
      String is = picture;
      double stands = far;
      double begins = -1e9;
      for (int i = 0; i <= steps.size(); i++) {
        double ends = i < steps.size() ? steps.get(i).at() : 1e9;
        double seen =
            Math.min(
                StudyMotion.part(now, begins, begins + Step.FADE),
                1 - StudyMotion.part(now, ends - Step.FADE, ends));
        if (is != null) TigerFigure.tiger(g, screen.art(), frame, is, stands, seen);
        if (i == steps.size()) break;
        is = steps.get(i).picture();
        stands = steps.get(i).far();
        begins = ends;
      }
      double before = far;
      for (Step step : steps) {
        double t = (now - step.at() + Step.HALF) / (2.0 * Step.HALF);
        double after = step.picture() == null ? before : step.far();
        // As large as the larger of the two, or something of it would show.
        TigerFigure.Place at = TigerFigure.place(frame, Math.min(before, after));
        TigerFigure.bank(g, screen.art(), screen.view().width(), at, t, 0.84);
        before = after;
      }
    }

    /** How far the {@code i}th stone is on its way when all of them go between two moments. */
    final double part(int i, double now, int from, int to) {
      double each = 220;
      double begins = from + (to - from - each) * i / Math.max(1, stones.length - 1);
      return StudyMotion.part(now, begins, begins + each);
    }

    /** The stones of the group settle one after the other, and with it get their mark. */
    final void mark(Graphics2D g, Screen screen, double now, int from, int to) {
      for (int i = 0; i < stones.length; i++) {
        double in = StudyMotion.settle(part(i, now, from, to));
        screen.set(g, stones[i], black, 1, 0.66 + 0.34 * in);
      }
    }

    final Set<Integer> group() {
      Set<Integer> group = new java.util.HashSet<>();
      Arrays.stream(stones).forEach(group::add);
      return group;
    }
  }

  /** The first meeting. */
  private static final class Entrance extends Film {
    private static final int LEAVES = 4000;
    private static final int THERE = 4900;
    private static final int MARKED = 5450;
    private static final int END = 5600;

    private static final List<Step> STEPS =
        List.of(
            new Step(2650, TigerFigure.FRONT, 0.75), new Step(3300, TigerFigure.FRONT, -0.05));

    private final String name;
    private final String job;

    Entrance(GoPosition position, Set<Integer> stones, String name, String job) {
      super(position, stones, -1);
      this.name = name;
      this.job = job;
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Integer> shots() {
      return List.of(LEAVES, THERE);
    }

    @Override
    public List<Cue> cues() {
      return List.of(
          new Cue(1900, "tiger.1"),
          new Cue(2650, "tiger.2"),
          new Cue(3300, "tiger.3"),
          new Cue(THERE, "stone"));
    }

    @Override
    public boolean isOver(double now) {
      return now > LEAVES;
    }

    @Override
    public Set<Integer> stones() {
      return group();
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      double rises = StudyMotion.part(now, LEAVES, THERE);
      if (rises > 0) {
        Shape clip = g.getClip();
        g.clip(view.scene());
        figure.paint(g, screen.art(), view, new BossFigure.Mood(0, 0, 0, 0));
        g.setClip(clip);
        mark(g, screen, now, THERE - 150, MARKED);
      }
      if (rises >= 1) return;
      Shape clip = g.getClip();
      int line = BossMist.line(view.height(), rises);
      g.clipRect(0, 0, view.width(), Math.max(0, Math.min(view.height(), line)));
      paintPath(g, screen, now);
      g.setClip(clip);
      BossMist.rise(g, screen.art(), view.width(), view.height(), rises);
    }

    /** The path in the morning mist, which sinks to the hills, waits, and sinks to the ground. */
    private void paintPath(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      Rectangle band = view.band();
      Rectangle frame = TigerFigure.path(view);
      Graphics2D path = (Graphics2D) g.create();
      path.translate(0, band.y > 0 ? 0 : band.height);
      screen.art().draw(path, "s-tiger", frame.x, frame.y, frame.width, frame.height);
      walk(path, screen, frame, now, TigerFigure.FRONT, 1.5, STEPS);
      double sinks =
          0.55 * StudyMotion.settle(StudyMotion.part(now, 0, 1300))
              + 0.45 * DragonFilms.smooth(StudyMotion.part(now, 1400, 2150));
      BossMist.open(path, screen.art(), view.width(), view.height() - band.height, sinks);
      path.dispose();
      BossWords.band(g, band, view.isSlim(), name, job, now);
    }
  }

  /** Every other meeting: mist passes, and it is there. */
  private static final class Again extends Film {
    private static final int END = 1500;
    private static final List<Step> STEPS = List.of(new Step(480, TigerFigure.FRONT, 0));

    Again(GoPosition position, Set<Integer> stones) {
      super(position, stones, -1);
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Cue> cues() {
      return List.of(new Cue(60, "tiger.3"));
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public Set<Integer> stones() {
      return group();
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      Rectangle frame = figure.frame(screen.art(), screen.view());
      Shape clip = g.getClip();
      g.clip(screen.view().scene());
      walk(g, screen, frame, now, null, 0, STEPS);
      g.setClip(clip);
      mark(g, screen, now, 750, 1400);
    }
  }

  /** The group lives. */
  private static final class Won extends Film {
    private static final int TURNS = 1250;
    private static final int END = 4000;
    private static final List<Step> STEPS =
        List.of(
            new Step(TURNS, TigerFigure.BACK, 1),
            new Step(2250, TigerFigure.BACK, 1.55),
            new Step(3250, null, 0));

    Won(GoPosition position, Set<Integer> stones, int last) {
      super(position, stones, last);
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Integer> shots() {
      return List.of(TURNS - Step.HALF);
    }

    @Override
    public List<Cue> cues() {
      List<Cue> cues = new ArrayList<>();
      for (Step step : STEPS) cues.add(new Cue(step.at(), "tiger." + (3 - cues.size())));
      return cues;
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public boolean isLast() {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      Rectangle frame = figure.frame(screen.art(), screen.view());
      Shape clip = g.getClip();
      g.clip(screen.view().scene());
      walk(g, screen, frame, now, TigerFigure.FRONT, 1, STEPS);
      g.setClip(clip);
      // The board's marks have the colour of life already: what is still in danger is drawn over.
      for (int i = 0; i < stones.length; i++) {
        double lives = part(i, now, 150, TURNS - 150);
        PracticeBoard.paintRing(g, screen.grid(), stones[i], BossStage.YOURS, 1 - lives);
      }
    }
  }

  /** The group is dead. */
  private static final class Lost extends Film {
    private static final int END = 2500;
    private final double far;
    private final List<Step> steps =
        List.of(
            new Step(520, TigerFigure.FRONT, TigerFigure.NEAREST), new Step(1900, null, 0));

    Lost(GoPosition position, Set<Integer> stones, double progress) {
      super(position, stones, -1);
      far = Math.max(TigerFigure.NEAREST, Math.min(1, progress));
    }

    @Override
    public int millis() {
      return END;
    }

    @Override
    public List<Cue> cues() {
      return List.of(new Cue(520, "tiger.3"), new Cue(1700, "tiger.1"));
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public boolean isLast() {
      return true;
    }

    @Override
    public Set<Integer> stones() {
      return group();
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      Rectangle frame = figure.frame(screen.art(), screen.view());
      for (int i = 0; i < stones.length; i++) {
        double gone = part(i, now, 900, 1900);
        if (gone < 1) screen.set(g, stones[i], black, 1 - gone, 1 - gone);
      }
      Shape clip = g.getClip();
      g.clip(screen.view().scene());
      walk(g, screen, frame, now, TigerFigure.FRONT, far, steps);
      g.setClip(clip);
    }
  }
}
