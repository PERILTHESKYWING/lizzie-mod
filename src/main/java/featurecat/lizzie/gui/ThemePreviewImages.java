package featurecat.lizzie.gui;

import featurecat.lizzie.theme.Theme;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The pictures in the theme page's preview. The preview is drawn ten times a second, so each
 * picture is read once, and again only when its file has changed.
 */
final class ThemePreviewImages {
  private static final int KEPT = 8;

  private final Map<String, BufferedImage> read =
      new LinkedHashMap<>(KEPT, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
          return size() > KEPT;
        }
      };

  /**
   * The picture {@code theme} calls {@code name}: a file in its folder or, as the file chooser
   * gives it, anywhere else. Without a theme it is one of the app's own. Null when it is no
   * picture.
   */
  BufferedImage read(Theme theme, String name) throws IOException {
    if (theme == null) return own(name);
    File file = new File(name).isAbsolute() ? new File(name) : new File(theme.path + name);
    String key = file + "|" + file.lastModified();
    if (!read.containsKey(key)) read.put(key, ImageIO.read(file));
    return read.get(key);
  }

  private BufferedImage own(String name) throws IOException {
    if (!read.containsKey(name)) {
      try (InputStream in = ThemePreviewImages.class.getResourceAsStream(name)) {
        if (in == null) throw new IOException("No picture " + name);
        read.put(name, ImageIO.read(in));
      }
    }
    return read.get(name);
  }
}
