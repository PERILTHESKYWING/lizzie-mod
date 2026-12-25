package featurecat.lizzie.theme;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Knows the window backgrounds nobody picked: the plain grey the bundled themes are filled with and
 * the brushed metal every theme without a picture falls back to. The window shows the painted
 * valley in their place; a colour or picture that was chosen stays.
 */
final class StockBackground {
  private static final Logger LOG = LoggerFactory.getLogger(StockBackground.class);
  private static final String METAL = "/assets/background.jpg";
  static final Color GREY = Color.GRAY;

  private StockBackground() {}

  /**
   * Whether this picture is the brushed metal; true for null, as then the metal is what shows. A
   * new theme gets a copy of it in its own folder, so a file is compared by its bytes.
   */
  static boolean isMetal(File picture) {
    if (picture == null) {
      return true;
    }
    try (InputStream in = StockBackground.class.getResourceAsStream(METAL)) {
      if (in == null) {
        return false;
      }
      byte[] metal = in.readAllBytes();
      return picture.length() == metal.length
          && Arrays.equals(Files.readAllBytes(picture.toPath()), metal);
    } catch (IOException e) {
      LOG.warn("Could not compare the theme background {}", picture, e);
      return false;
    }
  }
}
