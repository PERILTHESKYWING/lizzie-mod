package featurecat.lizzie.highlights;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;

/**
 * Writes pictures as an animated GIF that repeats. All pictures share one palette, and after the
 * first only the part that changed is written, which keeps the file small enough to send.
 */
public final class GifWriter implements AutoCloseable {
  private static final String FORMAT = "javax_imageio_gif_image_1.0";
  private static final int COLOURS = 256;

  private final ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
  private final ImageOutputStream out;
  private final int[] colours;
  private final IndexColorModel palette;
  private final byte[] nearest = new byte[1 << 15];
  private final boolean[] looked = new boolean[1 << 15];
  private byte[] shown;
  private int width;

  /**
   * @param samples pictures with the colours of all of them
   */
  public GifWriter(OutputStream target, Collection<BufferedImage> samples) throws IOException {
    colours = palette(samples);
    byte[] r = new byte[COLOURS];
    byte[] g = new byte[COLOURS];
    byte[] b = new byte[COLOURS];
    for (int i = 0; i < colours.length; i++) {
      r[i] = (byte) (colours[i] >> 16);
      g[i] = (byte) (colours[i] >> 8);
      b[i] = (byte) colours[i];
    }
    palette = new IndexColorModel(8, COLOURS, r, g, b);
    out = ImageIO.createImageOutputStream(target);
    writer.setOutput(out);
    writer.prepareWriteSequence(null);
  }

  /** Adds a picture; all have the size of the first. */
  public void add(BufferedImage picture, int millis) throws IOException {
    width = picture.getWidth();
    int height = picture.getHeight();
    int[] rgb = picture.getRGB(0, 0, width, height, null, 0, width);
    byte[] pixels = new byte[rgb.length];
    for (int i = 0; i < rgb.length; i++) pixels[i] = (byte) nearest(rgb[i]);
    Rectangle part =
        shown == null ? new Rectangle(0, 0, width, height) : changed(shown, pixels, width);
    BufferedImage indexed =
        new BufferedImage(part.width, part.height, BufferedImage.TYPE_BYTE_INDEXED, palette);
    WritableRaster raster = indexed.getRaster();
    byte[] row = new byte[part.width];
    for (int y = 0; y < part.height; y++) {
      System.arraycopy(pixels, (part.y + y) * width + part.x, row, 0, part.width);
      raster.setDataElements(0, y, part.width, 1, row);
    }
    writer.writeToSequence(
        new IIOImage(indexed, null, about(indexed, part, millis, shown == null)), null);
    shown = pixels;
  }

  /** The smallest rectangle with every pixel that differs; one pixel when none does. */
  private static Rectangle changed(byte[] before, byte[] now, int width) {
    int left = width;
    int right = -1;
    int top = Integer.MAX_VALUE;
    int bottom = -1;
    for (int i = 0; i < now.length; i++) {
      if (before[i] == now[i]) continue;
      int x = i % width;
      int y = i / width;
      left = Math.min(left, x);
      right = Math.max(right, x);
      top = Math.min(top, y);
      bottom = y;
    }
    if (right < 0) return new Rectangle(0, 0, 1, 1);
    return new Rectangle(left, top, right - left + 1, bottom - top + 1);
  }

  private IIOMetadata about(BufferedImage picture, Rectangle part, int millis, boolean first)
      throws IOException {
    ImageWriteParam param = writer.getDefaultWriteParam();
    IIOMetadata data = writer.getDefaultImageMetadata(new ImageTypeSpecifier(picture), param);
    IIOMetadataNode root = (IIOMetadataNode) data.getAsTree(FORMAT);
    IIOMetadataNode place = child(root, "ImageDescriptor");
    place.setAttribute("imageLeftPosition", String.valueOf(part.x));
    place.setAttribute("imageTopPosition", String.valueOf(part.y));
    IIOMetadataNode control = child(root, "GraphicControlExtension");
    control.setAttribute("disposalMethod", "doNotDispose");
    control.setAttribute("userInputFlag", "FALSE");
    control.setAttribute("transparentColorFlag", "FALSE");
    control.setAttribute("delayTime", String.valueOf(Math.max(2, millis / 10)));
    control.setAttribute("transparentColorIndex", "0");
    if (first) {
      IIOMetadataNode loop = new IIOMetadataNode("ApplicationExtension");
      loop.setAttribute("applicationID", "NETSCAPE");
      loop.setAttribute("authenticationCode", "2.0");
      loop.setUserObject(new byte[] {1, 0, 0}); // for ever
      child(root, "ApplicationExtensions").appendChild(loop);
    }
    data.setFromTree(FORMAT, root);
    return data;
  }

