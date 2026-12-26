package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class ProgressDropTest {
  private final List<Path> files = new ArrayList<>();
  private final List<String> texts = new ArrayList<>();
  private final ProgressDrop drop =
      new ProgressDrop(
          new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US)),
          new ProgressDrop.Hands() {
            @Override
            public void files(List<Path> all) {
              files.addAll(all);
            }

            @Override
            public void text(String record) {
              texts.add(record);
            }
          });

  private static Transferable files(File... all) {
    return new Transferable() {
      @Override
      public DataFlavor[] getTransferDataFlavors() {
        return new DataFlavor[] {DataFlavor.stringFlavor, DataFlavor.javaFileListFlavor};
      }

      @Override
      public boolean isDataFlavorSupported(DataFlavor flavor) {
        return List.of(getTransferDataFlavors()).contains(flavor);
      }

      @Override
      public Object getTransferData(DataFlavor flavor) {
        return flavor.equals(DataFlavor.stringFlavor) ? "a.sgf" : List.of(all);
      }
    };
  }

  @Test
  void filesAndTheTextOfAGameAreTakenAndNothingElse() {
    assertTrue(drop.take(files(new File("a.sgf"), new File("Cup 2024"))));
    assertEquals(List.of(Path.of("a.sgf"), Path.of("Cup 2024")), files);
    assertFalse(drop.take(files()));
    assertTrue(
        drop.take(new StringSelection("Look at this: (;SZ[19];B[pd](;W[dd])(;W[dp])) nice")));
    assertEquals(List.of("(;SZ[19];B[pd](;W[dd])(;W[dp]))"), texts);
    assertFalse(drop.take(new StringSelection("https://example.com/game")));
    assertEquals(1, texts.size());
  }

  @Test
  void aGameIsFoundHoweverItIsWritten() {
    assertEquals("(\n ;SZ[9])", ProgressDrop.game("\uFEFF(\n ;SZ[9])\n"));
    assertEquals("", ProgressDrop.game("(;SZ[9]"));
    assertEquals("", ProgressDrop.game(") (;"));
    assertEquals("", ProgressDrop.game(null));
  }

  @Test
  void theBoardShowsOnlyWhileSomethingIsHeldOverTheWindow() {
    drop.setSize(900, 700);
    assertFalse(drop.isVisible());
    drop.hold(new Point(100, 100));
    assertTrue(drop.isVisible());
    assertFalse(drop.contains(100, 100), "the mouse reaches what lies under it");
    BufferedImage im = new BufferedImage(900, 700, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics();
    drop.paint(g);
    g.dispose();
    assertTrue((im.getRGB(100, 100) & 0xff) < 90, "the stone is where the mouse is");
    drop.hold(null);
    assertFalse(drop.isVisible());
  }
}
