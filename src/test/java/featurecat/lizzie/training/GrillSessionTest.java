package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GrillSessionTest {
  private static GrillSession session(int puzzles) {
    List<GrillPuzzle> list = new java.util.ArrayList<>();
    for (int i = 0; i < puzzles; i++) {
      list.add(new GrillPuzzle(10 + i, true, "D4", 20, Double.NaN));
    }
    return new GrillSession(GrillPicker.Side.BLACK, list);
  }

  private static GrillGrade grade(GrillVerdict verdict) {
    return new GrillGrade("Q16", verdict, 0, Double.NaN, "Q16", false, false, 400, false);
  }

  @Test
  void firstTrySolvesBuildAStreakWithABonus() {
    GrillSession session = session(3);
    GrillSession.Award first = session.answer(grade(GrillVerdict.PERFECT));
    assertEquals(100, first.total());
    assertEquals(1, first.streak());
    session.next();
    GrillSession.Award second = session.answer(grade(GrillVerdict.GREAT));
    assertEquals(80, second.points());
    assertEquals(10, second.streakBonus());
    assertEquals(190, session.score());
    assertEquals(2, session.bestStreak());
  }

  @Test
  void onlyTheFirstTryScores() {
    GrillSession session = session(2);
    GrillSession.Award miss = session.answer(grade(GrillVerdict.MISS));
    assertTrue(miss.firstTry());
    assertEquals(GrillSession.Outcome.MISSED, session.current().outcome());
    GrillSession.Award retry = session.answer(grade(GrillVerdict.PERFECT));
    assertFalse(retry.firstTry());
    assertEquals(0, retry.total());
    assertEquals(GrillSession.Outcome.SOLVED_ON_RETRY, session.current().outcome());
    assertEquals(GrillVerdict.PERFECT, session.current().best().verdict());
    assertEquals(GrillVerdict.MISS, session.current().first().verdict());
    assertEquals(0, session.score());
    assertEquals(0, session.streak());
  }

  @Test
  void aHintHalvesThePoints() {
    GrillSession session = session(1);
    session.hint();
    assertEquals(50, session.answer(grade(GrillVerdict.PERFECT)).points());
    assertTrue(session.current().hinted());
  }

  @Test
  void aBetterAnswerIsPartialAndBreaksTheStreak() {
    GrillSession session = session(2);
    session.answer(grade(GrillVerdict.PERFECT));
    session.next();
    GrillSession.Award award = session.answer(grade(GrillVerdict.BETTER));
    assertEquals(20, award.points());
    assertEquals(0, award.streak());
    assertEquals(GrillSession.Outcome.PARTIAL, session.current().outcome());
  }

  @Test
  void revealingBeforeAnsweringGivesThePuzzleUp() {
    GrillSession session = session(2);
    session.answer(grade(GrillVerdict.PERFECT));
    session.next();
    session.reveal();
    assertEquals(GrillSession.Outcome.MISSED, session.current().outcome());
    assertEquals(0, session.streak());
    assertEquals(0, session.answer(grade(GrillVerdict.PERFECT)).total(), "no points after");
  }

  @Test
  void skippingAndFinishingCountAsSkipped() {
    GrillSession session = session(3);
    session.skip();
    assertEquals(1, session.index());
    session.finish();
    assertTrue(session.finished());
    assertNull(session.current());
    assertEquals(3, session.count(GrillSession.Outcome.SKIPPED));
    assertEquals(3, session.notSolvedFirstTry().size());
  }

  @Test
  void starsFollowTheShareSolvedAtTheFirstTry() {
    GrillSession session = session(5);
    for (int i = 0; i < 4; i++) {
      session.answer(grade(GrillVerdict.GOOD));
      session.next();
    }
    session.answer(grade(GrillVerdict.MISS));
    session.next();
    assertEquals(3, session.stars());
    assertEquals(
        List.of(14), session.notSolvedFirstTry().stream().map(GrillPuzzle::moveNumber).toList());
    assertEquals(0, session(0).stars());
  }

  @Test
  void theMaximumScoreAssumesAPerfectStreak() {
    assertEquals(100 + 110 + 120, session(3).maxScore());
  }

  @Test
  void eachFoundMoveOfAFightAddsABonusOnTheFirstTry() {
    GrillSession session = session(2);
    session.answer(grade(GrillVerdict.PERFECT));
    GrillSession.Award second = session.fightMove(grade(GrillVerdict.GREAT), false);
    assertEquals(30, second.points());
    assertTrue(second.firstTry());
    assertEquals(15, session.fightMove(grade(GrillVerdict.GOOD), true).points(), "a hint halves");
    assertEquals(145, session.score());
    assertEquals(GrillSession.Outcome.SOLVED, session.current().outcome());
    assertEquals(1, session.streak());
  }

  @Test
  void aMissedMoveLosesTheFightButKeepsThePoints() {
    GrillSession session = session(2);
    session.answer(grade(GrillVerdict.PERFECT));
    session.fightMove(grade(GrillVerdict.GOOD), false);
    GrillSession.Award miss = session.fightMove(grade(GrillVerdict.MISS), false);
    assertEquals(0, miss.total());
    assertEquals(GrillSession.Outcome.PARTIAL, session.current().outcome());
    assertEquals(0, session.streak());
    assertEquals(130, session.score(), "the score never goes down");
    assertEquals(0, session.fightMove(grade(GrillVerdict.PERFECT), false).total(), "lost is lost");
  }

  @Test
  void fightsOnLaterTriesScoreNothing() {
    GrillSession session = session(1);
    session.answer(grade(GrillVerdict.MISS));
    session.answer(grade(GrillVerdict.PERFECT));
    GrillSession.Award later = session.fightMove(grade(GrillVerdict.PERFECT), false);
    assertFalse(later.firstTry());
    assertEquals(0, later.total());
    session.loseFight();
    assertEquals(GrillSession.Outcome.SOLVED_ON_RETRY, session.current().outcome());
  }
}
