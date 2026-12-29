package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import featurecat.lizzie.analysis.MoveData;
import java.util.List;
import org.junit.jupiter.api.Test;

class CandidateTableTextTest {
  @Test
  void theMovePlayedDoesNotTakeAwayFromTheOtherMovesShares() {
    MoveData best = move("Q16", 800);
    MoveData second = move("D4", 200);
    List<MoveData> searched = List.of(best, second);
    // The position after D4 was searched for itself: that is what its row tells, not a share.
    MoveData played = move("D4", 5000);
    played.isNextMove = true;

    assertEquals("80.0", CandidateTableText.share(best, searched));
    assertEquals("20.0", CandidateTableText.share(second, searched));
    assertEquals("20.0", CandidateTableText.share(played, searched));
    assertEquals("0.0", CandidateTableText.share(move("K10", 5000), searched));
  }

  @Test
  void theMarkOfTheMovePlayedGoesWhenTheGameGoesOnElsewhere() {
    MoveData best = move("Q16", 800);
    best.isNextMove = true;

    assertEquals(List.of(best), CandidateTableText.rows(List.of(best)));
    assertFalse(best.isNextMove);
    assertEquals(0, CandidateTableText.rows(null).size());
  }

  private static MoveData move(String coordinate, int visits) {
    MoveData move = new MoveData();
    move.coordinate = coordinate;
    move.playouts = visits;
    return move;
  }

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
