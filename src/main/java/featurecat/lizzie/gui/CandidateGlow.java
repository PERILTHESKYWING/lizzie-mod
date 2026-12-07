package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.swing.Timer;

/**
 * A soft aqua light on the board under each candidate move, brighter the more the network's policy
 * likes the move. The disc colour already shows how much the search read a move; the light shows
 * the network's first impression, so a bright light around a pale disc is a move that looked
 * natural but did not hold up, and a strong disc without light is a surprising move the search
 * found.
 *
 * <p>The light is painted before the stones, so neighbouring stones cover it like real light on a
 * board, and nothing lies over the numbers on a candidate. The light picture is made once per size
 * and only blended afterwards.
 *
 * <p>A candidate that appears blooms in over {@link #BLOOM_NANOS}. While the user steps through the
 * game faster than {@link #FAST_STEP_NANOS} per move, lights show at full strength at once, so
 * quick stepping neither waits for nor repaints an animation.
 */
final class CandidateGlow {
  static final long BLOOM_NANOS = 280_000_000L;
  static final long FAST_STEP_NANOS = 160_000_000L;

  /** The light's colour at its core and at its rim: one hue, apart from the discs' colours. */
  static final Color LIGHT = new Color(150, 240, 255);

  static final Color LIGHT_RIM = new Color(0, 196, 236);

  /** Opacity of the brightest light. */
  static final float MAX_ALPHA = 0.9f;

  /** The faintest glow a candidate with a real policy prior gets. */
  static final float MIN_STRENGTH = 0.09f;

  /** Light radius in board squares, from the candidate's centre. */
  static final double RADIUS_SQUARES = 1.32;

  /** Frame interval while a light blooms. */
  static final int FRAME_MS = 15;

  private BufferedImage sprite;
  private Object position;
  private long positionSince = Long.MIN_VALUE;
  private boolean snapPosition = true;
  private final Map<String, Long> firstSeen = new HashMap<>();
  private boolean blooming;
  private Timer frameTimer;

  /**
   * How strongly a move glows, 0 to 1, from its policy prior in percent. Policy has a long tail, so
   * the scale is logarithmic: 50% or more is full strength, 5% about two thirds, 1% about a third.
   * Any move above 0.1% keeps a faint {@link #MIN_STRENGTH}, so a weak glow never looks missing.
   */
  static float strength(double policyPercent) {
    if (!(policyPercent > 0.1)) return 0f;
    double s = (Math.log10(policyPercent) + 1) / 2.7;
    return (float) Math.max(MIN_STRENGTH, Math.min(1, s));
  }

  /** Ease-out cubic: quick at first, settling softly. */
  static double easeOut(double t) {
    double inverse = 1 - Math.max(0, Math.min(1, t));
    return 1 - inverse * inverse * inverse;
  }

  /** How far a light first seen at {@code seenAt} has bloomed at {@code now}, 0 to 1. */
  static double bloom(long seenAt, long now) {
    return easeOut((now - seenAt) / (double) BLOOM_NANOS);
  }

  /** Whether the board shows {@code move} with a disc (searched, and within a suggestion limit). */
  static boolean hasDisc(MoveData move, int suggestionLimit) {
    if (move.playouts <= 0) return false;
    return suggestionLimit <= 0 || move.order + 1 <= suggestionLimit || move.lastTimeUnlimited;
  }

  /**
   * Remembers which position is shown. A new position restarts the bloom, unless it came so soon
   * after the previous one that the user is stepping quickly, or the lights were hidden before.
   */
  void showPosition(Object positionKey, long now) {
    if (positionKey == position) return;
    snapPosition = position == null || now - positionSince < FAST_STEP_NANOS;
    position = positionKey;
    positionSince = now;
    firstSeen.clear();
  }

  /** Whether a light was still blooming in the last {@link #paint}, so another frame is due. */
  boolean isBlooming() {
    return blooming;
  }

  /** Forgets the shown position, so lights come back at full strength once shown again. */
  void reset() {
    position = null;
    firstSeen.clear();
    blooming = false;
  }

  /**
   * Paints the lights of the candidates that have a disc. The origin is the centre of the top-left
   * intersection.
   */
  void paint(
      Graphics2D g,
      List<MoveData> moves,
      int suggestionLimit,
      int originX,
      int originY,
      int squareWidth,
      int squareHeight,
      boolean animate,
      long now) {
    blooming = false;
    if (moves == null || moves.isEmpty() || Math.min(squareWidth, squareHeight) < 6) return;
    int radius = (int) Math.round(Math.min(squareWidth, squareHeight) * RADIUS_SQUARES);
    BufferedImage light = sprite(radius);
    Composite previousComposite = g.getComposite();
    try {
      for (MoveData move : moves) {
        float strength = strength(move.policy);
        if (strength <= 0 || !hasDisc(move, suggestionLimit)) continue;
        Optional<int[]> coords = Board.asCoordinates(move.coordinate);
        if (!coords.isPresent()) continue;
        double grown = 1;
        if (animate && !snapPosition) {
          grown = bloom(firstSeen.computeIfAbsent(move.coordinate, key -> now), now);
          if (grown < 1) blooming = true;
        }
        float alpha = (float) (MAX_ALPHA * strength * grown);
        if (alpha < 0.004f) continue;
        int centerX = originX + squareWidth * coords.get()[0];
        int centerY = originY + squareHeight * coords.get()[1];
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        g.drawImage(light, centerX - radius, centerY - radius, null);
      }
    } finally {
      g.setComposite(previousComposite);
    }
  }

  /** Asks for one more frame soon while a light is blooming; frames stop by themselves after. */
  void requestFrame(Runnable repaint) {
    if (!blooming) return;
    if (frameTimer == null) {
      frameTimer = new Timer(FRAME_MS, event -> repaint.run());
      frameTimer.setRepeats(false);
    }
    if (!frameTimer.isRunning()) frameTimer.start();
  }

  /** The light picture for {@code radius}, made again only when the board is resized. */
  BufferedImage sprite(int radius) {
    if (sprite == null || sprite.getWidth() != radius * 2 + 1) {
      sprite = renderSprite(LIGHT, LIGHT_RIM, radius);
    }
    return sprite;
  }

  /**
   * A round light: solid where the disc covers it, then a soft falloff to nothing at the edge,
   * shading from a pale core to a saturated rim so it still reads as light on pale wood.
   */
  static BufferedImage renderSprite(Color light, Color rim, int radius) {
    int size = radius * 2 + 1;
    BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB_PRE);
    Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      float[] stops = {0f, 0.36f, 0.5f, 0.7f, 0.86f, 1f};
      int[] alphas = {255, 245, 185, 80, 22, 0};
      float[] rimShare = {0f, 0.2f, 0.6f, 1f, 1f, 1f};
      Color[] colors = new Color[stops.length];
      for (int i = 0; i < stops.length; i++) {
        colors[i] = mix(light, rim, rimShare[i], alphas[i]);
      }
      g.setPaint(
          new RadialGradientPaint(
              radius + 0.5f,
              radius + 0.5f,
              radius + 0.5f,
              stops,
              colors,
              MultipleGradientPaint.CycleMethod.NO_CYCLE));
      g.fillRect(0, 0, size, size);
    } finally {
      g.dispose();
    }
    return image;
  }

  private static Color mix(Color a, Color b, float share, int alpha) {
    return new Color(
        Math.round(a.getRed() + (b.getRed() - a.getRed()) * share),
        Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * share),
        Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * share),
        alpha);
  }
}
