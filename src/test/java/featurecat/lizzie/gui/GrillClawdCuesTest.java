package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.gui.GrillMeController.Phase;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import org.junit.jupiter.api.Test;

class GrillClawdCuesTest {
  @Test
  void clawdWavesWhenGrillMeOpensAndThenOnlyReactsToChanges() {
    GrillClawdCues.Moment setup = moment(Phase.SETUP, null, false, 0);

    assertEquals(Act.HELLO, GrillClawdCues.reaction(null, setup));
    assertNull(GrillClawdCues.reaction(setup, setup));
    assertEquals(Mood.IDLE, GrillClawdCues.mood(setup));
  }

  @Test
  void eachRatingHasItsOwnReaction() {
    GrillClawdCues.Moment checking = moment(Phase.CHECKING, null, false, 0);
    assertEquals(Mood.THINKING, GrillClawdCues.mood(checking));

    assertEquals(Act.STAR, react(checking, award(GrillVerdict.PERFECT, false, true)));
    assertEquals(Act.NOD, react(checking, award(GrillVerdict.PERFECT, false, false)));
    assertEquals(Act.NOD, react(checking, award(GrillVerdict.GREAT, false, true)));
    assertEquals(Act.NOD, react(checking, award(GrillVerdict.GOOD, false, true)));
    assertEquals(Act.HMM, react(checking, award(GrillVerdict.BETTER, false, true)));
    assertEquals(Act.OOPS, react(checking, award(GrillVerdict.MISS, false, true)));
    assertEquals(Act.OOPS, react(checking, award(GrillVerdict.MISS, true, true)));
  }

  @Test
  void theSameAwardIsNotCheeredTwiceButARetryWithEqualValuesIs() {
    GrillSession.Award first = award(GrillVerdict.GREAT, false, true);
    GrillClawdCues.Moment judged = moment(Phase.JUDGED, first, false, 0);

    assertNull(GrillClawdCues.reaction(judged, moment(Phase.JUDGED, first, false, 0)));
    GrillSession.Award again = award(GrillVerdict.GREAT, false, true);
    assertEquals(Act.NOD, GrillClawdCues.reaction(judged, moment(Phase.JUDGED, again, false, 0)));
  }

  @Test
  void clawdPointsAtTheBoardWithAHintAndSweatsAfterAMiss() {
    assertEquals(Mood.HINT, GrillClawdCues.mood(moment(Phase.ANSWERING, null, true, 0)));
    assertEquals(Mood.IDLE, GrillClawdCues.mood(moment(Phase.ANSWERING, null, false, 0)));
    assertEquals(
        Mood.WORRIED,
        GrillClawdCues.mood(moment(Phase.JUDGED, award(GrillVerdict.MISS, false, true), false, 0)));
    assertEquals(
        Mood.IDLE,
        GrillClawdCues.mood(moment(Phase.JUDGED, award(GrillVerdict.GOOD, false, true), false, 0)));
    assertEquals(Mood.WORRIED, GrillClawdCues.mood(moment(Phase.NO_ENGINE, null, false, 0)));
  }

  @Test
  void theResultsCheerAGoodRoundAndComfortAToughOne() {
    GrillClawdCues.Moment judged = moment(Phase.JUDGED, null, false, 0);

    GrillClawdCues.Moment good = moment(Phase.SUMMARY, null, false, 2);
    assertEquals(Act.WIN, GrillClawdCues.reaction(judged, good));
    assertEquals(Mood.WON, GrillClawdCues.mood(good));
    assertNull(GrillClawdCues.reaction(good, good));

    GrillClawdCues.Moment tough = moment(Phase.SUMMARY, null, false, 1);
    assertEquals(Act.CHEER_UP, GrillClawdCues.reaction(judged, tough));
    assertEquals(Mood.LOST, GrillClawdCues.mood(tough));
  }

  @Test
  void theMarkTakesTheColourOfTheRating() {
    GrillSession.Award miss = award(GrillVerdict.MISS, true, true);
    assertEquals(
        GrillMeStyle.verdictColor(GrillVerdict.MISS, true),
        GrillClawdCues.mark(moment(Phase.JUDGED, miss, false, 0)));
  }

  private static Act react(GrillClawdCues.Moment before, GrillSession.Award award) {
    return GrillClawdCues.reaction(before, moment(Phase.JUDGED, award, false, 0));
  }

  private static GrillClawdCues.Moment moment(
      Phase phase, GrillSession.Award award, boolean hinted, int stars) {
    return new GrillClawdCues.Moment(
        phase, award, award == null ? null : award.grade(), hinted, false, stars);
  }

  private static GrillSession.Award award(
      GrillVerdict verdict, boolean gameMove, boolean firstTry) {
    GrillGrade grade =
        new GrillGrade(
            gameMove ? "D4" : "Q16", verdict, 0, Double.NaN, "Q16", false, gameMove, 400, false);
    return new GrillSession.Award(grade, firstTry ? 100 : 0, 0, firstTry ? 1 : 0, firstTry);
  }
}
