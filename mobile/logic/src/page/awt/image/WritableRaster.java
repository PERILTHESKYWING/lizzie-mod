package page.awt.image;

/** The points of a picture. */
public class WritableRaster {
  private final BufferedImage image;

  WritableRaster(BufferedImage image) {
    this.image = image;
  }

  public void setDataElements(int x, int y, int width, int height, Object points) {
    int[] colours = (int[]) points;
    for (int i = 0; i < width * height; i++) image.set(x + i % width, y + i / width, colours[i]);
  }
}
