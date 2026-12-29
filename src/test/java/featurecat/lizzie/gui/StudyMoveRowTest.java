package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StudyMoveRowTest {
  @Test
  void aLongWordTakesASecondLine() throws Exception {
    StudyEdt.run(
        () -> {
          StudyMoveRow row = new StudyMoveRow(27, "", () -> {});
          int one = row.heightFor(300);
          row.setWord("Slip", StudyUi.TEXT);
          assertEquals(one, row.heightFor(300));
          row.setWord("Black loses 24 points and the lead", StudyUi.TEXT);
          assertTrue(row.heightFor(300) > one);
          assertEquals(one, row.heightFor(700));
        });
  }

  /** The count above the list left out the last mistake: its word had only begun to appear. */
  @Test
  void aWordCountsFromTheMomentItIsWritten() throws Exception {
    StudyEdt.run(
        () -> {
          StudyMoveRow row = new StudyMoveRow(27, "", () -> {});
          row.setWord("Slip", StudyUi.TEXT);
          assertFalse(row.isWritten());
          row.write(true);
          assertTrue(row.isWritten());
          row.wipe();
          assertFalse(row.isWritten());
        });
  }

  @Test
  void aScreenReaderHearsWhatTheRowShows() {
    StudyMoveRow row = new StudyMoveRow("1850", "", () -> {});
    row.setWord(null, StudyUi.TEXT);
    assertEquals("1850", row.getAccessibleContext().getAccessibleName());
    row.setWord("D4", StudyUi.TEXT);
    row.setPoints("62%");
    assertEquals("1850 D4 62%", row.getAccessibleContext().getAccessibleName());
  }
}
