package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The optional 仙境 (celestial realm) look: a painted sea of clouds behind the window, misty white
 * panels with ink-blue text, and one calm azure for what can be pressed. It is built on the light
 * (classic) chrome, so everything that works there works here. While it is off every method hands
 * back the colour its caller already used, so the other looks stay exactly as they were.
 */
public final class XianjingStyle {
  /** The switch in the ui section of config.txt. */
  public static final String CONFIG_KEY = "xianjing-style";

  static final String BACKDROP = "/assets/xianjing/cloud-sea.jpg";
  private static final Logger LOG = LoggerFactory.getLogger(XianjingStyle.class);

  /** Main text: ink with a little blue in it, never pure black on the mist. */
  static final Color INK = new Color(31, 49, 71);

  /** Secondary text, still above 4.5:1 on the mist. */
  static final Color INK_SOFT = new Color(72, 90, 113);

  /** Toolbar strips and dialog surfaces. */
  static final Color MIST = new Color(247, 250, 253);

  /** Menus, fields and resting buttons. */
  static final Color CLOUD = Color.WHITE;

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
  static final Color GRID = new Color(31, 49, 71, 58);

  /** The graph's own card over the painting. */
  static final Color GRAPH = new Color(249, 251, 254, 214);

  /** Laid over the painting under every side panel, so text sits on calm mist. */
  static final Color VEIL = new Color(249, 251, 254, 200);

  /** Small labels over the board area need a nearly solid card. */
  static final Color LABEL_VEIL = new Color(249, 251, 254, 228);

  private static BufferedImage painting;
  private static boolean paintingLoaded;
  private static BufferedImage covered;

  private XianjingStyle() {}

  /** Whether the look is switched on. */
  public static boolean isOn() {
    Config config = Lizzie.config;
    return config != null && config.xianjingStyle;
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

  /** Gain and loss colours deep enough for the mist, or {@code fallback} while off. */
  static Color change(boolean gain, Color fallback) {
    if (!isOn()) return fallback;
    return gain ? new Color(38, 120, 82) : SEAL;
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
    config.commentBackgroundColor = new Color(249, 251, 254, 214);
    config.winrateLineColor = AZURE;
    config.scoreMeanLineColor = GOLD;
    config.winrateMissLineColor = new Color(120, 150, 186);
    config.blunderBarColor = new Color(214, 128, 110);
    config.commentNodeColor = AZURE;
  }

  /**
   * The window's wallpaper: the painting scaled to cover {@code width} x {@code height}, or {@code
   * fallback} while the look is off (or when the painting cannot be read).
   */
  static synchronized BufferedImage wallpaper(BufferedImage fallback, int width, int height) {
    if (!isOn() || width <= 0 || height <= 0) {
      return fallback;
    }
    if (covered != null && covered.getWidth() == width && covered.getHeight() == height) {
      return covered;
    }
    BufferedImage source = painting();
    if (source == null) {
      return fallback;
    }
    covered = cover(source, width, height);
    return covered;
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
