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
  void aStylePicksAmongGoodMovesAndAmongMistakesButPlaysNoWorse() {
    // E4 and D5 touch the player's stones, the others are far away.
    Turn turn =
        turn(
            board(STONES),
            option("R10", 0.4, 0.0),
            option("E4", 0.2, 1.0),
            option("K10", 0.2, 3.0),
            option("D5", 0.1, 4.0),
            option("L10", 0.1, 9.0));
    double[] plain = {0.4, 0.2, 0.2, 0.1, 0.1};

    double[] odds = StyleWeights.apply(OpponentStyles.FIGHTER, turn, plain);

    assertEquals(0.6, odds[0] + odds[1], 1e-12, "the good moves keep their odds");
    assertEquals(0.3, odds[2] + odds[3], 1e-12, "the small mistakes too");
    assertEquals(0.1, odds[4], 1e-12, "and the big ones");
    assertTrue(odds[1] > odds[0] && odds[3] > odds[2], "contact wins within its kind");
  }

  @Test
  void onRealBoardsAMoveFarFromTheFightStaysPossible() {
    double[] odds =
        StyleWeights.apply(
            OpponentStyles.FIGHTER,
            turn(board(STONES), option("R10", 0.5, 0.0), option("E4", 0.5, 0.0)),
            new double[] {0.5, 0.5});

    assertTrue(odds[0] > 0.01, "a liking has a limit: " + odds[0]);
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
