package featurecat.lizzie.opponent;

import static featurecat.lizzie.opponent.TurnFixture.board;
import static featurecat.lizzie.opponent.TurnFixture.option;
import static featurecat.lizzie.opponent.TurnFixture.turn;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OpponentStylesTest {
  /** A quiet extension, a contact move, a centre move and a corner move. */
  private static final String STONES = "B:Q16 B:Q4 W:D16 W:D4";

  @Test
  void aSavedStyleComesBackAndAnUnknownOnePlaysNaturally() {
    Set<String> ids = new HashSet<>();
    for (OpponentStyle style : OpponentStyles.ALL) {
      assertSame(style, OpponentStyles.named(style.id()));
      assertTrue(ids.add(style.id()), style.id());
    }
    assertSame(OpponentStyles.NATURAL, OpponentStyles.named("ghost"));
    assertSame(OpponentStyles.NATURAL, OpponentStyles.named(null));
  }

  @Test
  void naturalLeavesTheOddsAlone() {
    Turn turn = turn(board(STONES), option("Q10", 0.6, 0.0), option("E4", 0.4, 0.5));

    assertArrayEquals(
        new double[] {0.6, 0.4},
        StyleWeights.apply(OpponentStyles.NATURAL, turn, new double[] {0.6, 0.4}),
        1e-12);
  }

  @Test
  void theFighterGoesForContactAndTheSolidPlayerDoesNot() {
    // E4 touches the player's stone; R10 is far from everything.
    double contact = ratio(OpponentStyles.FIGHTER, "E4", "R10");
    assertTrue(contact > 2.5, "fighter " + contact);
    assertTrue(ratio(OpponentStyles.SOLID, "E4", "R10") < 0.7);
  }

  @Test
  void theFighterCuts() {
    double cut = ratio(OpponentStyles.FIGHTER, "D5", "F4", "W:D4 W:E5 B:D6 B:G4");
    assertTrue(cut > 1.3, "cut " + cut);
  }

  @Test
  void territoryTakesTheThirdLineAndInfluenceTheCentre() {
    assertTrue(ratio(OpponentStyles.TERRITORY, "C3", "K7") > 4.0);
    assertTrue(ratio(OpponentStyles.INFLUENCE, "K7", "C7") > 3.0);
    assertTrue(ratio(OpponentStyles.INFLUENCE, "K4", "K3") > 2.0);
  }

  @Test
  void openingStylesAreGoneInTheEndgame() {
    OpponentBoard late = board(STONES, 230);
    for (OpponentStyle style : List.of(OpponentStyles.TERRITORY, OpponentStyles.INFLUENCE)) {
      double[] appeal = style.appeal(turn(late, option("C3", 0.5, 0.0), option("K10", 0.5, 0.0)));
      assertEquals(appeal[0], appeal[1], 1e-12, style.id());
    }
  }

  @Test
  void aStyleNeverFavoursAMoveThatLosesMoreThanALittle() {
    Turn turn = turn(board(STONES), option("R10", 0.5, 0.0), option("E4", 0.5, 6.0));

    double[] odds = StyleWeights.apply(OpponentStyles.FIGHTER, turn, new double[] {0.5, 0.5});

    double fair =
        StyleWeights.apply(
            OpponentStyles.FIGHTER,
            turn(board(STONES), option("R10", 0.5, 0.0), option("E4", 0.5, 0.0)),
            new double[] {0.5, 0.5})[1];
    assertTrue(odds[1] < fair, "the losing contact move gains less");
    double[] appeal = OpponentStyles.FIGHTER.appeal(turn);
    assertEquals(1.0 / appeal[0], odds[1] / odds[0], 1e-9, "its own liking is capped at 1");
  }

  @Test
  void theOddsKeepTheirSumSoThatPassingStaysAsLikely() {
    for (OpponentStyle style : OpponentStyles.ALL) {
      double[] odds =
          StyleWeights.apply(
              style,
              turn(board(STONES), option("R10", 0.3, 0.0), option("E4", 0.4, 1.0)),
              new double[] {0.3, 0.4});
      assertEquals(0.7, odds[0] + odds[1], 1e-12, style.id());
    }
  }

  /** How much more the style likes {@code first} than {@code second}. */
  private static double ratio(OpponentStyle style, String first, String second) {
    return ratio(style, first, second, STONES);
  }

  private static double ratio(OpponentStyle style, String first, String second, String stones) {
    double[] appeal =
        style.appeal(turn(board(stones), option(first, 0.5, 0.0), option(second, 0.5, 0.0)));
    return appeal[0] / appeal[1];
  }
}
