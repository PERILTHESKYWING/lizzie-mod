package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.nio.file.Path;
import javax.swing.JButton;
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
}
