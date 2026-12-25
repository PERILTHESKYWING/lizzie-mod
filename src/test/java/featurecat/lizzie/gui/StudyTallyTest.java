package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyTallyTest {
  private static final StudyTally.Count SLIPS = count(2, "Slip");
  private static final StudyTally.Count STRETCHES = count(1, "Stretch");

  private static StudyTally.Count count(int number, String word) {
    return new StudyTally.Count(number, word, Color.RED, null);
  }

  @Test
  void theWordsStandBesideTheirNumbersOnlyWhereHeightIsShortAndTheWidthIsThere() throws Exception {
    StudyEdt.run(
        () -> {
          StudyTally column = new StudyTally(i -> {});
          column.show(List.of(SLIPS, STRETCHES));
          StudyTally low = new StudyTally(i -> {}, true);
          low.show(List.of(SLIPS, STRETCHES));

          int high = column.heightFor(300);
          assertTrue(low.heightFor(300) < high);
          assertEquals(high, low.heightFor(100));
        });
  }
}
