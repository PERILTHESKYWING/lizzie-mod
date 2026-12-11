package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The optional 仙境 (celestial realm) look: a painted lake under a blue sky, misty peaks and pines
 * behind the window, misty white panels with ink-blue text, and one calm azure for what can be
 * pressed. It is built on the light (classic) chrome, so everything that works there works here.
 * While it is off every method hands back the colour its caller already used, so the other looks
 * stay exactly as they were.
 */
public final class XianjingStyle {
  /** The switch in the ui section of config.txt. */
  public static final String CONFIG_KEY = "xianjing-style";

  static final String BACKDROP = "/assets/xianjing/lake-sky.jpg";
  private static final Logger LOG = LoggerFactory.getLogger(XianjingStyle.class);

  /** Main text: ink with a little blue in it, never pure black on the mist. */
  static final Color INK = new Color(31, 49, 71);

  /** Secondary text, still above 4.5:1 on the mist. */
  static final Color INK_SOFT = new Color(56, 72, 94);

  /** Toolbar strips and dialog surfaces. */
  static final Color MIST = new Color(247, 250, 253);

  /** Menus, fields and resting buttons. */
  static final Color CLOUD = Color.WHITE;

  /** Resting keys (secondary buttons): a pale sky between the mist and the selection. */
  static final Color KEY = new Color(236, 243, 250);

  /** Selection and hover. */
  static final Color SKY = new Color(222, 234, 247);

  /** Pressed. */
  static final Color SKY_DEEP = new Color(204, 222, 242);

  /** What can be pressed first (primary buttons, accents, the win-rate line). */
  static final Color AZURE = new Color(58, 108, 162);

  static final Color AZURE_DEEP = new Color(46, 90, 138);

  /** Destructive actions: the red of a seal stamp. */
  static final Color SEAL = new Color(172, 72, 56);

  /** The score line in the graph: old gold beside the azure win rate. */
  static final Color GOLD = new Color(168, 130, 66);

  static final Color HAIRLINE = new Color(31, 49, 71, 38);

  /** Graph chips keep their white text on ink. */
  static final Color CHIP = new Color(31, 49, 71, 218);

  /** Graph grid lines. */
  static final Color GRID = new Color(31, 49, 71, 72);

  /**
   * The graph's own card over the painting: nearly solid, so thin curves never cross the painting's
   * trees and shadows (XIAO found the curves hard to read over a lighter card).
   */
  static final Color GRAPH = new Color(248, 250, 253, 244);

  /**
   * Laid over the painting under every side panel: the painting only tints it, text sits on even
   * mist.
   */
  static final Color VEIL = new Color(246, 249, 253, 234);

  /** Small labels over the board area need a nearly solid card. */
  static final Color LABEL_VEIL = new Color(250, 252, 254, 246);

  /** The toolbar strips: the painting shows through this much mist. */
  static final Color STRIP_VEIL = new Color(247, 250, 253, 212);

  /** The win-rate curve and the score curve on the light graph card. */
  static final Color LINE_BLUE = new Color(28, 84, 152);

  static final Color LINE_AMBER = new Color(138, 84, 14);

  /** The thinnest graph curve while on: a 1 px curve washes out to a pale line on the mist. */
  static final float MIN_CURVE = 1.6f;

  /** The comment pane: as calm as the other panels. */
  static final Color COMMENT = new Color(246, 249, 253, 236);

  /** The win-rate bar: Black's share in slate ink, White's in mist. */
  static final Color BAR_BLACK = new Color(50, 80, 122);

  static final Color BAR_WHITE = new Color(250, 252, 255);

  /** The darkest the mist under the variation tree gets: {@link #VEIL} over black. */
  static final Color NODE_PANE = new Color(225, 228, 232);

  static final double NODE_CONTRAST = 3.0;

  /** Laid over the wood so the board sits in the same light as the painting. */
  static final Color WOOD_MIST = new Color(248, 244, 236, 46);

  private static BufferedImage painting;
  private static boolean paintingLoaded;
  private static BufferedImage windowCover;
  private static BufferedImage covered;
  private static Point coveredAt;

  private XianjingStyle() {}

  /** Whether the look is switched on. */
  public static boolean isOn() {
    Config config = Lizzie.config;
    return config != null && config.xianjingStyle;
  }

  /** A graph curve's width: never thinner than {@link #MIN_CURVE} while on. */
  static float curveWidth(float width) {
    return isOn() ? Math.max(width, MIN_CURVE) : width;
  }

  /** The panel veil, or {@code fallback} while the look is off. */
  static Color veil(Color fallback) {
    return isOn() ? VEIL : fallback;
  }

