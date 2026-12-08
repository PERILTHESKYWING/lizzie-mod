package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.CandidateLabels.SCORE;
import static featurecat.lizzie.gui.CandidateLabels.VISITS;
import static featurecat.lizzie.gui.CandidateLabels.WINRATE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CandidateLabelsTest {
  @Test
  void smallSquaresHoldFewerRows() {
    assertEquals(3, CandidateLabels.maxRows(60));
    assertEquals(3, CandidateLabels.maxRows(CandidateLabels.THREE_ROWS_MIN_SQUARE));
    assertEquals(2, CandidateLabels.maxRows(CandidateLabels.THREE_ROWS_MIN_SQUARE - 1));
    assertEquals(2, CandidateLabels.maxRows(CandidateLabels.TWO_ROWS_MIN_SQUARE));
    assertEquals(1, CandidateLabels.maxRows(CandidateLabels.TWO_ROWS_MIN_SQUARE - 1));
  }

  @Test
  void aLargeSquareKeepsEveryField() {
    List<Integer> fields = List.of(SCORE, VISITS, WINRATE);
    assertEquals(fields, CandidateLabels.fitToSquare(fields, 40));
  }

  @Test
  void visitsGoFirstThenScoreAndTheUsersOrderStays() {
    List<Integer> fields = List.of(SCORE, VISITS, WINRATE);
    assertEquals(List.of(SCORE, WINRATE), CandidateLabels.fitToSquare(fields, 25));
    assertEquals(List.of(WINRATE), CandidateLabels.fitToSquare(fields, 15));
    assertEquals(List.of(VISITS, SCORE), CandidateLabels.fitToSquare(List.of(VISITS, SCORE), 25));
    assertEquals(List.of(SCORE), CandidateLabels.fitToSquare(List.of(VISITS, SCORE), 15));
  }

  @Test
  void aSingleFieldIsNeverDropped() {
    assertEquals(List.of(VISITS), CandidateLabels.fitToSquare(List.of(VISITS), 10));
  }
}
