package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import featurecat.lizzie.theme.Theme;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemePreviewImagesTest {
  @TempDir Path folder;

  private final ThemePreviewImages images = new ThemePreviewImages();

  @Test
  void readsAPictureOnceUntilItsFileChanges() throws Exception {
    Theme theme = theme("mine");
    File file = picture(new File(theme.path + "board.png"), 3);

    BufferedImage first = images.read(theme, "board.png");
    assertEquals(3, first.getWidth());
    assertSame(first, images.read(theme, "board.png"));

    long before = file.lastModified();
    picture(file, 5);
    file.setLastModified(before + 5000);
    assertEquals(5, images.read(theme, "board.png").getWidth());
  }

  @Test
  void findsAPictureChosenOutsideTheThemesFolder() throws Exception {
    File elsewhere = picture(folder.resolve("photo.png").toFile(), 7);

    assertEquals(7, images.read(theme("mine"), elsewhere.getAbsolutePath()).getWidth());
  }

  @Test
  void readsTheAppsOwnPicturesWithoutATheme() throws Exception {
    BufferedImage own = images.read(null, "/assets/board.png");

    assertSame(own, images.read(null, "/assets/board.png"));
    assertThrows(IOException.class, () -> images.read(null, "/assets/not-there.png"));
    assertThrows(IOException.class, () -> images.read(theme("mine"), "not-there.png"));
  }

  private Theme theme(String name) {
    Theme theme = new Theme();
    File own = folder.resolve(name).toFile();
    own.mkdirs();
    theme.path = own.getPath() + File.separator;
    return theme;
  }

  private static File picture(File file, int size) throws IOException {
    ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB), "png", file);
    return file;
  }
}
