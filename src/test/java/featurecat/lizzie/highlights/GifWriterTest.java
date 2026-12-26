package featurecat.lizzie.highlights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import org.junit.jupiter.api.Test;

class GifWriterTest {
  private static final Color WOOD = new Color(0xD9, 0xA9, 0x5C);

  private static BufferedImage picture(int stoneX) {
    BufferedImage picture = new BufferedImage(120, 80, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = picture.createGraphics();
    g.setColor(WOOD);
    g.fillRect(0, 0, 120, 80);
    g.setColor(Color.BLACK);
    if (stoneX >= 0) g.fillRect(stoneX, 30, 10, 10);
    g.dispose();
    return picture;
  }

  @Test
  void onlyWhatChangedIsWrittenAfterTheFirstPicture() throws Exception {
    ByteArrayOutputStream file = new ByteArrayOutputStream();
    List<BufferedImage> pictures = List.of(picture(-1), picture(20), picture(20), picture(50));
    try (GifWriter gif = new GifWriter(file, pictures)) {
      gif.add(pictures.get(0), 1500);
      gif.add(pictures.get(1), 450);
      gif.add(pictures.get(2), 450);
      gif.add(pictures.get(3), 450);
    }
    ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
    try (ImageInputStream in =
        ImageIO.createImageInputStream(new ByteArrayInputStream(file.toByteArray()))) {
      reader.setInput(in);
      assertEquals(4, reader.getNumImages(true));
      assertEquals(120, reader.getWidth(0));
      assertEquals(WOOD.getRGB(), reader.read(0).getRGB(5, 5));
      assertEquals(10, reader.getWidth(1));
      assertEquals(10, reader.getHeight(1));
      assertEquals(Color.BLACK.getRGB(), reader.read(1).getRGB(5, 5));
      assertEquals(1, reader.getWidth(2), "nothing changed");
      assertEquals(40, reader.getWidth(3));
      assertEquals("20", attribute(reader, 1, "ImageDescriptor", "imageLeftPosition"));
      assertEquals("30", attribute(reader, 1, "ImageDescriptor", "imageTopPosition"));
      assertEquals("150", attribute(reader, 0, "GraphicControlExtension", "delayTime"));
      assertEquals("45", attribute(reader, 1, "GraphicControlExtension", "delayTime"));
      assertEquals("NETSCAPE", attribute(reader, 0, "ApplicationExtension", "applicationID"));
    } finally {
      reader.dispose();
    }
  }

  private static String attribute(ImageReader reader, int picture, String node, String name)
      throws Exception {
    IIOMetadataNode root =
        (IIOMetadataNode) reader.getImageMetadata(picture).getAsTree("javax_imageio_gif_image_1.0");
    return ((IIOMetadataNode) root.getElementsByTagName(node).item(0)).getAttribute(name);
  }

  @Test
  void thePaletteKeepsTheFewColoursThereAreAndNeverHasMoreThan256() {
    int[] few = GifColours.palette(List.of(picture(20)));
    assertEquals(2, few.length);
    BufferedImage many = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) many.setRGB(x, y, x << 16 | y << 8);
    assertTrue(GifColours.palette(List.of(many)).length <= 256);
  }
}
