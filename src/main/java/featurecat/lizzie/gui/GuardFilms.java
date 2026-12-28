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

  /**
   * The first meeting.
   *
   * @param gift the picture of what the guard has with it, or "": it lies there before the guard is
   *     seen
   */
  static BossFilm entrance(GuardFigure guard, Fight fight, String name, String job, String gift) {
    return new Entrance(guard, fight, name, job, gift);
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

  /**
   * The stones that come down: the last ones that are still there, or the ones a game starts with.
   */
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

  /** The first meeting: the valley, the guard, one thing that says who it is, and the board. */
  private static final class Entrance extends Stones {
    private static final int COMES = 950;
    private static final int ACTS = 1650;

    private final String name;
    private final String job;
    private final String peach;
    private final int rises;
    private final int stage;

    Entrance(GuardFigure guard, Fight fight, String name, String job, String gift) {
      super(guard, fight, ACTS + act(guard, gift) + 900);
      peach = guard.shows() == GuardFigure.Shows.DISTANCE ? gift : "";
      this.name = name;
      this.job = job;
      stage = first;
      rises = stage - 900;
    }

    /** How long the act of a guard takes, with a moment to look at it. */
    private static int act(GuardFigure guard, String gift) {
      return switch (guard.shows()) {
        case TAILS -> 1500;
        case LEAD -> 1700;
        case MIRROR -> 1300;
        case DISTANCE -> gift.isEmpty() ? 900 : 1500;
        default -> 900;
      };
    }

    @Override
    public List<Integer> shots() {
      return List.of(rises, stage);
    }

    @Override
    public boolean isOver(double now) {
      return now >= rises;
    }

    @Override
    public boolean hasFigure() {
      return true;
    }

    @Override
    public void paint(Graphics2D g, Screen screen, double now) {
      BossView view = screen.view();
      BossArt art = screen.art();
      double rise = StudyMotion.part(now, rises, stage);
      if (now >= rises) {
        guard.paint(g, art, view, CALM);
        super.paint(g, screen, now);
      }
      if (rise >= 1) return;
      Rectangle band = view.band();
      boolean below = band.y > 0;
      int top = below ? 0 : band.height;
      int high = view.height() - band.height;
      int line = now < rises ? view.height() : BossMist.line(view.height(), rise);
      Graphics2D valley = (Graphics2D) g.create();
      valley.clipRect(0, 0, view.width(), line);
      valley.translate(0, top);
      Rectangle frame = guard.whole(art, view.width(), high);
      art.spread(valley, guard.scenery(), frame, view.width());
      act(valley, art, view.width(), frame, high * 3 / 4, now);
      BossMist.open(valley, art, view.width(), high, StudyMotion.part(now, 0, 1200));
      valley.translate(0, -top);
      BossWords.band(valley, band, view.isSlim(), name, job, now);
      valley.dispose();
      if (now >= rises) BossMist.rise(g, art, view.width(), view.height(), rise);
    }

    private void act(Graphics2D g, BossArt art, int width, Rectangle frame, int scene, double now) {
      double comes = StudyMotion.part(now, COMES, COMES + 500);
      double act = StudyMotion.part(now, ACTS, rises - 400);
      int hides = COMES - 500;
      switch (guard.shows()) {
        // Nine tails, nine offers: they open one after the other.
        case TAILS -> {
          double open = Math.floor(act * 9 + 1e-6);
          double next = act * 9 - open;
          double tails = Math.min(9, open + Math.min(1, next * 1.6));
          here(g, art, frame, scene, comes, new BossFigure.Mood(1 - tails / 9, 0, 0, 0));
        }
        // It was beside the player a moment ago, and now it is ahead.
        case LEAD -> {
          BossFigure.Mood beside = new BossFigure.Mood(1, 0, 0, 0);
          double walks = StudyMotion.part(act, 0.42, 0.62);
          here(g, art, frame, scene, comes * (1 - walks), beside);
          here(g, art, frame, scene, walks, CALM);
          puff(g, art, width, guard.bounds(art, frame, scene, beside), act);
        }
        // The water shows somebody before there is anybody.
        case MIRROR -> {
          double sits = StudyMotion.part(act, 0.4, 0.75);
          if (sits < 1) guard.reflection(g, art, frame, scene, comes * (1 - sits));
          here(g, art, frame, scene, sits, CALM);
          return;
        }
        default -> {
          // A peach lies there, and then it does not: somebody has it.
          if (!peach.isEmpty()) {
            comes = StudyMotion.part(now, ACTS + 550, ACTS + 850);
            gift(g, art, peach, guard.bounds(art, frame, scene, CALM), 1 - comes);
            hides = ACTS;
          }
          here(g, art, frame, scene, comes, CALM);
        }
      }
      Rectangle at = guard.bounds(art, frame, scene, CALM);
      puff(g, art, width, at, StudyMotion.part(now, hides, hides + 1400));
    }

    private void here(
        Graphics2D g, BossArt art, Rectangle frame, int scene, double seen, BossFigure.Mood mood) {
      guard.paint(g, art, frame, scene, "", seen, mood);
    }
  }

  /** It turns away in clear air, for as long as it takes to see it, and then the mist takes it. */
  private static final class Leaves implements BossFilm {
    private static final int TURNS = 600;
    private static final int GONE = 2700;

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
      return 3700;
    }

    @Override
    public boolean isLast() {
      return true;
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
      double turned = StudyMotion.part(now, TURNS, TURNS + 320);
      double gone = StudyMotion.part(now, GONE - 200, GONE + 200);
      boolean turns = guard.turns(art);
      // The new picture comes over the old one, or the guard would be half gone in between.
      if (turned < 1 || !turns) {
        double fades = StudyMotion.part(turned, 0.5, 1);
        guard.paint(g, art, frame, scene.height, "", turns ? 1 - fades : 1 - gone, mood);
      }
      if (turns) {
        double comes = StudyMotion.part(turned, 0, 0.6);
        guard.paint(g, art, frame, scene.height, "-back", comes * (1 - gone), mood);
      }
      if (guard.shows() == GuardFigure.Shows.MIST || guard.shows() == GuardFigure.Shows.MIRROR) {
        double clears = StudyMotion.part(now, 0, TURNS);
        GuardFigure.mist(g, art, at, mood.progress() * (1 - clears));
      }
      if (!gift.isEmpty()) gift(g, art, gift, at, gone);
      puff(g, art, scene.width, at, StudyMotion.part(now, GONE - 800, GONE + 900));
      g.setClip(clip);
    }
  }

  /** What a guard has with it, on the ground where the guard sits. */
  private static void gift(
      Graphics2D g, BossArt art, String gift, Rectangle at, double alpha) {
    BufferedImage picture = art.picture(gift);
    if (alpha <= 0 || picture.getWidth() <= 16) return;
    // As large as it would be in the guard's hands: a peach is as high as wide, an axe is long.
    int high = Math.max(28, at.height * 3 / 10);
    int wide = high * picture.getWidth() / picture.getHeight();
    Composite old = g.getComposite();
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
    art.draw(g, gift, (int) at.getCenterX() - wide / 2, at.y + at.height - high, wide, high);
    g.setComposite(old);
  }

  /** Mist drifts by and hides somebody: thin, thick at a half, and gone at 1. */
  static void puff(Graphics2D g, BossArt art, int width, Rectangle over, double t) {
    if (t <= 0 || t >= 1) return;
    TigerFigure.Place feet =
        new TigerFigure.Place(over.getCenterX(), over.y + over.height, over.height);
    TigerFigure.bank(g, art, width, feet, t, 0.6);
    double in = Math.min(1, Math.min(t, 1 - t) / 0.42);
    double alpha = in * in * (3 - 2 * in);
    double size = Math.max(over.height, over.width * 0.6);
    for (int i = 0; i < 6; i++) {
      // Each a little faster than the one before; together they leave no gap at a half.
      double x = over.getCenterX() + size * ((i % 3 - 1) * 0.42 + (t - 0.5) * (0.5 + 0.12 * i));
      double y = over.getCenterY() + size * (i < 3 ? 0.2 : -0.16);
      double wide = size * (2.5 + 0.12 * i);
      TigerFigure.cloud(g, art, x, y, wide, size * 1.25, alpha);
    }
  }
}
