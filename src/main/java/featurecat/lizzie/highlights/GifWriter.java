package featurecat.lizzie.highlights;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collection;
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

  private final ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
  private final ImageOutputStream out;
  private final GifColours colours;
  private final IndexColorModel palette;
  private byte[] shown;
  private int width;

  /**
   * @param samples pictures with the colours of all of them
   */
  public GifWriter(OutputStream target, Collection<BufferedImage> samples) throws IOException {
    colours = new GifColours(samples);
    byte[] table = colours.table();
    palette = new IndexColorModel(8, GifColours.MOST, table, 0, false);
    out = ImageIO.createImageOutputStream(target);
    writer.setOutput(out);
    writer.prepareWriteSequence(null);
  }

  /** Adds a picture; all have the size of the first. */
  public void add(BufferedImage picture, int millis) throws IOException {
    width = picture.getWidth();
    int height = picture.getHeight();
    byte[] pixels = colours.of(picture);
    Rectangle part =
        shown == null
            ? new Rectangle(0, 0, width, height)
            : GifColours.changed(shown, pixels, width);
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

  @Override
  public void close() throws IOException {
    writer.endWriteSequence();
    out.close();
    writer.dispose();
  }
}
