package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.explorer.GoPosition;
import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The cutscenes of the guards who stand on the ground. The mist does all the moving: it opens the
 * valley, and where it passes somebody stands who was not there, or is gone. Then the last stones
 * of the game come down one after the other, as they were played, and the fight begins.
 */
final class GuardFilms {
  /** So many of the last stones come down again. */
  private static final int STONES = 7;

  private static final int BEAT = 130;

  private static final BossFigure.Mood CALM = new BossFigure.Mood(0, 0, 0, 0);

  private GuardFilms() {}

  /** The first meeting. */
  static BossFilm entrance(GuardFigure guard, Fight fight, String name, String job) {
    return new Entrance(guard, fight, name, job);
  }

  /** Every other meeting: only the stones come down. */
  static BossFilm entrance(GuardFigure guard, Fight fight) {
    return new Stones(guard, fight, 0);
  }

  /**
   * The guard was beaten: it turns away, and the mist takes it.
   *
   * @param gift the picture of what it leaves behind, or ""
   */
  static BossFilm won(GuardFigure guard, double progress, String gift) {
    return new Leaves(guard, progress, gift);
  }

  /** The guard has won: it stays where it is, a step closer, and the mist closes the valley. */
  static BossFilm lost(GuardFigure guard, double progress) {
    return new Stays(guard, progress);
  }

  /** The stones that come down: the last ones that are still there, or the ones a game starts with. */
  private static int[] last(Fight fight) {
    GoPosition position = fight.position();
    List<Integer> points = new ArrayList<>();
    if (fight instanceof BoardFight board && board.challenge().game().length() > 0) {
      int[] moves = board.challenge().game().moves();
      for (int i = moves.length - 1; i >= 0 && points.size() < STONES; i--) {
        int p = moves[i];
        if (p >= 0 && position.get(p) != GoPosition.EMPTY && !points.contains(p)) points.add(0, p);
      }
    } else if (fight instanceof BoardFight) {
      for (int p = 0; p < position.width() * position.height(); p++) {
        if (position.get(p) != GoPosition.EMPTY) points.add(p);
      }
    }
    return points.stream().mapToInt(Integer::intValue).toArray();
  }

  /** What most of them share: the stage shows through, and some stones are still in the air. */
  private static class Stones implements BossFilm {
    final GuardFigure guard;
    final GoPosition position;
    final int[] stones;
    final int first;
    private final Set<Integer> points;

    Stones(GuardFigure guard, Fight fight, int first) {
      this.guard = guard;
      this.position = fight.position();
      this.first = first;
      stones = last(fight);
      List<Integer> all = new ArrayList<>();
      for (int p : stones) all.add(p);
      points = Set.copyOf(all);
    }

    @Override
    public int millis() {
      return first + stones.length * BEAT + 260;
    }

    @Override
    public List<Cue> cues() {
      List<Cue> cues = new ArrayList<>();
      for (int i = 0; i < stones.length; i++) cues.add(new Cue(first + i * BEAT + 150, "stone"));
      return cues;
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public Set<Integer> stones() {
      return points;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      for (int i = 0; i < stones.length; i++) {
        double t = StudyMotion.part(now, first + i * BEAT, first + i * BEAT + 190);
        if (t <= 0) continue;
        boolean black = position.get(stones[i]) == GoPosition.BLACK;
        screen.set(g, stones[i], black, Math.min(1, t * 1.8), t);
      }
    }
  }

  private static final class Entrance extends Stones {
    private static final int COMES = 1250;
    private static final int RISES = 2700;
    private static final int STAGE = 3700;

    private final String name;
    private final String job;

    Entrance(GuardFigure guard, Fight fight, String name, String job) {
      super(guard, fight, STAGE);
      this.name = name;
      this.job = job;
    }

    @Override
    public List<Integer> shots() {
      return List.of(RISES, STAGE);
    }

