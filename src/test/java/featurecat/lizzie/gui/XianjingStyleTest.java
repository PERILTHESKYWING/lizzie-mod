package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JPanel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XianjingStyleTest {
  @TempDir Path tempDir;
  private Config previous;
  private Config config;

  @BeforeEach
  void setUp() {
    previous = Lizzie.config;
    config = ConfigTestHelper.createForTests(tempDir);
    config.uiConfig = new JSONObject();
    Lizzie.config = config;
  }

  @AfterEach
  void tearDown() {
    Lizzie.config = previous;
  }

  @Test
  void offHandsBackEveryCallersOwnColour() {
    config.xianjingStyle = false;
    Color mine = new Color(1, 2, 3, 4);
    assertSame(mine, XianjingStyle.veil(mine));
    assertSame(mine, XianjingStyle.labelVeil(mine));
    assertSame(mine, XianjingStyle.text(mine));
    assertSame(mine, XianjingStyle.softText(mine));
    assertSame(mine, XianjingStyle.chip(mine));
    assertSame(mine, XianjingStyle.grid(mine));
    assertSame(mine, XianjingStyle.hairline(mine));
    assertSame(mine, XianjingStyle.change(true, mine));
    assertNull(XianjingStyle.notice(true, false));
    BufferedImage theme = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    assertSame(theme, XianjingStyle.wallpaper(theme, null, 300, 200));
  }

  @Test
  void onSwapsInTheMistPalette() {
    config.xianjingStyle = true;
    Color mine = Color.WHITE;
    assertEquals(XianjingStyle.VEIL, XianjingStyle.veil(mine));
    assertEquals(XianjingStyle.INK, XianjingStyle.text(mine));
    assertEquals(XianjingStyle.CHIP, XianjingStyle.chip(mine));
    assertEquals(XianjingStyle.AZURE, XianjingStyle.notice(true, false));
    BufferedImage theme = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    BufferedImage wallpaper = XianjingStyle.wallpaper(theme, null, 300, 200);
    assertNotSame(theme, wallpaper);
    assertEquals(300, wallpaper.getWidth());
    assertEquals(200, wallpaper.getHeight());
  }

  @Test
  void themeColoursAreReplacedOnlyWhileOn() {
    config.usePureBackground = true;
    config.commentFontColor = Color.WHITE;
    config.winrateLineColor = Color.CYAN;
    config.xianjingStyle = false;
    XianjingStyle.overrideTheme(config);
    assertTrue(config.usePureBackground);
    assertEquals(Color.WHITE, config.commentFontColor);

    config.xianjingStyle = true;
    XianjingStyle.overrideTheme(config);
    assertFalse(config.usePureBackground, "the painting replaces a plain background");
    assertEquals(XianjingStyle.INK, config.commentFontColor);
    assertEquals(XianjingStyle.LINE_BLUE, config.winrateLineColor);
    assertEquals(XianjingStyle.LINE_AMBER, config.scoreMeanLineColor);
  }

  @Test
  void thePaintingShipsAndCoversAnyWindow() {
    BufferedImage painting = XianjingStyle.painting();
    assertNotNull(painting, XianjingStyle.BACKDROP + " must be in the jar");
    BufferedImage tall = XianjingStyle.cover(painting, 300, 900);
    assertEquals(300, tall.getWidth());
    assertEquals(900, tall.getHeight());
    // Covered, not letterboxed: the corners hold the painting, not black bars.
    assertTrue((tall.getRGB(0, 0) & 0xFFFFFF) != 0);
    assertTrue((tall.getRGB(299, 899) & 0xFFFFFF) != 0);
  }

  @Test
  void textStaysReadableOnTheMistOverAnyPainting() {
    for (Color under : new Color[] {Color.WHITE, new Color(40, 70, 60), new Color(120, 150, 190)}) {
      Color panel = over(XianjingStyle.VEIL, under);
      assertTrue(contrast(XianjingStyle.INK, panel) >= 7, "ink on " + panel);
      assertTrue(contrast(XianjingStyle.INK_SOFT, panel) >= 4.5, "soft ink on " + panel);
    }
    assertTrue(contrast(Color.WHITE, XianjingStyle.AZURE) >= 4.5, "white on azure keys");
    assertTrue(contrast(Color.WHITE, over(XianjingStyle.CHIP, Color.WHITE)) >= 7, "graph chips");
  }

  @Test
  void dataSurfacesHideThePaintingAndCurvesStandOut() {
    Color[] darkest = {Color.BLACK, new Color(40, 70, 60)};
    for (Color under : darkest) {
      // The painting may only tint a panel: at most 24 levels between its darkest and lightest
      // spots under the veil, 12 under the graph, so thin text and curves never cross a tree.
      assertTrue(spread(XianjingStyle.VEIL, under) <= 24, "veil over " + under);
      assertTrue(spread(XianjingStyle.GRAPH, under) <= 12, "graph over " + under);
      assertTrue(spread(XianjingStyle.COMMENT, under) <= 24, "comments over " + under);
      Color graph = over(XianjingStyle.GRAPH, under);
      assertTrue(contrast(XianjingStyle.LINE_BLUE, graph) >= 6, "win-rate curve on " + graph);
      assertTrue(contrast(XianjingStyle.LINE_AMBER, graph) >= 4.5, "score curve on " + graph);
      assertTrue(contrast(XianjingStyle.INK_SOFT, over(XianjingStyle.VEIL, under)) >= 7);
    }
  }

  @Test
  void thinGraphCurvesAreThickenedOnlyWhileOn() {
    config.xianjingStyle = false;
    assertEquals(1.0f, XianjingStyle.curveWidth(1.0f));
    config.xianjingStyle = true;
    assertEquals(XianjingStyle.MIN_CURVE, XianjingStyle.curveWidth(1.0f));
    assertEquals(2.5f, XianjingStyle.curveWidth(2.5f));
  }

  @Test
  void treeNodeColoursKeepTheirHueButReadOnTheMist() {
    Color[] nodes = {
      Color.WHITE,
      new Color(0, 220, 0),
      new Color(180, 180, 0),
      new Color(140, 202, 34),
      new Color(0, 210, 210),
      new Color(200, 140, 50),
      new Color(208, 16, 19)
    };
    Color pane = over(XianjingStyle.VEIL, Color.BLACK);
    for (Color node : nodes) {
      config.xianjingStyle = false;
      assertEquals(node, XianjingStyle.node(node));
      config.xianjingStyle = true;
      Color shown = XianjingStyle.node(node);
      assertTrue(contrast(shown, pane) >= 3, node + " shown as " + shown);
      assertTrue(contrast(shown, pane) < 3.3 || shown.equals(node), "only as deep as needed");
      float[] before = Color.RGBtoHSB(node.getRed(), node.getGreen(), node.getBlue(), null);
      float[] after = Color.RGBtoHSB(shown.getRed(), shown.getGreen(), shown.getBlue(), null);
      assertEquals(before[0], after[0], 0.02f, "hue of " + node);
    }
    Color red = new Color(208, 16, 19);
    assertEquals(red, XianjingStyle.node(red), "deep enough already");
  }

  private static int spread(Color veil, Color under) {
    Color light = over(veil, Color.WHITE);
    Color dark = over(veil, under);
    return Math.max(
        light.getRed() - dark.getRed(),
        Math.max(light.getGreen() - dark.getGreen(), light.getBlue() - dark.getBlue()));
  }

  @Test
  void theBoardFloatsOnAThinBandOnlyWhileOn() {
    BufferedImage board = woodenBoard(600);
    config.xianjingStyle = false;
    XianjingStyle.frameBoard(board.createGraphics(), 600, 600);
    assertEquals(0xFF, board.getRGB(1, 1) >>> 24, "off: the wood is untouched");

    board = woodenBoard(600);
    config.xianjingStyle = true;
    Graphics2D g = board.createGraphics();
    XianjingStyle.frameBoard(g, 600, 600);
    g.dispose();
    int band = XianjingStyle.boardBand(600, 600);
    assertEquals(5, band);
    assertEquals(0, board.getRGB(1, 1) >>> 24, "the band shows the painting");
    assertEquals(0, board.getRGB(599, 300) >>> 24);
    Color wood = new Color(board.getRGB(300, 300), true);
    assertEquals(255, wood.getAlpha());
    assertTrue(wood.getBlue() > 92, "the mist moves orange wood toward honey: " + wood);
  }

  @Test
  void toolbarStripsArePaintedMistWhileOn() {
    config.xianjingStyle = true;
    JPanel strip = new JPanel();
    strip.setSize(200, 30);
    BufferedImage image = new BufferedImage(200, 30, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    AppleStyleSupport.paintToolbarSurface(g, strip, true);
    g.dispose();
    Color middle = new Color(image.getRGB(100, 10), true);
    assertTrue(middle.getRed() > 230 && middle.getBlue() > 240, "mist, not chrome: " + middle);
    Color edge = new Color(image.getRGB(100, 29), true);
    assertTrue(edge.getRed() < middle.getRed(), "one hairline toward the board");
  }

  @Test
  void switchingOnMovesToTheLightChromeAndSaves() {
    config.isAppleStyle = true;
    config.useMorandiColors = true;
    List<String> calls = new ArrayList<>();
    XianjingToggle.Host host = host(calls);
    XianjingToggle.set(host, true);
    assertTrue(config.xianjingStyle);
    assertFalse(config.isAppleStyle);
    assertFalse(config.useMorandiColors);
    assertTrue(config.uiConfig.getBoolean(XianjingStyle.CONFIG_KEY));
    assertFalse(config.uiConfig.getBoolean("is-apple-style"));
    assertEquals(List.of("save", "restyle", "later"), calls);

    calls.clear();
    XianjingToggle.set(host, false);
    assertFalse(config.xianjingStyle);
    assertFalse(config.uiConfig.getBoolean(XianjingStyle.CONFIG_KEY));
    assertEquals(List.of("save", "restyle", "later"), calls);
  }

  @Test
  void switchingOffBringsBackTheLookItWasTurnedOnFrom() {
    config.isAppleStyle = true;
    config.useMorandiColors = true;
    XianjingToggle.Host host = host(new ArrayList<>());
    XianjingToggle.set(host, true);
    XianjingToggle.set(host, false);
    assertTrue(config.isAppleStyle, "Apple style is back");
    assertTrue(config.useMorandiColors, "Morandi colours are back");
    assertTrue(config.uiConfig.getBoolean("is-apple-style"));
    assertTrue(config.uiConfig.getBoolean("use-morandi-colors"));
    assertFalse(config.uiConfig.has(XianjingToggle.APPLE_BEFORE_KEY));

    config.isAppleStyle = false;
    config.useMorandiColors = false;
    XianjingToggle.set(host, true);
    XianjingToggle.set(host, false);
    assertFalse(config.isAppleStyle, "the classic look stays classic");
    assertFalse(config.useMorandiColors);
  }

  @Test
  void switchingOffLetsGoOfTheWindowSizedPainting() {
    XianjingToggle.Host host = host(new ArrayList<>());
    XianjingToggle.set(host, true);
    BufferedImage cover = XianjingStyle.windowCover(120, 60);
    assertTrue(cover != null && cover == XianjingStyle.windowCover(120, 60), "kept while on");
    XianjingToggle.set(host, false);
    XianjingToggle.set(host, true);
    assertNotSame(cover, XianjingStyle.windowCover(120, 60));
  }

  @Test
  void turningAppleStyleOnTurnsTheLookOff() {
    config.isAppleStyle = false;
    config.useMorandiColors = false;
    List<String> calls = new ArrayList<>();
    XianjingToggle.set(host(calls), true);
    JCheckBoxMenuItem apple = new JCheckBoxMenuItem("apple");
    JCheckBoxMenuItem classic = new JCheckBoxMenuItem("classic", true);
    JMenu menu = new JMenu("appearance");
    ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings");
    javax.swing.AbstractButton item =
        XianjingToggle.install(menu, bundle, apple, classic, host(calls));
    assertTrue(item.isSelected());
    calls.clear();
    apple.setSelected(true);
    for (java.awt.event.ActionListener listener : apple.getActionListeners()) {
      listener.actionPerformed(new java.awt.event.ActionEvent(apple, 0, "click"));
    }
    assertFalse(config.xianjingStyle);
    assertFalse(item.isSelected());
    assertEquals(List.of("reload", "later"), calls, "comments and tree get their colours back");
    assertFalse(config.uiConfig.has(XianjingToggle.APPLE_BEFORE_KEY), "the new look wins");
  }

  private XianjingToggle.Host host(List<String> calls) {
    return new XianjingToggle.Host() {
      @Override
      public Config config() {
        return config;
      }

      @Override
      public void save() {
        calls.add("save");
      }

      @Override
      public void reloadTheme() {
        calls.add("reload");
      }

      @Override
      public void restyle() {
        calls.add("restyle");
      }

      @Override
      public void restyleLater() {
        calls.add("later");
      }
    };
  }

  private static BufferedImage woodenBoard(int size) {
    BufferedImage board = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = board.createGraphics();
    g.setColor(new Color(216, 159, 92));
    g.fillRect(0, 0, size, size);
    g.dispose();
    return board;
  }

  private static void assertNotSame(Object a, Object b) {
    assertFalse(a == b);
  }

  private static Color over(Color top, Color under) {
    double a = top.getAlpha() / 255.0;
    return new Color(
        (int) Math.round(top.getRed() * a + under.getRed() * (1 - a)),
        (int) Math.round(top.getGreen() * a + under.getGreen() * (1 - a)),
        (int) Math.round(top.getBlue() * a + under.getBlue() * (1 - a)));
  }

  private static double contrast(Color a, Color b) {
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
}
