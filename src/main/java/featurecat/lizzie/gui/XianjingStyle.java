package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Component;
import java.awt.Composite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The optional 仙境 (celestial) look: a Go room that looks out on a green valley. Rounded hills and a
 * river in warm morning mist lie behind the whole window, the panels are green lacquer that lets a
 * little of them through, text is the white of paper, and fresh green marks what can be pressed.
 * The board is the only wood. Calm and friendly: nothing near black, no jagged rock, no bare tree.
 * It is built on the dark (Apple-style) chrome, so everything that works there works here. While it
 * is off every method hands back the colour its caller already used, so the other looks stay
 * exactly as they were.
 */
public final class XianjingStyle {
  /** The switch in the ui section of config.txt. */
  public static final String CONFIG_KEY = "xianjing-style";

  static final String BACKDROP = "/assets/xianjing/misty-peaks.jpg";
  private static final Logger LOG = LoggerFactory.getLogger(XianjingStyle.class);

  /** Main text: paper, never pure white. */
  static final Color PAPER = new Color(246, 243, 232);

  /** Secondary text, still above 4.5:1 on every dark surface here. */
  static final Color PAPER_SOFT = new Color(210, 214, 198);

  /** Text of what cannot be pressed right now: quiet, but still there. */
  static final Color DISABLED = new Color(144, 154, 142);

  /** Dialog surfaces, and the toolbar strips when the painting is missing: green lacquer. */
  static final Color LACQUER = new Color(44, 65, 55);

  /** Menus, lists and fields: one step nearer than the dialog they open over. */
  static final Color LACQUER_RAISED = new Color(54, 77, 66);

  /** The selected row of a list or menu. */
  static final Color SELECTED = new Color(74, 107, 87);

  /** Resting, hovered and pressed keys: paper laid thinly over the lacquer. */
  static final Color KEY = new Color(246, 243, 232, 18);

  static final Color KEY_HOVER = new Color(246, 243, 232, 36);

  static final Color KEY_PRESSED = new Color(246, 243, 232, 56);

  /** Accent text and lines: light celadon. */
  static final Color CELADON = new Color(160, 224, 180);

  /** What can be pressed first: leaf green, under paper-white text. */
  static final Color JADE = new Color(66, 114, 72);

  static final Color JADE_HOVER = new Color(70, 118, 76);

  static final Color JADE_PRESSED = new Color(54, 95, 60);

  /** Destructive actions: the red of a seal stamp, readable as text on lacquer. */
  static final Color SEAL = new Color(248, 166, 144);

  /** The score line in the graph: brass beside the celadon win rate. */
  static final Color BRASS = new Color(242, 200, 112);

  static final Color HAIRLINE = new Color(246, 243, 232, 34);

  /** Outlines of fields, keys and pop-ups. */
  static final Color EDGE = new Color(246, 243, 232, 52);

  /** Chips under the graph's numbers. */
  static final Color CHIP = new Color(28, 41, 35, 226);

  /** Graph grid lines. */
  static final Color GRID = new Color(246, 243, 232, 58);

  /** The graph's own card: closed enough that no tree or ridge reads as a curve. */
  static final Color GRAPH = new Color(39, 57, 48, 246);

  /** Laid over the painting under the side panels: green, with the hills showing through. */
  static final Color VEIL = new Color(45, 66, 56, 212);

  /** Small labels over the board area need a nearly solid card. */
  static final Color LABEL_VEIL = new Color(40, 58, 49, 234);

  /** The toolbar strips: the painting shows faintly through the lacquer. */
  static final Color STRIP_VEIL = new Color(44, 65, 55, 220);

  /** The comment pane: mostly empty, so the hills stay visible under it. */
  static final Color COMMENT = new Color(45, 66, 56, 180);

  /** The win-rate bar: slate and shell, like the stones. */
  static final Color BAR_BLACK = new Color(24, 28, 25);

  static final Color BAR_WHITE = new Color(240, 236, 224);

  /** The comment pane of a theme that names no colour of its own. */
  private static final Color STOCK_COMMENT = new Color(0, 0, 0, 200);

  /** Scroll bars: the track and the handle on it. */
  static final Color TRACK = new Color(34, 49, 42);

  static final Color THUMB = new Color(128, 150, 134);

  /** Laid over the wood: the board stands in the same soft light as the room. */
  static final Color WOOD_SHADE = new Color(46, 28, 12, 16);

  /** How much lighter the dark chrome's black gets in this room. */
  private static final int GREEN_LIFT = 34;