  /** The veil behind a small label, or {@code fallback} while the look is off. */
  static Color labelVeil(Color fallback) {
    return isOn() ? LABEL_VEIL : fallback;
  }

  /** Panel text, or {@code fallback} while the look is off. */
  static Color text(Color fallback) {
    return isOn() ? INK : fallback;
  }

  /** Secondary panel text, or {@code fallback} while the look is off. */
  static Color softText(Color fallback) {
    return isOn() ? INK_SOFT : fallback;
  }

  /** Value chips on the graph: ink-blue under white text, or {@code fallback} while off. */
  static Color chip(Color fallback) {
    return isOn() ? CHIP : fallback;
  }

  /** Grid and guide lines on the graph, or {@code fallback} while the look is off. */
  static Color grid(Color fallback) {
    return isOn() ? GRID : fallback;
  }

  /** A hairline edge, or {@code fallback} while the look is off. */
  static Color hairline(Color fallback) {
    return isOn() ? HAIRLINE : fallback;
  }

  /** A white disc for the side panels; on the mist it gets a hairline so it does not vanish. */
  static void whiteDisc(Graphics2D g, int x, int y, int diameter) {
    g.fillOval(x, y, diameter, diameter);
    if (isOn()) {
      Color previous = g.getColor();
      g.setColor(new Color(31, 49, 71, 90));
      g.drawOval(x, y, diameter - 1, diameter - 1);
      g.setColor(previous);
    }
  }

  /**
   * The engine notice button's fill in the 仙境 look (deep azure, its text stays white), or null
   * while the look is off.
   */
  static Color notice(boolean enabled, boolean rollover) {
    if (!isOn()) return null;
    if (!enabled) return new Color(110, 132, 158);
    return rollover ? AZURE_DEEP : AZURE;
  }

  /** Gain and loss colours deep enough for the mist, or {@code fallback} while off. */
  static Color change(boolean gain, Color fallback) {
    if (!isOn()) return fallback;
    return gain ? new Color(22, 92, 58) : SEAL;
  }

  /**
   * A variation-tree node colour with its own hue, made just deep enough to read on the mist (3:1,
   * the WCAG minimum for graphics), or {@code colour} itself while the look is off. The node
   * colours were chosen for a dark pane: bright green, yellow and white dots vanished on the light
   * one.
   */
  static Color node(Color colour) {
    if (!isOn() || contrast(colour, NODE_PANE) >= NODE_CONTRAST) return colour;
    float low = 0f;
    float high = 1f;
    for (int i = 0; i < 12; i++) {
      float mid = (low + high) / 2;
      if (contrast(scaled(colour, mid), NODE_PANE) >= NODE_CONTRAST) low = mid;
      else high = mid;
    }
    return scaled(colour, low);
  }

  private static Color scaled(Color colour, float factor) {
    return new Color(
        Math.round(colour.getRed() * factor),
        Math.round(colour.getGreen() * factor),
        Math.round(colour.getBlue() * factor),
        colour.getAlpha());
  }

  static double contrast(Color a, Color b) {
    double la = luminance(a);
    double lb = luminance(b);
    return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
  }

  private static double luminance(Color c) {
    return 0.2126 * channel(c.getRed())
        + 0.7152 * channel(c.getGreen())
        + 0.0722 * channel(c.getBlue());
  }

  private static double channel(int value) {
    double v = value / 255.0;
    return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
  }

  /**
   * Replaces the theme's panel colours while the look is on. Called from {@link
   * Config#readThemeVaule} after the theme's own values are read, so switching the look off and
   * reading the theme again brings every value back.
   */
  public static void overrideTheme(Config config) {
    if (config == null || !config.xianjingStyle) {
      return;
    }
    config.usePureBackground = false;
    config.commentFontColor = INK;
    config.commentBackgroundColor = COMMENT;
    config.winrateLineColor = LINE_BLUE;
    config.scoreMeanLineColor = LINE_AMBER;
    config.winrateMissLineColor = new Color(98, 130, 172);
    config.blunderBarColor = new Color(214, 128, 110);
    config.commentNodeColor = AZURE;
  }

