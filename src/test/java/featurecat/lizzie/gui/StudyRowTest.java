package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.awt.Dimension;
import java.util.stream.IntStream;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;

class StudyRowTest {
  private static JComponent part(int width) {
    JPanel part = new JPanel();
    part.setPreferredSize(new Dimension(width, 30));
    return part;
  }

  private static int[] widths(StudyRow row, int width) {
    row.setSize(width, 30);
    row.doLayout();
    return IntStream.range(0, row.getComponentCount())
        .map(i -> row.getComponent(i).getWidth())
        .toArray();
  }

  @Test
  void partsAreEquallyWideWhileTheyFit() {
    StudyRow row = StudyRow.equal(10, part(40), part(90), part(60));
    assertArrayEquals(new int[] {100, 100, 100}, widths(row, 320));
  }

  @Test
  void aWidePartTakesFromTheOthersInsteadOfBeingCut() {
    StudyRow row = StudyRow.equal(10, part(40), part(130), part(70));
    assertArrayEquals(new int[] {60, 150, 90}, widths(row, 320));
  }
}
