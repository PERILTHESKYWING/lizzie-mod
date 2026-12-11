package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;

class PerchSpaceTest {
  @Test
  void theRightmostStretchThatIsWideEnoughWins() {
    List<Rectangle> taken = List.of(span(0, 300), span(700, 800));
    assertEquals(new Rectangle(800, 5, 200, 40), PerchSpace.gap(0, 1000, taken, 200, 5, 40));
    assertEquals(new Rectangle(300, 5, 400, 40), PerchSpace.gap(0, 1000, taken, 250, 5, 40));
    assertEquals(new Rectangle(0, 0, 1000, 40), PerchSpace.gap(0, 1000, List.of(), 200, 0, 40));
  }

  @Test
  void overlappingControlsCountAsOneAndNoRoomMeansNoPerch() {
    List<Rectangle> overlapping = List.of(span(350, 600), span(100, 400));
    assertEquals(new Rectangle(600, 0, 400, 40), PerchSpace.gap(0, 1000, overlapping, 300, 0, 40));
    assertNull(PerchSpace.gap(0, 1000, overlapping, 401, 0, 40));
    assertNull(PerchSpace.gap(0, 1000, List.of(span(0, 1000)), 1, 0, 40));
  }

  @Test
  void controlsTakeRoomButFillersAndHiddenControlsDoNot() {
    JLayeredPane base = new JLayeredPane();
    base.setSize(1000, 100);
    JPanel strip = new JPanel(null);
    strip.setBounds(0, 10, 1000, 40);
    base.add(strip);
    JButton button = new JButton("A");
    button.setBounds(0, 0, 100, 30);
    strip.add(button);
    Box.Filler filler = new Box.Filler(new Dimension(), new Dimension(), new Dimension());
    filler.setBounds(500, 0, 100, 30);
    strip.add(filler);
    JButton hidden = new JButton("B");
    hidden.setBounds(300, 0, 100, 30);
    hidden.setVisible(false);
    strip.add(hidden);
    JButton gear = new JButton("C");
    gear.setBounds(960, 0, 40, 30);
    strip.add(gear);

    assertEquals(new Rectangle(100, 10, 860, 40), PerchSpace.free(base, 200, strip));
    strip.setVisible(false);
    assertNull(PerchSpace.free(base, 200, strip));
  }

  private static Rectangle span(int from, int to) {
    return new Rectangle(from, 0, to - from, 10);
  }
}