  private static BufferedImage painting;
  private static volatile boolean paintingLoaded;
  private static BufferedImage windowCover;
  private static BufferedImage covered;
  private static Rectangle coveredPart;
  private static Rectangle coveredWindow;

  private XianjingStyle() {}

  /** Whether the look is switched on. */
  public static boolean isOn() {
    Config config = config();
    return config != null && config.xianjingStyle;
  }

  private static Config config() {
    return Lizzie.config;
  }

  /**
   * Whether the main window shows the painting: always in this look, and in every other look as
   * long as neither the theme nor the player chose a background. The panels that are black in every
   * look then take this room's green; toolbars, dialogs and the board keep the look's own colours.
   */
  static boolean showsValley() {
    Config config = config();
    return config != null && showsValley(config);
  }

  private static boolean showsValley(Config config) {
    return config.xianjingStyle || (config.theme != null && config.theme.usesStockBackground());
  }

  /**
   * A colour of the panels and windows that are dark in every look (opening explorer, study tools)
   * in this room's light, or {@code colour} itself while the painting does not show.
   */
  static Color room(Color colour) {
    return showsValley() ? toRoom(colour) : colour;
  }

  /**
   * The slate greys and teals of the dark chrome as green lacquer, paper and celadon; the darkest
   * greys come out a step lighter, as nothing here is near black. Any other hue is left alone.
   */
  static Color toRoom(Color colour) {
    float[] hsb = Color.RGBtoHSB(colour.getRed(), colour.getGreen(), colour.getBlue(), null);
    int spread =
        Math.max(colour.getRed(), Math.max(colour.getGreen(), colour.getBlue()))
            - Math.min(colour.getRed(), Math.min(colour.getGreen(), colour.getBlue()));
    if (spread <= 24) {
      double light =
          0.2126 * colour.getRed() + 0.7152 * colour.getGreen() + 0.0722 * colour.getBlue();
      double cool = 1 - light / 255;
      light += GREEN_LIFT * cool * cool;
      return new Color(
          clamp(light * (1.02 - 0.32 * cool)),
          clamp(light * (1.0 + 0.08 * cool)),
          clamp(light * (0.95 - 0.05 * cool)),
          colour.getAlpha());
    }
    if (hsb[0] > 0.40f && hsb[0] < 0.53f) {
      Color celadon = Color.getHSBColor(0.404f, hsb[1] * 0.45f, hsb[2] * 0.96f);
      return new Color(celadon.getRed(), celadon.getGreen(), celadon.getBlue(), colour.getAlpha());
    }
    return colour;
  }

  /**
   * A candidate's disc by its hue: the same hue as mineral pigment instead of neon while the look
   * is on, so the ranking still reads without shouting over the wood.
   */
  static Color candidate(float hue, float saturation, float brightness) {
    if (!isOn()) return Color.getHSBColor(hue, saturation, brightness);
    // Yellows keep more of their colour, or they sink into the wood.
    boolean likeWood = hue < 0.2f;
    return Color.getHSBColor(
        hue, saturation * (likeWood ? 0.9f : 0.62f), brightness * (likeWood ? 1f : 0.93f));
  }

  /** A move's dot in the game tree, toned the same way; {@code colour} itself while off. */
  static Color node(Color colour) {
    if (!isOn()) return colour;
    float[] hsb = Color.RGBtoHSB(colour.getRed(), colour.getGreen(), colour.getBlue(), null);
    if (hsb[1] < 0.3f) return colour;
    return Color.getHSBColor(hsb[0], hsb[1] * 0.62f, Math.min(hsb[2], 0.85f));
  }

  private static int clamp(double value) {
    return (int) Math.round(Math.max(0, Math.min(255, value)));
  }

  /**
   * {@code room} while the look is on, else {@code own}: for windows with a palette of their own.
   */
  static Color pick(Color own, Color room) {
    return isOn() ? room : own;
  }

  /** The panel veil, or {@code fallback} while the look is off. */
  static Color veil(Color fallback) {
    return showsValley() ? VEIL : fallback;
  }

  /** The veil behind a small label, or {@code fallback} while the look is off. */
  static Color labelVeil(Color fallback) {
    return showsValley() ? LABEL_VEIL : fallback;
  }

  /** Panel text, or {@code fallback} while the look is off. */
  static Color text(Color fallback) {
    return showsValley() ? PAPER : fallback;
  }

  /** Secondary panel text, or {@code fallback} while the look is off. */
  static Color softText(Color fallback) {
    return showsValley() ? PAPER_SOFT : fallback;
  }

