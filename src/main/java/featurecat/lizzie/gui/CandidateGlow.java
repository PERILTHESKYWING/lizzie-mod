package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.Stone;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.swing.Timer;

/**
 * A glow on each candidate's own disc, in the disc's colour and brighter for better moves: the best
 * move glows fully, the others by their share of the search. The light is a bright rim just inside
 * the disc's edge and a thin halo hugging it (a quarter of the radius at most), so it stays on the
 * candidate's point: it never lands on a neighbouring stone, and the middle of the disc, where the
 * numbers are, keeps the disc's own colour.
 *
 * <p>A candidate that appears blooms in over {@link #BLOOM_NANOS}. While the user steps through the
 * game faster than {@link #FAST_STEP_NANOS} per move, glows show at full strength at once, so quick
 * stepping neither waits for nor repaints an animation. Glow pictures are made once per hue step
 * and size and only blended afterwards.
 */
final class CandidateGlow {
  static final long BLOOM_NANOS = 280_000_000L;
  static final long FAST_STEP_NANOS = 160_000_000L;

  /** Opacity of the best move's glow. */
  static final float MAX_ALPHA = 0.95f;

  /** The glow of a candidate the search barely looked at, as a share of the best move's. */
  static final float MIN_STRENGTH = 0.15f;

  /** The strongest glow a move other than the best gets, so the best move stands out. */
  static final float RUNNER_UP_STRENGTH = 0.75f;

  /** The halo outside the disc's edge, as a share of its radius (2 to 7 px). */
  static final double HALO = 0.35;

  /** Frame interval while a glow blooms. */
  static final int FRAME_MS = 15;

  /** Hue steps for cached glow pictures: neighbouring steps look the same. */
  static final int HUE_STEPS = 96;

  private static final int MAX_SPRITES = 64;

