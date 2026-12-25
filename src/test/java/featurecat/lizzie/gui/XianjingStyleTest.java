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
import featurecat.lizzie.theme.Theme;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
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
    assertSame(mine, XianjingStyle.room(mine));
    assertSame(mine, XianjingStyle.node(mine));
    assertSame(mine, XianjingStyle.pick(mine, Color.RED));
    assertEquals(
        Color.getHSBColor(0.5f, 0.9f, 0.8f), XianjingStyle.candidate(0.5f, 0.9f, 0.8f), "neon");
    assertNull(XianjingStyle.notice(true, false));
    BufferedImage theme = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    assertSame(theme, XianjingStyle.wallpaper(theme, null, 300, 200));
  }

  @Test
  void everyOtherLookShowsThePaintingWhereNobodyChoseABackground() throws Exception {
    config.xianjingStyle = false;
    config.theme = themeOf("{\"use-pure-background\":true}");
    config.usePureBackground = true;
    config.commentBackgroundColor = config.theme.commentBackgroundColor();
    config.commentFontColor = config.theme.commentFontColor();
    Color line = config.winrateLineColor;

    XianjingStyle.overrideTheme(config);

    assertFalse(config.usePureBackground, "the grey filler gives way");
    assertEquals(XianjingStyle.COMMENT, config.commentBackgroundColor);
    assertEquals(XianjingStyle.PAPER, config.commentFontColor);
    assertSame(line, config.winrateLineColor, "the graph keeps the theme's lines");
    Color mine = new Color(1, 2, 3, 4);
    assertEquals(XianjingStyle.VEIL, XianjingStyle.veil(mine));
    assertEquals(XianjingStyle.PAPER, XianjingStyle.text(mine));
    assertEquals(XianjingStyle.toRoom(mine), XianjingStyle.room(mine), "the dark panels' grey");
    assertSame(mine, XianjingStyle.pick(mine, Color.RED), "dialogs keep the look's own colours");
    assertSame(mine, XianjingStyle.node(mine));
    BufferedImage grey = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    assertEquals(300, XianjingStyle.wallpaper(grey, null, 300, 200).getWidth());
  }

  @Test
  void aBackgroundThatWasChosenStaysWithItsBlackPanels() throws Exception {
    config.xianjingStyle = false;
    config.theme =
        themeOf(
            "{\"use-pure-background\":true,\"pure-background-color\":[20,30,60],"
                + "\"comment-background-color\":[0,0,0,200]}");
    config.usePureBackground = true;
    config.commentBackgroundColor = config.theme.commentBackgroundColor();

    XianjingStyle.overrideTheme(config);

    assertTrue(config.usePureBackground);
    assertEquals(new Color(0, 0, 0, 200), config.commentBackgroundColor);
    Color mine = new Color(1, 2, 3, 4);
    assertSame(mine, XianjingStyle.veil(mine));
    BufferedImage own = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    assertSame(own, XianjingStyle.wallpaper(own, null, 300, 200));
  }

  /** The theme the config names, with these settings in its folder. */
  private Theme themeOf(String settings) throws Exception {
    String previousPrefix = Theme.pathPrefix;
    try {
      Theme.pathPrefix = tempDir + File.separator;
      Files.createDirectories(tempDir.resolve("mine"));
      Files.writeString(tempDir.resolve("mine").resolve("theme.txt"), settings);
      Theme theme = new Theme();
      theme.getTheme(config.uiConfig.put("theme", "mine"));
      theme.usesStockBackground(); // asked while the folder is in place
      return theme;
    } finally {
      Theme.pathPrefix = previousPrefix;
    }
  }

  @Test
  void onSwapsInTheRoomsPalette() {
    config.xianjingStyle = true;
    Color mine = Color.WHITE;
    assertEquals(XianjingStyle.VEIL, XianjingStyle.veil(mine));
    assertEquals(XianjingStyle.PAPER, XianjingStyle.text(mine));
    assertEquals(XianjingStyle.CHIP, XianjingStyle.chip(mine));
    assertEquals(XianjingStyle.JADE, XianjingStyle.notice(true, false));
    assertEquals(Color.RED, XianjingStyle.pick(mine, Color.RED));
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
    assertEquals(XianjingStyle.PAPER, config.commentFontColor);
    assertEquals(XianjingStyle.CELADON, config.winrateLineColor);
    assertEquals(XianjingStyle.BRASS, config.scoreMeanLineColor);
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
  void aPanelOnAScaledScreenShowsItsPartOfThePaintingDownToTheLastRow() {
    config.xianjingStyle = true;
    // A 600x400 window at 150%: 900x600 real pixels, its panel starting 60 below the top.
    BufferedImage whole = XianjingStyle.cover(XianjingStyle.painting(), 900, 600);
    BufferedImage panel = XianjingStyle.cutout(null, new Rectangle(0, 90, 900, 450), 900, 600);
    assertEquals(900, panel.getWidth());
    assertEquals(450, panel.getHeight());
    for (int x = 0; x < 900; x += 50) {
      assertEquals(whole.getRGB(x, 90), panel.getRGB(x, 0), "first row at " + x);
      assertEquals(whole.getRGB(x, 539), panel.getRGB(x, 449), "last row at " + x);
    }
    assertSame(panel, XianjingStyle.cutout(null, new Rectangle(0, 90, 900, 450), 900, 600));
    assertNotSame(panel, XianjingStyle.cutout(null, new Rectangle(0, 80, 900, 450), 900, 600));
  }

  @Test
  void thePanelsWallpaperFollowsTheScreensScale() throws Exception {
    config.xianjingStyle = true;
    BufferedImage theme = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
    JPanel panel = new JPanel();
    panel.setSize(600, 340);
    BufferedImage wallpaper = XianjingStyle.wallpaper(theme, panel, 900, 510);
    assertEquals(900, wallpaper.getWidth());
    assertEquals(510, wallpaper.getHeight());
    int last = wallpaper.getRGB(450, 509) & 0xFFFFFF;
    assertTrue(last != 0, "no black band at the bottom");
  }

  @Test
  void thePaintingIsACalmGreenMorningNeitherGloomyNorWhiteNorBlue() {
    BufferedImage painting = XianjingStyle.painting();
    double light = 0;
    int brightest = 0;
    int bluest = 0;
    int nearBlack = 0;
    int count = 0;
    for (int y = 0; y < painting.getHeight(); y += 16) {
      for (int x = 0; x < painting.getWidth(); x += 16) {
        Color c = new Color(painting.getRGB(x, y));
        double here = c.getRed() * 0.2126 + c.getGreen() * 0.7152 + c.getBlue() * 0.0722;
        light += here;
        if (here < 45) nearBlack++;
        brightest = Math.max(brightest, Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue())));
        bluest = Math.max(bluest, c.getBlue() - c.getRed());
        count++;
      }
    }
    assertTrue(light / count > 120, "morning light, on average " + light / count);
    assertTrue(nearBlack < count / 100, "no black rock or trees: " + nearBlack + " of " + count);
    assertTrue(brightest < 225, "no white sky: " + brightest);
    assertTrue(bluest < 30, "green, not blue: " + bluest);
  }

  @Test
  void textStaysReadableOnThePanelsOverAnyPartOfThePainting() {
    Color[] painted = {brightest(XianjingStyle.painting()), Color.BLACK};
    for (Color under : painted) {
      Color panel = over(XianjingStyle.VEIL, under);
      assertTrue(contrast(XianjingStyle.PAPER, panel) >= 6, "paper on " + panel);
      assertTrue(contrast(XianjingStyle.PAPER_SOFT, panel) >= 4.5, "soft paper on " + panel);
      Color comment = over(XianjingStyle.COMMENT, under);
      assertTrue(contrast(XianjingStyle.PAPER, comment) >= 4.5, "comments on " + comment);
      Color strip = over(XianjingStyle.STRIP_VEIL, under);
      assertTrue(contrast(XianjingStyle.PAPER, over(XianjingStyle.KEY, strip)) >= 5.5, "keys");
      Color graph = over(XianjingStyle.GRAPH, under);
      assertTrue(contrast(XianjingStyle.CELADON, graph) >= 6, "win-rate curve on " + graph);
      assertTrue(contrast(XianjingStyle.BRASS, graph) >= 6, "score curve on " + graph);
      assertTrue(contrast(XianjingStyle.PAPER, over(XianjingStyle.CHIP, under)) >= 10, "chips");
    }
    for (Color jade :
        new Color[] {XianjingStyle.JADE, XianjingStyle.JADE_HOVER, XianjingStyle.JADE_PRESSED}) {
      assertTrue(contrast(XianjingStyle.PAPER, jade) >= 4.5, "paper on " + jade);
    }
    for (Color ground : new Color[] {XianjingStyle.LACQUER, XianjingStyle.LACQUER_RAISED}) {
      assertTrue(contrast(XianjingStyle.PAPER_SOFT, ground) >= 5.5);
      assertTrue(luminance(ground) > 0.03, "friendly green, not near black: " + ground);
      assertTrue(contrast(XianjingStyle.CELADON, ground) >= 5.5);
      assertTrue(contrast(XianjingStyle.SEAL, ground) >= 4.5);
      assertTrue(contrast(XianjingStyle.DISABLED, ground) >= 3, "still there when disabled");
    }
    assertTrue(contrast(XianjingStyle.PAPER, XianjingStyle.SELECTED) >= 5);
  }

  @Test
  void noRidgeOfThePaintingReadsAsACurveInTheGraph() {
    Color bright = brightest(XianjingStyle.painting());
    assertTrue(spread(XianjingStyle.GRAPH, bright, Color.BLACK) <= 40, "under the graph");
    assertTrue(
        spread(XianjingStyle.GRAPH, bright, Color.BLACK)
            < spread(XianjingStyle.VEIL, bright, Color.BLACK),
        "the graph is closed more than the other panels");
  }

  @Test
  void theDarkChromesGreysAndTealsTurnToGreenLacquerAndCeladon() {
    config.xianjingStyle = true;
    for (Color grey : new Color[] {new Color(30, 32, 36), new Color(78, 84, 88)}) {
      Color green = XianjingStyle.room(grey);
      assertTrue(
          green.getGreen() > green.getRed() && green.getGreen() > green.getBlue(), "" + green);
      double lift = luminance(green) - luminance(grey);
      assertTrue(lift > 0 && lift < 0.05, "a step lighter: " + grey + " as " + green);
    }
    Color light = XianjingStyle.room(new Color(236, 238, 240));
    assertTrue(light.getRed() > light.getBlue(), "light greys turn to paper: " + light);
    Color teal = new Color(91, 199, 176);
    Color celadon = XianjingStyle.room(teal);
    assertTrue(saturation(celadon) < saturation(teal) * 0.6f, "glaze, not neon: " + celadon);
    Color red = new Color(208, 62, 62);
    assertEquals(red, XianjingStyle.room(red), "other hues are left alone");
    Color veil = XianjingStyle.room(new Color(30, 32, 36, 120));
    assertEquals(120, veil.getAlpha());
  }

  @Test
  void moveColoursKeepTheirHueButLoseTheNeon() {
    config.xianjingStyle = true;
    Color best = XianjingStyle.candidate(0.5f, 0.9f, 0.9f);
    assertTrue(saturation(best) < 0.6f, "the best move is not neon cyan: " + best);
    assertEquals(0.5f, hue(best), 0.02f);
    Color wood = new Color(200, 146, 86);
    Color yellow = XianjingStyle.candidate(0.14f, 0.85f, 0.9f);
    assertTrue(contrast(yellow, wood) >= 1.25, "yellow does not sink into the wood: " + yellow);
    for (Color candidate : new Color[] {best, yellow}) {
      assertTrue(contrast(Color.BLACK, candidate) >= 7, "its black numbers on " + candidate);
    }

    Color pane = over(XianjingStyle.VEIL, Color.BLACK);
    for (Color node : new Color[] {new Color(0, 255, 0), new Color(208, 16, 19)}) {
      Color shown = XianjingStyle.node(node);
      assertTrue(saturation(shown) < 0.7f, node + " shown as " + shown);
      assertEquals(hue(node), hue(shown), 0.02f);
      assertTrue(contrast(shown, pane) >= 3, "and still stands out: " + shown);
    }
    assertEquals(Color.WHITE, XianjingStyle.node(Color.WHITE), "a plain move stays plain");
  }

  @Test
  void aDisabledButtonsTextIsPaintedOnlyWhileOn() {
    JButton button = new JButton("Stop");
    BufferedImage image = new BufferedImage(80, 30, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    Rectangle bounds = new Rectangle(4, 4, 60, 20);
    button.setEnabled(false);
    config.xianjingStyle = false;
    assertFalse(XianjingStyle.paintDisabledText(g, button, bounds, "Stop"));
    config.xianjingStyle = true;
    assertTrue(XianjingStyle.paintDisabledText(g, button, bounds, "Stop"));
    assertEquals(XianjingStyle.DISABLED, g.getColor());
    button.setEnabled(true);
    assertFalse(XianjingStyle.paintDisabledText(g, button, bounds, "Stop"));
    g.dispose();
  }

  @Test
  void aPlainTableTakesTheRoomsColoursOnlyWhileOn() {
    JTable table = new JTable(2, 2);
    JScrollPane pane = new JScrollPane(table);
    Color before = table.getBackground();
    config.xianjingStyle = false;
    XianjingStyle.table(table, pane);
    assertEquals(before, table.getBackground());
    config.xianjingStyle = true;
    XianjingStyle.table(table, pane);
    assertEquals(XianjingStyle.LACQUER_RAISED, table.getBackground());
    assertEquals(XianjingStyle.LACQUER_RAISED, pane.getViewport().getBackground());
    assertTrue(contrast(table.getSelectionForeground(), table.getSelectionBackground()) >= 5);
  }

  @Test
  void scrollBarArrowsAreDarkWhileOn() {
    for (boolean enabled : new boolean[] {true, false}) {
      JButton arrow = ScrollArrowIcon.button("smallDown");
      arrow.setSize(9, 9);
      arrow.setEnabled(enabled);
      config.xianjingStyle = true;
      BufferedImage image = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = image.createGraphics();
      Icon icon = enabled ? arrow.getIcon() : arrow.getDisabledIcon();
      icon.paintIcon(arrow, g, 0, 0);
      g.dispose();
      for (int at = 0; at < 9; at++) {
        assertEquals(XianjingStyle.TRACK, new Color(image.getRGB(at, 0)), "no white rim");
        assertEquals(XianjingStyle.TRACK, new Color(image.getRGB(at, 8)), "no white rim");
      }
      assertFalse(XianjingStyle.TRACK.equals(new Color(image.getRGB(4, 4))), "the arrow shows");
    }
  }

  private static Color brightest(BufferedImage image) {
    Color best = Color.BLACK;
    for (int y = 0; y < image.getHeight(); y += 8) {
      for (int x = 0; x < image.getWidth(); x += 8) {
        Color c = new Color(image.getRGB(x, y));
        if (luminance(c) > luminance(best)) best = c;
      }
    }
    return best;
  }

  private static float hue(Color c) {
    return Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null)[0];
  }

  private static float saturation(Color c) {
    return Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null)[1];
  }

  private static int spread(Color veil, Color bright, Color under) {
    Color light = over(veil, bright);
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
    assertTrue(wood.getRed() < 216 && wood.getRed() > 180, "a little shade: " + wood);
  }

  @Test
  void toolbarStripsArePaintedLacquerWhileOn() {
    config.xianjingStyle = true;
    JPanel strip = new JPanel();
    strip.setSize(200, 30);
    BufferedImage image = new BufferedImage(200, 30, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    AppleStyleSupport.paintToolbarSurface(g, strip, true);
    g.dispose();
    Color middle = new Color(image.getRGB(100, 10), true);
    assertEquals(XianjingStyle.LACQUER, middle, "no window, no painting: plain lacquer");
    Color edge = new Color(image.getRGB(100, 29), true);
    assertTrue(edge.getRed() > middle.getRed(), "one hairline toward the board");
  }

  @Test
  void switchingOnMovesToTheDarkChromeAndSaves() {
    config.isAppleStyle = false;
    config.useMorandiColors = true;
    List<String> calls = new ArrayList<>();
    XianjingToggle.Host host = host(calls);
    XianjingToggle.set(host, true);
    assertTrue(config.xianjingStyle);
    assertTrue(config.isAppleStyle, "the room is dark");
    assertFalse(config.useMorandiColors);
    assertTrue(config.uiConfig.getBoolean(XianjingStyle.CONFIG_KEY));
    assertTrue(config.uiConfig.getBoolean("is-apple-style"));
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
  void turningTheDarkChromeOffTurnsTheLookOff() {
    List<String> calls = new ArrayList<>();
    XianjingToggle.set(host(calls), true);
    Switches menu = new Switches(calls);
    assertTrue(menu.look.isSelected());
    assertTrue(menu.apple.isSelected());
    assertFalse(menu.classic.isSelected(), "a dark look never reads as classic");
    calls.clear();
    menu.click(menu.apple, false);
    assertFalse(config.xianjingStyle);
    assertFalse(menu.look.isSelected());
    assertTrue(menu.classic.isSelected());
    assertEquals(List.of("reload", "later"), calls, "comments and tree get their colours back");
    assertFalse(config.uiConfig.has(XianjingToggle.APPLE_BEFORE_KEY), "the new look wins");
  }

  @Test
  void pickingClassicTurnsTheLookOff() {
    List<String> calls = new ArrayList<>();
    XianjingToggle.set(host(calls), true);
    Switches menu = new Switches(calls);
    menu.click(menu.classic, true);
    assertFalse(config.xianjingStyle);
    assertFalse(menu.look.isSelected());
  }

  @Test
  void theMenuTicksFollowTheLook() {
    List<String> calls = new ArrayList<>();
    config.isAppleStyle = false;
    config.useMorandiColors = false;
    Switches menu = new Switches(calls);
    assertTrue(menu.classic.isSelected());
    menu.click(menu.look, true);
    assertTrue(config.xianjingStyle);
    assertTrue(menu.apple.isSelected());
    assertFalse(menu.classic.isSelected());
    menu.click(menu.look, false);
    assertFalse(menu.apple.isSelected());
    assertTrue(menu.classic.isSelected(), "back to the look it was turned on from");
  }

  /** View → Appearance with its three switches. */
  private final class Switches {
    private final JCheckBoxMenuItem apple = new JCheckBoxMenuItem("apple");
    private final JCheckBoxMenuItem classic = new JCheckBoxMenuItem("classic");
    private final AbstractButton look;

    private Switches(List<String> calls) {
      ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings");
      look = XianjingToggle.install(new JMenu("appearance"), bundle, apple, classic, host(calls));
    }

    private void click(AbstractButton item, boolean on) {
      item.setSelected(on);
      for (ActionListener listener : item.getActionListeners()) {
        listener.actionPerformed(new ActionEvent(item, 0, "click"));
      }
    }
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
