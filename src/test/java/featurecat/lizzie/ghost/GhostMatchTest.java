package featurecat.lizzie.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.ghost.GhostMatch.Part;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.PlayStrength;
import featurecat.lizzie.training.Reading;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class GhostMatchTest {
  private static final int LAMBDAS = GhostMatch.LAMBDAS.length;

  /** The ghost loses 1.5 points a move at the first lambda and 0.1 less at each of the next. */
  static GhostSample sample(int move, double player) {
    double[] ghost = new double[LAMBDAS];
    boolean[] guessed = new boolean[LAMBDAS];
    for (int i = 0; i < LAMBDAS; i++) {
      ghost[i] = 1.5 - 0.1 * i;
      guessed[i] = move % 2 == 0;
    }
    return new GhostSample("game", move, player, ghost, guessed, move % 4 == 0);
  }

  private static GhostMatch match(int count, double player) {
    List<GhostSample> samples = new ArrayList<>();
    for (int i = 1; i <= count; i++) samples.add(sample(i, i % 2 == 0 ? 0 : 2 * player));
    return new GhostMatch(samples);
  }

  @Test
  void theGhostReadsAsFarAsItTakesToLoseAsMuchAsThePlayer() {
    GhostMatch match = match(200, 0.75);
    assertTrue(match.isKnown());
    assertEquals(0.75, match.player(), 1e-9);
    assertEquals(0.75, match.ghost(match.reading()), 1e-9, "exactly the same");
    double lambda = match.reading().usual();
    assertTrue(lambda < 0.7 && lambda > 0.5, "between the 8th and the 9th: " + lambda);
    assertEquals(0.5, match.guessed(), 1e-9);
    assertEquals(0.25, match.usual(), 1e-9);
    assertEquals(0.75 / Math.sqrt(199), match.doubt(), 1e-9);
  }

  @Test
  void aStrongerGhostLosesLessWithEachRank() {
    GhostMatch match = match(200, 0.75);
    double before = match.player();
    for (int above = 1; above <= 3; above++) {
      double now = match.ghost(match.reading(above));
      assertTrue(now < before - 0.02, above + ": " + now);
      before = now;
    }
  }

  @Test
  void withTooFewMovesTheRankIsAllThereIs() {
    GhostMatch match = match(GhostMatch.ENOUGH - 1, 0.75);
    assertFalse(match.isKnown());
    assertEquals(Reading.even(PlayStrength.OWN), match.reading());
    assertTrue(match.reading(1).usual() < PlayStrength.OWN);
    assertEquals(Reading.even(PlayStrength.OWN), new GhostMatch(List.of()).reading());
  }

  @Test
  void whatNoLambdaReachesGetsTheNearestOne() {
    assertEquals(Reading.even(Reading.MOST), match(200, 4).reading());
    assertTrue(match(200, 4).isTooStrong(), "whoever thinks of these moves loses less");
    assertFalse(match(200, 1.5).isTooStrong());
    assertEquals(Reading.even(Reading.LEAST), match(200, 0.01).reading());
  }

  @Test
  void thePartsOfAGameAreCountedApart() {
    List<GhostSample> samples = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      samples.add(sample(50, 0.2));
      samples.add(sample(51, 0.6));
      samples.add(sample(150, 1.0));
    }
    GhostMatch match = new GhostMatch(samples);
    assertEquals(0.2, match.player(Part.OPENING), 1e-9);
    assertEquals(0.8, match.player(Part.MIDDLE), 1e-9);
    assertTrue(Double.isNaN(match.player(Part.ENDGAME)), "nobody looked");
    assertTrue(Double.isNaN(match.ghost(Part.ENDGAME, Reading.even(1))));
    assertEquals(0.6, match.ghost(match.reading()), 1e-9);
    assertEquals(0.6, match.ghost(Part.OPENING, match.reading()), 1e-9, "one lambda for all");
  }

  @Test
  void aPartOfWhichEnoughIsKnownGetsAStrengthOfItsOwn() {
    List<GhostSample> samples = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      samples.add(sample(10, 0.2));
      samples.add(sample(11, 0.4));
      samples.add(sample(100, 0.8));
      if (i < 50) samples.add(sample(200, 1.2));
    }
    GhostMatch match = new GhostMatch(samples);
    Reading reading = match.reading();
    assertEquals(0.3, match.ghost(Part.OPENING, reading), 1e-9);
    assertTrue(reading.opening() < reading.middle());
    assertEquals(reading.middle(), reading.endgame(), "too few of either");
    assertEquals(match.player(), match.ghost(reading), 1e-9, "the same in all, too");
  }

  @Test
  void aGhostTakesItsStrengthFromTheMatch() {
    Ghost ghost = new Ghost("", StudyRank.dan(9), false, new PlayerHabits(true));
    assertEquals(PlayStrength.ofRank(9), ghost.strength());
    Ghost known = ghost.measured(match(200, 0.75));
    assertEquals(known.match().reading(), known.strength().reading());
    assertTrue(known.strength(2).reading().usual() < known.strength(1).reading().usual());
    assertEquals("rank_9d", known.profile());
    Ghost weaker = known.weaker();
    assertEquals("rank_8d", weaker.profile());
    assertEquals(StudyRank.dan(9), weaker.rank(), "they are still called what they are called");
    assertFalse(weaker.match().isKnown(), "it was another ghost that was measured");
  }

  @Test
  void whatIsKeptInAFileComesBackAsItWas() {
    GhostSample sample = sample(4, 1.25);
    GhostSample back = GhostSample.read(new JSONObject(sample.json().toString()));
    assertEquals(sample.game(), back.game());
    assertEquals(4, back.move());
    assertEquals(1.25, back.player());
    Assertions.assertArrayEquals(sample.ghost(), back.ghost(), 1e-9);
    Assertions.assertArrayEquals(sample.guessed(), back.guessed());
    assertTrue(back.usual());
    JSONObject other = sample.json();
    other.getJSONArray("ghost").remove(0);
    Assertions.assertThrows(JSONException.class, () -> GhostSample.read(other));
  }
}