    @Override
    public boolean isOver(double now) {
      return now >= RISES;
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      BossArt art = screen.art();
      double rise = StudyMotion.part(now, RISES, STAGE);
      if (now >= RISES) {
        guard.paint(g, art, view, CALM);
        super.paint(g, screen, now);
      }
      if (rise >= 1) return;
      Rectangle band = view.band();
      boolean below = band.y > 0;
      int top = below ? 0 : band.height;
      int high = view.height() - band.height;
      int line = now < RISES ? view.height() : BossMist.line(view.height(), rise);
      Graphics2D valley = (Graphics2D) g.create();
      valley.clipRect(0, 0, view.width(), line);
      Rectangle frame = guard.valley(art, view);
      art.spread(valley, guard.scenery(), frame, view.width());
      double comes = StudyMotion.part(now, COMES, COMES + 700);
      int scene = view.isSlim() ? high * 6 / 10 : view.scene().height;
      guard.paint(valley, art, frame, scene, "", comes, CALM);
      Rectangle at = guard.bounds(art, frame, scene, CALM);
      puff(valley, art, at, StudyMotion.part(now, COMES - 500, COMES + 1300));
      valley.translate(0, top);
      BossMist.open(valley, art, view.width(), high, StudyMotion.part(now, 0, 1500));
      valley.translate(0, -top);
      BossWords.band(valley, band, view.isSlim(), name, job, now);
      valley.dispose();
      if (now >= RISES) BossMist.rise(g, art, view.width(), view.height(), rise);
    }
  }

  private static final class Leaves implements BossFilm {
    private static final int TURNS = 900;
    private static final int GONE = 2300;

    private final GuardFigure guard;
    private final BossFigure.Mood mood;
    private final String gift;

    Leaves(GuardFigure guard, double progress, String gift) {
      this.guard = guard;
      this.mood = new BossFigure.Mood(progress, 0, 0, 0);
      this.gift = gift;
    }

    @Override
    public int millis() {
      return 3300;
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      BossArt art = screen.art();
      Rectangle scene = view.scene();
      Rectangle frame = guard.frame(art, view);
      Rectangle at = guard.bounds(art, frame, scene.height, mood);
      java.awt.Shape clip = g.getClip();
      g.clip(scene);
      double turned = StudyMotion.part(now, TURNS - 150, TURNS + 250);
      double gone = StudyMotion.part(now, GONE - 300, GONE + 200);
      boolean turns = guard.turns(art);
      guard.paint(g, art, frame, scene.height, "", turns ? 1 - turned : 1 - gone, mood);
      if (turns) guard.paint(g, art, frame, scene.height, "-back", turned * (1 - gone), mood);
      if (!gift.isEmpty() && gone > 0) {
        gift(g, art, at, gone);
      }
      if (turns) puff(g, art, at, StudyMotion.part(now, TURNS - 700, TURNS + 900));
      puff(g, art, at, StudyMotion.part(now, GONE - 800, GONE + 1000));
      g.setClip(clip);
    }

    private void gift(Graphics2D g, BossArt art, Rectangle at, double alpha) {
      BufferedImage picture = art.picture(gift);
      if (picture.getWidth() <= 16) return;
      int wide = Math.max(28, at.height / 3);
      int high = wide * picture.getHeight() / picture.getWidth();
      Composite old = g.getComposite();
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      art.draw(g, gift, (int) at.getCenterX() - wide / 2, at.y + at.height - high, wide, high);
      g.setComposite(old);
    }
  }

  private static final class Stays implements BossFilm {
    private final GuardFigure guard;
    private final double progress;

    Stays(GuardFigure guard, double progress) {
      this.guard = guard;
      this.progress = Math.min(0, progress);
    }

    @Override
    public int millis() {
      return 1700;
    }

    @Override
    public boolean isOver(double now) {
      return true;
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      BossArt art = screen.art();
      double closer = StudyMotion.settle(StudyMotion.part(now, 0, 900));
      guard.paint(g, art, view, new BossFigure.Mood(progress - closer * 0.9, 0, 0, 0));
    }
  }

  /** A breath of mist passes over somebody: thin, thick at a half, and gone at 1. */
  static void puff(Graphics2D g, BossArt art, Rectangle over, double t) {
    if (t <= 0 || t >= 1 || !art.has("puff")) return;
    Composite old = g.getComposite();
    double thick = Math.sin(Math.PI * t);
    BufferedImage puff = art.picture("puff");
    int wide = (int) Math.round(over.height * 2.3);
    int high = wide * puff.getHeight() / puff.getWidth();
    double drift = (t - 0.5) * over.height * 0.5;
    double x = over.getCenterX() - wide / 2.0;
    double y = over.y + over.height * 0.52 - high / 2.0;
    double[][] places = {{0, 0, 1}, {-0.16, 0.18, 0.9}, {0.18, -0.16, 0.8}};
    for (double[] p : places) {
      g.setComposite(
          AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) Math.min(1, thick * p[2])));
      art.draw(
          g,
          "puff",
          (int) Math.round(x + p[0] * wide + drift * (p[0] < 0 ? -1 : 1)),
          (int) Math.round(y + p[1] * high),
          wide,
          high);
    }
    g.setComposite(old);
  }
}