  /** Value chips on the graph, or {@code fallback} while the look is off. */
  static Color chip(Color fallback) {
    return showsValley() ? CHIP : fallback;
  }

  /** Grid and guide lines on the graph, or {@code fallback} while the look is off. */
  static Color grid(Color fallback) {
    return showsValley() ? GRID : fallback;
  }

  /** A hairline edge, or {@code fallback} while the look is off. */
  static Color hairline(Color fallback) {
    return showsValley() ? HAIRLINE : fallback;
  }

  /** A plain table in the room's colours instead of the system's white. Nothing while off. */
  static void table(JTable table, JScrollPane pane) {
    if (!isOn()) return;
    table.setBackground(LACQUER_RAISED);
    table.setForeground(PAPER);
    table.setGridColor(HAIRLINE);
    table.setSelectionBackground(SELECTED);
    table.setSelectionForeground(PAPER);
    table.getTableHeader().setBackground(LACQUER);
    table.getTableHeader().setForeground(PAPER_SOFT);
    pane.getViewport().setBackground(LACQUER_RAISED);
    pane.setBorder(BorderFactory.createLineBorder(HAIRLINE));
  }

  /**
   * A disabled button's text in the dark: the plain look derives it from the button's fill, which
   * on lacquer leaves it invisible. False (and nothing painted) for an enabled button or while off.
   */
  static boolean paintDisabledText(
      Graphics g, AbstractButton button, Rectangle bounds, String text) {
    if (!isOn() || button.isEnabled()) return false;
    g.setColor(DISABLED);
    g.drawString(text, bounds.x, bounds.y + g.getFontMetrics().getAscent());
    return true;
  }

  /** A black disc for the side panels; on the lacquer it gets a hairline so it does not vanish. */
  static void blackDisc(Graphics2D g, int x, int y, int diameter) {
    g.fillOval(x, y, diameter, diameter);
    if (showsValley()) {
      Color previous = g.getColor();
      g.setColor(new Color(246, 243, 232, 84));
      g.drawOval(x, y, diameter - 1, diameter - 1);
      g.setColor(previous);
    }
  }

  /**
   * The engine notice button's fill in the 仙境 look (its text stays white), or null while the look
   * is off.
   */
  static Color notice(boolean enabled, boolean rollover) {
    if (!showsValley()) return null;
    if (!enabled) return new Color(62, 86, 74, 240);
    return rollover ? JADE_HOVER : JADE;
  }

  /**
   * Replaces the theme's panel colours while the look is on. Called from {@link
   * Config#readThemeVaule} after the theme's own values are read, so switching the look off and
   * reading the theme again brings every value back.
   */
  public static void overrideTheme(Config config) {
    if (config == null) {
      return;
    }
    if (showsValley(config)) {
      loadAhead();
    } else {
      forgetImages();
    }
    if (!config.xianjingStyle) {
      if (config.theme != null && config.theme.isBackgroundFiller()) {
        config.usePureBackground = false;
      }
      if (showsValley(config)) {
        config.commentFontColor = lifted(config.commentFontColor, Color.WHITE, PAPER);
        config.commentBackgroundColor =
            lifted(config.commentBackgroundColor, STOCK_COMMENT, COMMENT);
      }
      return;
    }
    config.usePureBackground = false;
    config.commentFontColor = PAPER;
    config.commentBackgroundColor = COMMENT;
    config.winrateLineColor = CELADON;
    config.scoreMeanLineColor = BRASS;
    config.winrateMissLineColor = new Color(136, 164, 146);
    config.blunderBarColor = new Color(190, 98, 78);
    config.commentNodeColor = CELADON;
  }

  /** Reads the painting off the event thread, so that the first window does not wait for it. */
  private static void loadAhead() {
    if (GraphicsEnvironment.isHeadless() || paintingLoaded) {
      return;
    }
    Thread loader = new Thread(XianjingStyle::painting, "valley-painting");
    loader.setDaemon(true);
    loader.start();
  }

  /** {@code room} in place of the stock colour; a colour the theme chose itself stays. */
  private static Color lifted(Color own, Color stock, Color room) {
    return stock.equals(own) ? room : own;
  }

