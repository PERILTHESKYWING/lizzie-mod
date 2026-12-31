package featurecat.lizzie.ghost;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyQuery;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PlayerHabitsTest {
  private static int at(String move) {
    return StudyQuery.point(move, 19, 19);
  }

  /** A game with these moves in turn, Black first. */
  private static PlayedGame game(String... moves) {
    int[] points = Arrays.stream(moves).mapToInt(PlayerHabitsTest::at).toArray();
    boolean[] black = new boolean[points.length];
    for (int i = 0; i < black.length; i++) black[i] = i % 2 == 0;
    GameMetadata info =
        new GameMetadata("", "", "", "", "", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");
    return new PlayedGame("g", info, new GoPosition(19, 19), points, black);
  }

  private static double[] even(int count) {
    double[] usual = new double[count];
    Arrays.fill(usual, 1.0 / count);
    return usual;
  }

  @Test
  void withoutGamesEveryMoveIsAsLikelyAsForAnyone() {
    double[] usual = {0.5, 0.3, 0.2};
    int[] points = {at("Q16"), at("R16"), at("K10")};
    assertArrayEquals(
        usual, new PlayerHabits().odds(new GoPosition(19, 19), true, points, usual), 1e-12);
  }

  @Test
  void theirOpeningIsKnownWhicheverWayItLiesAndWhateverColourTheyHave() {
    PlayerHabits habits = new PlayerHabits();
    for (int i = 0; i < 5; i++) habits.add(game("D17", "Q4"), true); // the 3-4 point
    int[] points = {at("Q16"), at("R16"), at("K10")};
    double[] odds = habits.odds(new GoPosition(19, 19), true, points, even(3));
    assertTrue(odds[1] > 0.75, "R16 is D17 turned: " + odds[1]);
    assertEquals(1, Arrays.stream(odds).sum(), 1e-9);

    PlayerHabits white = new PlayerHabits();
    for (int i = 0; i < 5; i++) white.add(game("Q16", "D3"), false);
    double[] answer =
        white.odds(game("D4").after(1), false, new int[] {at("Q17"), at("Q16")}, even(2));
    assertTrue(answer[0] > 0.75, "the far corner, and the side it faces: " + answer[0]);
  }

  @Test
  void ofTheStrongestOnlyTheVerySamePositionIsRemembered() {
    PlayerHabits habits = new PlayerHabits(true);
    for (int i = 0; i < 30; i++) {
      habits.add(game("K10", "K11", "L11", "C3", "Q4", "Q5", "R5", "C10"), true);
    }
    GoPosition other = game("D10", "D11").after(2);
    int[] points = {at("E11"), at("E10")};
    assertArrayEquals(even(2), habits.odds(other, true, points, even(2)), 1e-12, "not the shape");
    int[] next = {at("L11"), at("L10")};
    double[] same = habits.odds(game("K10", "K11").after(2), true, next, even(2));
    assertTrue(same[0] > 0.9, Arrays.toString(same));
    assertEquals(30, habits.known(game("K10", "K11").after(2), true, at("L11")).times());
  }

  @Test
  void aGameItLearntFromCanBeForgottenForItsOwnPositions() {
    GoPosition start = new GoPosition(19, 19);
    int[] points = {at("Q16"), at("R16"), at("K10")};
    for (boolean onlyPositions : new boolean[] {true, false}) {
      PlayerHabits one = new PlayerHabits(onlyPositions);
      one.add(game("R16"), true);
      double[] known = one.odds(start, true, points, even(3));
      double[] forgotten = one.odds(start, true, points, even(3), at("R16"));
      assertTrue(known[1] > 0.5, Arrays.toString(known));
      assertEquals(1.0 / 3, forgotten[1], 0.06, "nothing else speaks for the move");
      one.add(game("R16"), true);
      double[] twice = one.odds(start, true, points, even(3), at("R16"));
      assertEquals(known[1], twice[1], 0.06, "the other game still counts");
    }
  }

  @Test
  void aCornerIsKnownWhenTheRestOfTheBoardIsNew() {
    PlayerHabits habits = new PlayerHabits();
    // After the low approach to a 4-4 stone the player always takes two spaces back.
    for (int i = 0; i < 6; i++) habits.add(game("Q16", "D4", "D16", "R14", "R17"), true);
    GoPosition other = game("D4", "K10", "Q4", "C6", "C10", "F3").after(6);
    int[] points = {at("F3"), at("C3"), at("K4")};
    // C6 against D4 is R14 against Q16 turned; White has F3 too, so use a board without it.
    GoPosition same = game("D4", "K10", "Q4", "C6").after(4);
    double[] odds = habits.odds(same, true, points, even(3));
    assertTrue(odds[1] > 1.6 * odds[0], Arrays.toString(odds));
    assertEquals(1.0 / 3, odds[2], 0.05, "the corner says nothing about the rest of the board");
    double[] unknown = habits.odds(other, true, new int[] {at("C3"), at("E3")}, even(2));
    assertEquals(0.5, unknown[0], 0.15, "with another stone it is another corner");
  }

  @Test
  void aShapeTheyLikeMoreThanTheirOpponentsDoIsLikelierEverywhere() {
    PlayerHabits habits = new PlayerHabits();
    // The player always hanes at the head of the stone, the opponent never does.
    for (int i = 0; i < 30; i++) {
      habits.add(game("K10", "K11", "L11", "C3", "Q4", "Q5", "R5", "C10"), true);
    }
    GoPosition board = game("D10", "D11").after(2);
    int[] points = {at("E11"), at("E10")};
    double[] odds = habits.odds(board, true, points, even(2));
    assertTrue(odds[0] > 1.3 * odds[1], Arrays.toString(odds));
  }

  @Test
  void smallBoardsAndOtherSizesAreLeftAlone() {
    PlayerHabits habits = new PlayerHabits();
    habits.add(game("Q16", "D4"), true);
    double[] usual = {0.6, 0.4};
    assertArrayEquals(
        usual, habits.odds(new GoPosition(13, 13), true, new int[] {0, 1}, usual), 1e-12);
  }
}
