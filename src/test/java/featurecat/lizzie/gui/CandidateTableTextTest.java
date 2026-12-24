package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CandidateTableTextTest {
  @Test
  void playedMoveShowsItsValueThenTheGapToTheBestMove() {
    assertEquals("99.2 ↓0.1", CandidateTableText.valueWithDifference(99.2, -0.1));
    assertEquals("7.3 ↑0.4", CandidateTableText.valueWithDifference(7.3, 0.42));
    assertEquals("7.3", CandidateTableText.valueWithDifference(7.3, -0.04));
  }

  @Test
  void tablesReadTheGapBackToColourThePlayedMove() {
    assertEquals(
        -12.5,
        CandidateTableText.differenceIn(CandidateTableText.valueWithDifference(80.2, -12.5)),
        1e-9);
    assertEquals(
        0.4,
        CandidateTableText.differenceIn(CandidateTableText.valueWithDifference(7.3, 0.42)),
        1e-9);
    assertEquals(
        0,
        CandidateTableText.differenceIn(CandidateTableText.valueWithDifference(7.3, -0.04)),
        1e-9);
    assertEquals(0, CandidateTableText.differenceIn("Pass"), 1e-9);
    assertEquals(0, CandidateTableText.differenceIn(null), 1e-9);
  }

  @Test
  void aNarrowColumnKeepsTheValueWhole() {
    String cell = CandidateTableText.valueWithDifference(54.2, -0.1);
    assertEquals("54.2 ↓0.1", CandidateTableText.fitting(cell, String::length, 9));
    assertEquals("54.2", CandidateTableText.fitting(cell, String::length, 8));
    assertEquals("7.3 ↑0.4", CandidateTableText.fitting("7.3 ↑0.4", String::length, 8));
    assertEquals("12345", CandidateTableText.fitting("12345", String::length, 3));
  }

  @Test
  void aNarrowRankColumnKeepsTheMove() {
    assertEquals("3  G15", CandidateTableText.fittingMove("3", "G15", String::length, 6));
    assertEquals("3 G15", CandidateTableText.fittingMove("3", "G15", String::length, 5));
    assertEquals("G15", CandidateTableText.fittingMove("3", "G15", String::length, 4));
    assertEquals("3", CandidateTableText.fittingMove("3", "pass", String::length, 1));
  }
}
