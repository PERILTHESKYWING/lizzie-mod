package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The paintings of the mountain. Each is scaled once to the size it is shown at and then only
 * copied, so a film costs little more than a still picture. A painting that is missing is a plain
 * sheet of morning light, so nothing ever fails for the want of one.
 */
final class BossArt {
  /** The colour of the mist and of the sky: what lies where nothing is known yet. */
  static final Color MIST = new Color(0xF6, 0xEE, 0xDC);

  private static final String FOLDER = "/assets/boss/";
  private static final int KEPT = 14;

  /**
   * @param clear whether it is a figure without a background
   */
  private record Picture(BufferedImage image, boolean clear) {}

  private final Map<String, Picture> pictures = new LinkedHashMap<>();
  private final Map<String, BufferedImage> scaled =
      new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
          return size() > KEPT;
        }
      };

  /** A painting ({@code name.jpg}) or a cut-out figure ({@code name.png}) as it was drawn. */
  synchronized BufferedImage picture(String name) {
    return pictures.computeIfAbsent(name, BossArt::load).image();
  }

  /** Whether there is such a picture. */
  boolean has(String name) {
    return picture(name).getWidth() > 16;
  }

  private static Picture load(String name) {
    for (String end : new String[] {".jpg", ".png"}) {
      try (InputStream in = BossArt.class.getResourceAsStream(FOLDER + name + end)) {
        if (in == null) continue;
        BufferedImage picture = ImageIO.read(in);
        if (picture != null) return new Picture(picture, end.equals(".png"));
      } catch (IOException e) {
        break;
      }
    }
    BufferedImage plain = new BufferedImage(16, 9, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = plain.createGraphics();
    g.setColor(MIST);
    g.fillRect(0, 0, 16, 9);
    g.dispose();
    return new Picture(plain, false);
  }

  /**
   * Draws a painting so that it covers an area, keeping its shape.
   *
   * @param across which part shows when it is too wide, 0 the left to 1 the right
   * @param down which part shows when it is too high, 0 the top to 1 the bottom
   */
  void cover(
      Graphics2D g, String name, int x, int y, int width, int height, double across, double down) {
    if (width <= 0 || height <= 0) return;
    Rectangle all = covering(name, width, height, across, down);
    java.awt.Shape clip = g.getClip();
    g.clipRect(x, y, width, height);
    draw(g, name, x + all.x, y + all.y, all.width, all.height);
    g.setClip(clip);
  }

  /** Where the whole of a painting lies when it covers an area from 0, 0 on. */
  Rectangle covering(String name, int width, int height, double across, double down) {
    BufferedImage picture = picture(name);
    double scale =
        Math.max(width / (double) picture.getWidth(), height / (double) picture.getHeight());
    int wide = (int) Math.ceil(picture.getWidth() * scale);
    int high = (int) Math.ceil(picture.getHeight() * scale);
    return new Rectangle(
        -(int) Math.round((wide - width) * across),
        -(int) Math.round((high - height) * down),
        wide,
        high);
  }

  /**
   * Draws a whole painting, and what is left on its right up to {@code width} as if a still water
   * stood there: turned round, so that the hills go on without a seam.
   */
  void spread(Graphics2D g, String name, Rectangle whole, int width) {
    draw(g, name, whole.x, whole.y, whole.width, whole.height);
    int end = whole.x + whole.width;
    if (end >= width) return;
    Graphics2D turned = (Graphics2D) g.create();
    turned.translate(2 * end, 0);
    turned.scale(-1, 1);
    draw(turned, name, whole.x, whole.y, whole.width, whole.height);
    turned.dispose();
  }

  /** Draws a picture at a size, in whole pixels: sharp, and quick when it is drawn again. */
  void draw(Graphics2D g, String name, int x, int y, int width, int height) {
    double pixels = Math.max(1, Math.abs(g.getTransform().getScaleX()));
    BufferedImage at =
        at(name, (int) Math.round(width * pixels), (int) Math.round(height * pixels));
    g.drawImage(at, x, y, width, height, null);
  }

  /** A picture scaled to a size in pixels. */
  synchronized BufferedImage at(String name, int width, int height) {
    BufferedImage picture = picture(name);
    if (picture.getWidth() == width && picture.getHeight() == height) return picture;
    return scaled.computeIfAbsent(
        name + ":" + width + ":" + height,
        key -> scale(picture, width, height, pictures.get(name).clear()));
  }

  private static BufferedImage scale(BufferedImage from, int width, int height, boolean clear) {
    BufferedImage image = from;
    // Halving first keeps small figures from breaking up.
    while (image.getWidth() > 2 * width && image.getHeight() > 2 * height) {
      image = drawn(image, image.getWidth() / 2, image.getHeight() / 2, clear);
    }
    return drawn(image, width, height, clear);
  }

  private static BufferedImage drawn(BufferedImage from, int width, int height, boolean clear) {
    BufferedImage to =
        new BufferedImage(
            Math.max(1, width),
            Math.max(1, height),
            clear ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB);
    Graphics2D g = to.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.drawImage(from, 0, 0, to.getWidth(), to.getHeight(), null);
    g.dispose();
    return to;
  }
}