  /**
   * The wallpaper of {@code panel} ({@code width} x {@code height}): its part of the painting as it
   * covers the whole window, so the panel and the toolbar strips show one continuous picture. While
   * the look is off (or when the painting cannot be read) it is {@code fallback}.
   */
  static synchronized BufferedImage wallpaper(
      BufferedImage fallback, Component panel, int width, int height) {
    if (!isOn() || width <= 0 || height <= 0) {
      return fallback;
    }
    Window window = panel == null ? null : SwingUtilities.getWindowAncestor(panel);
    Point at = window == null ? new Point() : SwingUtilities.convertPoint(panel, 0, 0, window);
    BufferedImage full =
        window == null
            ? windowCover(width, height)
            : windowCover(Math.max(width, window.getWidth()), Math.max(height, window.getHeight()));
    if (full == null) {
      return fallback;
    }
    if (covered != null
        && covered.getWidth() == width
        && covered.getHeight() == height
        && at.equals(coveredAt)) {
      return covered;
    }
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.drawImage(full, -at.x, -at.y, null);
    } finally {
      g.dispose();
    }
    covered = image;
    coveredAt = at;
    return covered;
  }

  /**
   * Lets go of the painting and its window-sized copies (tens of megabytes on a large screen) once
   * the look is off; they are made again when it is turned back on.
   */
  static synchronized void forgetImages() {
    painting = null;
    paintingLoaded = false;
    windowCover = null;
    covered = null;
    coveredAt = null;
  }

  /** The painting scaled to cover a window of this size; null when it cannot be read. */
  static synchronized BufferedImage windowCover(int width, int height) {
    if (windowCover != null
        && windowCover.getWidth() == width
        && windowCover.getHeight() == height) {
      return windowCover;
    }
    BufferedImage source = painting();
    if (source == null || width <= 0 || height <= 0) {
      return null;
    }
    windowCover = cover(source, width, height);
    return windowCover;
  }

  /**
   * A toolbar strip: its part of the window's painting under a sheet of mist, with one hairline
   * toward the board.
   */
  static void paintStrip(Graphics2D graphics, Component strip, boolean top) {
    int width = strip.getWidth();
    int height = strip.getHeight();
    if (width <= 0 || height <= 0) {
      return;
    }
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      Window window = SwingUtilities.getWindowAncestor(strip);
      BufferedImage full =
          window == null ? null : windowCover(window.getWidth(), window.getHeight());
      if (full != null) {
        Point at = SwingUtilities.convertPoint(strip, 0, 0, window);
        g.clipRect(0, 0, width, height);
        g.drawImage(full, -at.x, -at.y, null);
      }
      g.setColor(full != null ? STRIP_VEIL : MIST);
      g.fillRect(0, 0, width, height);
      g.setColor(HAIRLINE);
      g.drawLine(0, top ? height - 1 : 0, width, top ? height - 1 : 0);
    } finally {
      g.dispose();
    }
  }

  /**
   * Lets the board float on the painting: a breath of mist over the wood, a thin band around it
   * cleared so the window's painting shows there, and one hairline where the wood starts. Nothing
   * while the look is off.
   */
  static void frameBoard(Graphics2D g, int width, int height) {
    if (!isOn() || width < 120 || height < 120) {
      return;
    }
    int band = boardBand(width, height);
    // A breath of mist over the wood: orange kaya reads as honey kaya beside the sky.
    g.setColor(WOOD_MIST);
    g.fillRect(0, 0, width, height);
    Composite previous = g.getComposite();
    g.setComposite(AlphaComposite.Clear);
    g.fillRect(0, 0, width, band);
    g.fillRect(0, height - band, width, band);
    g.fillRect(0, band, band, height - 2 * band);
    g.fillRect(width - band, band, band, height - 2 * band);
    g.setComposite(previous);
    g.setColor(new Color(31, 49, 71, 72));
    g.drawRect(band, band, width - 2 * band - 1, height - 2 * band - 1);
  }

  /** The width of that band: 6 px on a normal board, never more than 1/120 of the board. */
  static int boardBand(int width, int height) {
    return Math.max(3, Math.min(6, Math.min(width, height) / 120));
  }

  static synchronized BufferedImage painting() {
    if (!paintingLoaded) {
      paintingLoaded = true;
      painting = load();
    }
    return painting;
  }

  private static BufferedImage load() {
    try (InputStream in = XianjingStyle.class.getResourceAsStream(BACKDROP)) {
      if (in == null) {
        LOG.warn("The 仙境 painting {} is missing", BACKDROP);
        return null;
      }
      return ImageIO.read(in);
    } catch (IOException | RuntimeException e) {
      LOG.warn("Could not read the 仙境 painting", e);
      return null;
    }
  }

  /** {@code source} scaled to cover the size, centred, keeping its proportions. */
  static BufferedImage cover(BufferedImage source, int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      double scale =
          Math.max(width / (double) source.getWidth(), height / (double) source.getHeight());
      int drawnWidth = (int) Math.ceil(source.getWidth() * scale);
      int drawnHeight = (int) Math.ceil(source.getHeight() * scale);
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(
          source,
          (width - drawnWidth) / 2,
          (height - drawnHeight) / 2,
          drawnWidth,
          drawnHeight,
          null);
    } finally {
      g.dispose();
    }
    return image;
  }
}