  private static IIOMetadataNode child(IIOMetadataNode root, String name) {
    for (int i = 0; i < root.getLength(); i++) {
      if (root.item(i).getNodeName().equalsIgnoreCase(name)) return (IIOMetadataNode) root.item(i);
    }
    IIOMetadataNode node = new IIOMetadataNode(name);
    root.appendChild(node);
    return node;
  }

  // Colours

  private int nearest(int rgb) {
    int key = rgb >> 9 & 0x7c00 | rgb >> 6 & 0x3e0 | rgb >> 3 & 0x1f;
    if (!looked[key]) {
      int best = 0;
      int least = Integer.MAX_VALUE;
      for (int i = 0; i < colours.length; i++) {
        int r = (colours[i] >> 16 & 0xff) - (rgb >> 16 & 0xff);
        int g = (colours[i] >> 8 & 0xff) - (rgb >> 8 & 0xff);
        int b = (colours[i] & 0xff) - (rgb & 0xff);
        int off = 3 * r * r + 6 * g * g + b * b; // the eye minds green most
        if (off < least) {
          least = off;
          best = i;
        }
      }
      nearest[key] = (byte) best;
      looked[key] = true;
    }
    return nearest[key];
  }

  /** Up to 256 colours that stand for all colours of the pictures: a median cut. */
  static int[] palette(Collection<BufferedImage> samples) {
    long[] count = new long[1 << 15];
    long[] red = new long[1 << 15];
    long[] green = new long[1 << 15];
    long[] blue = new long[1 << 15];
    for (BufferedImage sample : samples) {
      int[] rgb =
          sample.getRGB(0, 0, sample.getWidth(), sample.getHeight(), null, 0, sample.getWidth());
      for (int c : rgb) {
        int key = c >> 9 & 0x7c00 | c >> 6 & 0x3e0 | c >> 3 & 0x1f;
        count[key]++;
        red[key] += c >> 16 & 0xff;
        green[key] += c >> 8 & 0xff;
        blue[key] += c & 0xff;
      }
    }
    List<Integer> all = new ArrayList<>();
    for (int i = 0; i < count.length; i++) if (count[i] > 0) all.add(i);
    List<List<Integer>> boxes = new ArrayList<>();
    boxes.add(all);
    while (boxes.size() < COLOURS) {
      List<Integer> widest = null;
      double most = 0;
      for (List<Integer> box : boxes) {
        if (box.size() < 2) continue;
        long pixels = box.stream().mapToLong(k -> count[k]).sum();
        // Big spans first; many pixels count, but large plain areas must not take every colour.
        double weight = span(box, shift(box)) * Math.pow(pixels, 0.25);
        if (weight > most) {
          most = weight;
          widest = box;
        }
      }
      if (widest == null) break;
      int shift = shift(widest);
      List<Integer> sorted =
          widest.stream().sorted((a, b) -> (a >> shift & 31) - (b >> shift & 31)).toList();
      boxes.remove(widest);
      boxes.add(sorted.subList(0, sorted.size() / 2));
      boxes.add(sorted.subList(sorted.size() / 2, sorted.size()));
    }
    int[] palette = new int[boxes.size()];
    for (int i = 0; i < palette.length; i++) {
      long n = 0;
      long r = 0;
      long g = 0;
      long b = 0;
      for (int key : boxes.get(i)) {
        n += count[key];
        r += red[key];
        g += green[key];
        b += blue[key];
      }
      if (n > 0) palette[i] = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }
    return palette;
  }

  /** The channel the box is widest in, as the place of its five bits. */
  private static int shift(List<Integer> box) {
    int red = span(box, 10);
    int green = span(box, 5);
    int blue = span(box, 0);
    return green >= red && green >= blue ? 5 : red >= blue ? 10 : 0;
  }

  private static int span(List<Integer> box, int shift) {
    int[] values = box.stream().mapToInt(k -> k >> shift & 31).toArray();
    return Arrays.stream(values).max().orElse(0) - Arrays.stream(values).min().orElse(0);
  }

  @Override
  public void close() throws IOException {
    writer.endWriteSequence();
    out.close();
    writer.dispose();
  }
}