  /**
   * The wallpaper of {@code panel} ({@code width} x {@code height}): its part of the painting as it
   * covers the whole window, so the panel and the toolbar strips show one continuous picture. While
   * the look is off (or when the painting cannot be read) it is {@code fallback}.
   */
  static synchronized BufferedImage wallpaper(
      BufferedImage fallback, Component panel, int width, int height) {
    if (!showsValley() || width <= 0 || height <= 0) {
      return fallback;
    }
    Window window = panel == null ? null : SwingUtilities.getWindowAncestor(panel);
    if (window == null || panel.getWidth() <= 0 || panel.getHeight() <= 0) {
      return cutout(fallback, new Rectangle(width, height), width, height);
    }
    // On a scaled screen the panel is drawn in the screen's own pixels, more than Swing counts.
    double sx = width / (double) panel.getWidth();
    double sy = height / (double) panel.getHeight();
    Point at = SwingUtilities.convertPoint(panel, 0, 0, window);
    Rectangle part =
        new Rectangle((int) Math.round(at.x * sx), (int) Math.round(at.y * sy), width, height);
    return cutout(
        fallback,
        part,
        Math.max(part.x + width, (int) Math.round(window.getWidth() * sx)),
        Math.max(part.y + height, (int) Math.round(window.getHeight() * sy)));
  }

  /** {@code part} of the painting as it covers a window of this size, kept until it changes. */
  static synchronized BufferedImage cutout(
      BufferedImage fallback, Rectangle part, int windowWidth, int windowHeight) {
    Rectangle window = new Rectangle(windowWidth, windowHeight);
    if (covered != null && part.equals(coveredPart) && window.equals(coveredWindow)) {
      return covered;
    }
    BufferedImage source = painting();
    if (source == null) {
      return fallback;
    }
    boolean kept =
        windowCover != null
            && windowCover.getWidth() == windowWidth
            && windowCover.getHeight() == windowHeight;
    BufferedImage full = kept ? windowCover : cover(source, windowWidth, windowHeight);
    BufferedImage image = new BufferedImage(part.width, part.height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    try {
      g.drawImage(full, -part.x, -part.y, null);
    } finally {
      g.dispose();
    }
    covered = image;
    coveredPart = part;
    coveredWindow = window;
    return covered;
  }

  /**
   * Lets go of the painting and its window-sized copies (tens of megabytes on a large screen) once
   * they are not shown; they are made again when needed.
   */
  static synchronized void forgetImages() {
    painting = null;
    paintingLoaded = false;
    windowCover = null;
    covered = null;
    coveredPart = null;
    coveredWindow = null;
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
   * A toolbar strip: its part of the window's painting under dark lacquer, with one hairline toward
   * the board.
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
      g.setColor(full != null ? STRIP_VEIL : LACQUER);
      g.fillRect(0, 0, width, height);
      g.setColor(HAIRLINE);
      g.drawLine(0, top ? height - 1 : 0, width, top ? height - 1 : 0);
    } finally {
      g.dispose();
    }
  }

  /**
   * Sets the board into the room: a little shade over the wood, a thin band around it cleared so
   * the window's painting shows there, and one dark line where the wood starts. Nothing while the
   * look is off.
   */
  static void frameBoard(Graphics2D g, int width, int height) {
    if (!isOn() || width < 120 || height < 120) {
      return;
    }
    int band = boardBand(width, height);
    shadeWood(g, width, height);
    Composite previous = g.getComposite();
    g.setComposite(AlphaComposite.Clear);
    g.fillRect(0, 0, width, band);
    g.fillRect(0, height - band, width, band);
    g.fillRect(0, band, band, height - 2 * band);
    g.fillRect(width - band, band, band, height - 2 * band);
    g.setComposite(previous);
    g.setColor(new Color(20, 12, 4, 120));
    g.drawRect(band, band, width - 2 * band - 1, height - 2 * band - 1);
  }

  /** The soft shade over a board's wood. Nothing while the look is off. */
  static void shadeWood(Graphics2D g, int width, int height) {
    if (!isOn()) return;
    g.setColor(WOOD_SHADE);
    g.fillRect(0, 0, width, height);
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
      return intRgb(ImageIO.read(in));
    } catch (IOException | RuntimeException e) {
      LOG.warn("Could not read the 仙境 painting", e);
      return null;
    }
  }

  /** One int per pixel: Java2D scales the decoder's byte layout several times slower. */
  private static BufferedImage intRgb(BufferedImage decoded) {
    if (decoded == null) return null;
    BufferedImage image =
        new BufferedImage(decoded.getWidth(), decoded.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.drawImage(decoded, 0, 0, null);
    g.dispose();
    return image;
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
      // Runs at every step while the window is dragged larger; the mist hides what bicubic would
      // add.
      g.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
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
