package featurecat.lizzie.gui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The painting behind Grill Me: a fairyland of sky, clouds, waterfalls and a stream through green
 * hills, painted for the mod. It is scaled to cover the panel and kept to its bottom, so the water
 * always shows under the cards; without it the panel falls back to its drawn sky.
 */
final class GrillScenery {
  static final String RESOURCE = "/assets/grill-me/fairyland.jpg";
  private static final Logger LOG = LoggerFactory.getLogger(GrillScenery.class);

  private GrillScenery() {}

  /** Loaded once, on first use. */
  private static final class Painting {
    static final BufferedImage IMAGE = load();
  }

  private static BufferedImage load() {
    try (InputStream in = GrillScenery.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        LOG.warn("Grill Me painting {} is missing", RESOURCE);
        return null;
      }
      return ImageIO.read(in);
    } catch (IOException | RuntimeException e) {
      LOG.warn("Could not read the Grill Me painting", e);
      return null;
    }
  }

  static BufferedImage painting() {
    return Painting.IMAGE;
  }

  /** The panel's backdrop at {@code width} x {@code height}. */
  static BufferedImage cover(int width, int height) {
    BufferedImage painting = painting();
    if (painting == null) {
      return GrillMeStyle.sky(width, height);
    }
    return cover(painting, width, height);
  }

  /** {@code source} scaled to cover the size, centred across and anchored at its bottom. */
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
          source, (width - drawnWidth) / 2, height - drawnHeight, drawnWidth, drawnHeight, null);
    } finally {
      g.dispose();
    }
    return image;
  }
}