  private final Map<Long, BufferedImage> sprites =
      new LinkedHashMap<Long, BufferedImage>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, BufferedImage> eldest) {
          return size() > MAX_SPRITES;
        }
      };
  private Object position;
  private long positionSince = Long.MIN_VALUE;
  private boolean snapPosition = true;
  private final Map<String, Long> firstSeen = new HashMap<>();
  private boolean active;
  private boolean animate;
  private long now;
  private boolean blooming;
  private Timer frameTimer;
  private Stone[] stones;
  private int squareWidth;
  private int squareHeight;
  private int stoneRadius;
  private final Map<Long, Optional<Shape>> stonesAround = new HashMap<>();

  /**
   * How strongly a candidate glows, 0 to 1: the best move fully, the others from {@link
   * #MIN_STRENGTH} to {@link #RUNNER_UP_STRENGTH} by {@code share}, their visits as a share of the
   * most visited move (0 to 1). The share is raised to 1.5 so a move with half the visits glows
   * clearly less than the best and a barely searched one hardly at all.
   */
  static float strength(boolean bestMove, double share) {
    if (bestMove) return 1f;
    double clamped = Double.isNaN(share) ? 0 : Math.max(0, Math.min(1, share));
    return (float) (MIN_STRENGTH + (RUNNER_UP_STRENGTH - MIN_STRENGTH) * Math.pow(clamped, 1.5));
  }

  /** Ease-out cubic: quick at first, settling softly. */
  static double easeOut(double t) {
    double inverse = 1 - Math.max(0, Math.min(1, t));
    return 1 - inverse * inverse * inverse;
  }

  /** How far a glow first seen at {@code seenAt} has bloomed at {@code now}, 0 to 1. */
  static double bloom(long seenAt, long now) {
    return easeOut((now - seenAt) / (double) BLOOM_NANOS);
  }

  /**
   * Starts a board frame showing {@code positionKey}. A new position restarts the bloom, unless it
   * came so soon after the previous one that the user is stepping quickly, or glows were hidden.
   * Returns whether another frame is due because a glow is still blooming.
   */
  boolean begin(Object positionKey, boolean animate, long now) {
    boolean due = blooming;
    if (positionKey != position) {
      snapPosition = position == null || now - positionSince < FAST_STEP_NANOS;
      position = positionKey;
      positionSince = now;
      firstSeen.clear();
      stonesAround.clear();
      due |= animate && !snapPosition;
    }
    this.animate = animate;
    this.now = now;
    active = true;
    blooming = false;
    return due && animate;
  }

  /**
   * The stones on the board shown and its geometry, so a halo can stay off neighbouring stones.
   * {@code stones} may be null (then halos are not clipped).
   */
  void layout(Stone[] stones, int squareWidth, int squareHeight, int stoneRadius) {
    if (stones != this.stones
        || squareWidth != this.squareWidth
        || squareHeight != this.squareHeight
        || stoneRadius != this.stoneRadius) stonesAround.clear();
    this.stones = stones;
    this.squareWidth = squareWidth;
    this.squareHeight = squareHeight;
    this.stoneRadius = stoneRadius;
  }

  /** Hides the glows and forgets the position, so they come back at full strength. */
  void reset() {
    active = false;
    position = null;
    firstSeen.clear();
    blooming = false;
  }

  /** Whether a glow was still blooming in this frame. */
  boolean isBlooming() {
    return blooming;
  }

  /**
   * Paints the glow on the disc of radius {@code radius} centred at ({@code centerX}, {@code
   * centerY}), right after the disc is filled; {@code hue} is the disc's hue.
   */
  void paintDisc(
      Graphics2D g,
      String coordinate,
      int centerX,
      int centerY,
      int radius,
      float hue,
      float strength) {
    if (!active || strength <= 0 || radius < 4) return;
    double grown = 1;
    if (animate && !snapPosition) {
      grown = bloom(firstSeen.computeIfAbsent(coordinate, key -> now), now);
      if (grown < 1) blooming = true;
    }
    float alpha = (float) (MAX_ALPHA * strength * grown);
    if (alpha < 0.004f) return;
    BufferedImage glow = sprite(hue, radius);
    int half = glow.getWidth() / 2;
    Optional<Shape> neighbours =
        stonesAround.computeIfAbsent(
            ((long) centerX << 32) | (centerY & 0xffffffffL),
            key -> stonesAround(coordinate, centerX, centerY, half));
    Composite previous = g.getComposite();
    Shape previousClip = g.getClip();
    if (neighbours.isPresent()) g.clip(neighbours.get());
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
    g.drawImage(glow, centerX - half, centerY - half, null);
    g.setComposite(previous);
    g.setClip(previousClip);
  }

  /**
   * The part of the glow's square that is not covered by a stone on one of the eight neighbouring
   * points, or empty when no neighbour has a stone.
   */
  Optional<Shape> stonesAround(String coordinate, int centerX, int centerY, int half) {
    Optional<int[]> point = Board.asCoordinates(coordinate);
    if (stones == null || !point.isPresent()) return Optional.empty();
    Area covered = null;
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        int x = point.get()[0] + dx;
        int y = point.get()[1] + dy;
        if ((dx == 0 && dy == 0) || !Board.isValid(x, y)) continue;
        int index = Board.getIndex(x, y);
        if (index < 0 || index >= stones.length || stones[index] == null) continue;
        if (stones[index].isEmpty()) continue;
        double stoneX = centerX + dx * squareWidth;
        double stoneY = centerY + dy * squareHeight;
        Area stone =
            new Area(
                new Ellipse2D.Double(
                    stoneX - stoneRadius - 0.5,
                    stoneY - stoneRadius - 0.5,
                    stoneRadius * 2 + 1,
                    stoneRadius * 2 + 1));
        if (covered == null) covered = stone;
        else covered.add(stone);
      }
    }
    if (covered == null) return Optional.empty();
    Area free = new Area(new Rectangle(centerX - half, centerY - half, half * 2 + 1, half * 2 + 1));
    free.subtract(covered);
    return Optional.of(free);
  }

  /** Asks for one more frame soon; frames stop by themselves once every glow has bloomed. */
  void requestFrame(Runnable repaint) {
    if (frameTimer == null) {
      frameTimer = new Timer(FRAME_MS, event -> repaint.run());
      frameTimer.setRepeats(false);
    }
    if (!frameTimer.isRunning()) frameTimer.start();
  }

  /** The glow picture for a hue and disc radius, made again only for a new hue step or size. */
  BufferedImage sprite(float hue, int radius) {
    int step = Math.floorMod(Math.round(hue * HUE_STEPS), HUE_STEPS);
    long key = ((long) step << 32) | (XianjingStyle.isOn() ? 1L << 31 : 0) | radius;
    BufferedImage sprite = sprites.get(key);
    if (sprite == null) {
      sprite = renderSprite(step / (float) HUE_STEPS, radius);
      sprites.put(key, sprite);
    }
    return sprite;
  }

  /** The halo outside a disc of this radius, in pixels. */
  static int halo(int radius) {
    return (int) Math.max(2, Math.min(7, Math.round(radius * HALO)));
  }

  /**
   * A ring of light for a disc: clear over the middle, rising to a vivid rim in the disc's hue at
   * its edge, then a halo in a lighter tint of the same hue (so it reads as light on wood rather
   * than as a drawn outline) that fades out within a few pixels.
   */
  static BufferedImage renderSprite(float hue, int radius) {
    int outer = radius + halo(radius);
    int size = outer * 2 + 1;
    BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
    Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      float edge = radius / (float) outer;
      float halo = 1f - edge;
      float[] stops = {
        0f, edge * 0.7f, edge * 0.9f, edge, edge + halo * 0.3f, edge + halo * 0.7f, 1f
      };
      float[] saturation = {0.3f, 0.3f, 0.5f, 0.8f, 0.7f, 0.65f, 0.65f};
      int[] alphas = {0, 0, 90, 255, 215, 90, 0};
      Color[] colors = new Color[stops.length];
      for (int i = 0; i < stops.length; i++) {
        Color tint = XianjingStyle.candidate(hue, saturation[i], 1f);
        colors[i] = new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), alphas[i]);
      }
      g.setPaint(
          new RadialGradientPaint(
              outer + 0.5f,
              outer + 0.5f,
              outer + 0.5f,
              stops,
              colors,
              MultipleGradientPaint.CycleMethod.NO_CYCLE));
      g.fillRect(0, 0, size, size);
    } finally {
      g.dispose();
    }
    return image;
  }
}
