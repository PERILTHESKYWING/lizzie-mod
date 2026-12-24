package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
