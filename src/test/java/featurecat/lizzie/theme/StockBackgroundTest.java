package featurecat.lizzie.theme;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StockBackgroundTest {
  @TempDir Path tempDir;
  private String previousPathPrefix;
  private Path folder;
  private final JSONObject ui = new JSONObject().put("theme", "mine");

  @BeforeEach
  void setUp() throws Exception {
    previousPathPrefix = Theme.pathPrefix;
    Theme.pathPrefix = tempDir.toString() + File.separator;
    folder = Files.createDirectories(tempDir.resolve("mine"));
  }

  @AfterEach
  void tearDown() {
    Theme.pathPrefix = previousPathPrefix;
  }

  @Test
  void aThemeThatNamesNoBackgroundShowsTheStockOne() throws Exception {
    assertTrue(theme("{}").usesStockBackground());
    assertFalse(theme("{}").isBackgroundFiller());
  }

  @Test
  void theBundledThemesPlainGreyIsAFillerNobodyChose() throws Exception {
    for (String name : new String[] {"Hon-kaya", "Shin-kaya", "Bamboo"}) {
      try (InputStream in = getClass().getResourceAsStream("/themes/" + name + "/theme.txt")) {
        Theme bundled = theme(new String(in.readAllBytes(), "UTF-8"));
        assertTrue(bundled.isBackgroundFiller(), name);
        assertTrue(bundled.usesStockBackground(), name);
      }
    }
  }

  @Test
  void aPlainColourThatWasPickedStays() throws Exception {
    Theme navy = theme("{\"use-pure-background\":true,\"pure-background-color\":[20,30,60]}");
    assertFalse(navy.isBackgroundFiller());
    assertFalse(navy.usesStockBackground());
  }

  @Test
  void aNewThemesCopyOfTheMetalIsStillTheMetal() throws Exception {
    try (InputStream in = getClass().getResourceAsStream("/assets/background.jpg")) {
      Files.copy(in, folder.resolve("background.jpg"));
    }
    assertTrue(theme("{\"background-image\":\"background.jpg\"}").usesStockBackground());
  }

  @Test
  void aThemesOwnPictureStays() throws Exception {
    picture(folder.resolve("mat.png"));
    assertFalse(theme("{\"background-image\":\"mat.png\"}").usesStockBackground());
  }

  @Test
  void thePlayersPictureIsShownAlsoOverABundledThemesGrey() throws Exception {
    Path own = tempDir.resolve("own.png");
    picture(own);
    ui.put(Theme.CUSTOM_BACKGROUND_IMAGE_KEY, own.toString());
    Theme theme =
        theme(
            new JSONObject()
                .put("use-pure-background", true)
                .put("pure-background-color", new JSONArray("[128,128,128]"))
                .toString());
    assertTrue(theme.isBackgroundFiller());
    assertFalse(theme.usesStockBackground());

    ui.remove(Theme.CUSTOM_BACKGROUND_IMAGE_KEY);
    theme.clearBackgroundCache();
    assertTrue(theme.usesStockBackground(), "taking the picture away brings the stock one back");
  }

  private Theme theme(String text) throws Exception {
    Files.writeString(folder.resolve("theme.txt"), text);
    Theme theme = new Theme();
    theme.getTheme(ui);
    return theme;
  }

  private static void picture(Path file) throws Exception {
    ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
  }
}
