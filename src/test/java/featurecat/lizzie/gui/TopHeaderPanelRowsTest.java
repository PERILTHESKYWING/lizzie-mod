package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** How many rows the top toolbar takes in windows of different widths. */
class TopHeaderPanelRowsTest {
  @TempDir Path tmp;

  @Test
  void withoutWrappingItIsOneWholeRowWithTheCustomizeButtonInTheWindow() {
    TopHeaderPanel bar = new TopHeaderPanel(tmp.resolve("top-toolbar.json"));
    for (int i = 0; i < 12; i++) bar.add(new JButton("Button " + i));

    int row = bar.heightFor(4000, true);
    int rows = bar.heightFor(300, true);
    assertTrue(rows > row, "a narrow window wraps the toolbar");
    assertEquals(row, bar.heightFor(300, false), "one row, high enough for its buttons");

    bar.setSize(300, row);
    bar.doLayout();
    Component customize = bar.getComponent(1);
    assertTrue(customize.getX() + customize.getWidth() <= 300, "the ⚙ button is in the window");
  }

  @Test
  void enterInANumberFieldGivesTheKeyboardBackToTheBoard() {
    TopHeaderPanel bar = new TopHeaderPanel(tmp.resolve("top-toolbar.json"));
    AtomicInteger returned = new AtomicInteger();
    bar.keysToBoard = returned::incrementAndGet;
    JTextField komi = new JTextField("7.5");
    JPanel holder = new JPanel();
    holder.add(komi);
    bar.add(holder);
    bar.removeAll();
    bar.add(holder); // the toolbar is built anew with the same fields

    release(komi, KeyEvent.VK_5);
    assertEquals(0, returned.get(), "still typing");
    release(komi, KeyEvent.VK_ENTER);
    assertEquals(1, returned.get());
    release(komi, KeyEvent.VK_ESCAPE);
    assertEquals(2, returned.get());
  }

  @Test
  void aKomiThatKataGoRefusesIsNotTaken() {
    assertEquals(-7.5, KomiDocument.parse("-7.5"));
    assertEquals(150, KomiDocument.parse("150"));
    assertThrows(NumberFormatException.class, () -> KomiDocument.parse("999"));
    assertThrows(NumberFormatException.class, () -> KomiDocument.parse("-151"));
  }

  private static void release(JTextField field, int key) {
    KeyEvent event = new KeyEvent(field, KeyEvent.KEY_RELEASED, 0, 0, key, KeyEvent.CHAR_UNDEFINED);
    for (KeyListener listener : field.getKeyListeners()) listener.keyReleased(event);
  }
}
