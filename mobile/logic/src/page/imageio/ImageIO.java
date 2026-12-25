package page.imageio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.teavm.jso.JSBody;
import org.teavm.jso.canvas.CanvasImageSource;
import page.awt.image.BufferedImage;

/** The pictures of the desktop, which the page has loaded: the file is only their name. */
public final class ImageIO {
  private ImageIO() {}

  public static BufferedImage read(InputStream file) throws IOException {
    CanvasImageSource picture =
        picture(new String(file.readAllBytes(), StandardCharsets.UTF_8));
    return picture == null ? null : new BufferedImage(picture, width(picture), height(picture));
  }

  @JSBody(params = "name", script = "return (globalThis.lizziePictures || {})[name] || null;")
  private static native CanvasImageSource picture(String name);

  @JSBody(params = "picture", script = "return picture.naturalWidth || picture.width;")
  private static native int width(CanvasImageSource picture);

  @JSBody(params = "picture", script = "return picture.naturalHeight || picture.height;")
  private static native int height(CanvasImageSource picture);
}
