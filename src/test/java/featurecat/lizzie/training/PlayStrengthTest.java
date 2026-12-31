package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PlayStrengthTest {
  @Test
  void aRankPlaysLikeTheCoachsLevelOfThatRank() {
    for (CoachLevel level :
        new CoachLevel[] {CoachLevel.KYU_1, CoachLevel.DAN_3, CoachLevel.DAN_9}) {
      int rank = level.kind() == CoachLevel.Kind.KYU ? 1 - level.rank() : level.rank();
      PlayStrength strength = PlayStrength.ofRank(rank);
      assertEquals(level.play(), strength.play(), level.name());
      assertEquals(level, strength.level());
    }
  }

  @Test
  void professionalsThinkOfTheirOwnMoves() {
    assertEquals(PlayStrength.PROFESSIONALS, PlayStrength.ofProfessional().play().profile());
    assertEquals(CoachLevel.DAN_10, PlayStrength.ofProfessional().level());
  }

  @Test
  void aLowerOneThinksOfTheNextRanksMovesAndReadsAsFar() {
    PlayStrength professional = PlayStrength.ofProfessional().reading(Reading.even(0.8));
    assertEquals(new PlayStrength(9, false, Reading.even(0.8)), professional.lower());
    assertEquals("rank_8d", professional.lower().lower().profile());
    assertEquals("rank_1k", PlayStrength.ofRank(1).lower().profile());
    PlayStrength weakest = PlayStrength.ofRank(-40);
    assertEquals("rank_17k", weakest.profile());
    assertEquals(weakest, weakest.lower());
  }

  @Test
  void readingFurtherIsAHigherLevel() {
    PlayStrength six = PlayStrength.ofRank(6);
    assertEquals(CoachLevel.STRONG_DAN_6, six.reading(Reading.even(1.2)).level());
    assertEquals(CoachLevel.DAN_8, six.reading(Reading.even(0.25)).level());
    assertEquals(
        CoachLevel.DAN_11, PlayStrength.ofProfessional().reading(Reading.even(0.1)).level());
    assertEquals(Reading.LEAST, six.reading(Reading.even(0)).reading().endgame());
  }

  @Test
  void everyPartOfTheGameIsReadAsFarAsThePlayerDoes() {
    PlayStrength strength = PlayStrength.ofRank(9).reading(new Reading(0.1, 0.4, 1.6));
    HumanSlPlaySettings play = strength.play();
    assertEquals(0.1, play.at(1).piklLambda());
    assertEquals(0.1, play.at(50).piklLambda());
    assertEquals(0.4, play.at(51).piklLambda());
    assertEquals(0.4, play.at(150).piklLambda());
    assertEquals(1.6, play.at(151).piklLambda());
    assertEquals(0.4, play.piklLambda(), 1e-9, "what the search itself is told");
    assertEquals(play.profile(), play.at(200).profile());
    HumanSlPlaySettings plain = PlayStrength.ofRank(9).play();
    assertEquals(plain, plain.at(200));
  }

  @Test
  void itCanBeKeptAndSent() {
    PlayStrength strength = PlayStrength.ofProfessional().reading(new Reading(0.1, 0.4, 1.6));
    assertEquals(strength, PlayStrength.read(new JSONObject(strength.json().toString())));
  }
}
