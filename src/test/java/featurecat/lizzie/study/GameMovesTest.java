package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

public class GameMovesTest {
  /** A node with a move of {@code black} at x, y (from the top left). */
  public static BoardHistoryNode move(int x, int y, boolean black, int number) {
    Stone[] stones = new Stone[19 * 19];
    java.util.Arrays.fill(stones, Stone.EMPTY);
    return new BoardHistoryNode(
        BoardData.move(
            stones,
            new int[] {x, y},
            black ? Stone.BLACK : Stone.WHITE,
            !black,
            new Zobrist(),
            number,
            new int[19 * 19],
            0,
            0,
            50,
            0));
  }

  public static MoveData candidate(String move, int order, int visits, double winrate, double lead) {
    MoveData data = new MoveData();
    data.coordinate = move;
    data.order = order;
    data.playouts = visits;
    data.winrate = winrate;
    data.scoreMean = lead;
    data.isKataData = true;
    return data;
  }

  public static void analyse(
      BoardHistoryNode node, int visits, double winrate, double lead, MoveData... moves) {
    BoardData data = node.getData();
    data.setPlayouts(visits);
    data.winrate = winrate;
    data.scoreMean = lead;
    data.isKataData = true;
    data.bestMoves = new ArrayList<>(List.of(moves));
  }

  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(move(15, 3, true, 1)); // Q16
  private final BoardHistoryNode second = first.add(move(3, 15, false, 2)); // D4
  private final BoardHistoryNode third = second.add(move(2, 16, true, 3)); // C3

  private List<GameMoves.Played> black() {
    return GameMoves.of(root, true, node -> StudyQueryTest.game());
  }

  @Test
  void aMoveTheEngineLookedAtIsJudgedInTheSameSearch() {
    analyse(
        root,
        500,
        60,
        3,
        candidate("D4", 0, 300, 60, 3),
        candidate("Q16", 1, 100, 52, 0.5),
        candidate("A1", 2, 2, 1, -30));
    analyse(first, 500, 90, 20, candidate("D4", 0, 300, 90, 20));
    StudyMove move = black().get(0).move();
    assertEquals("Q16", move.played());
    assertEquals(2.5, move.pointsLost(), 1e-9);
    assertEquals(0.08, move.winrateLost(), 1e-9);
    assertEquals(List.of("D4", "Q16"), move.choices().stream().map(c -> c.move()).toList());
    assertSame(root, black().get(0).before());
    assertTrue(GameMoves.isMistake(move));
  }

  @Test
  void anyOtherMoveIsJudgedFromThePositionAfterIt() {
    analyse(second, 400, 55, 2, candidate("Q4", 0, 300, 55, 2));
    analyse(third, 400, 62, 3.5, candidate("Q4", 0, 300, 62, 3.5));
    List<GameMoves.Played> moves = black();
    assertEquals(1, moves.size(), "the first move was not analysed");
    StudyMove move = moves.get(0).move();
    assertEquals(3, move.number());
    assertEquals(5.5, move.pointsLost(), 1e-9);
    assertEquals(0.17, move.winrateLost(), 1e-9);
    assertEquals("Q4", move.best());
  }

  @Test
  void scoresFromBlacksSideAreTurnedForWhite() {
    analyse(first, 400, 40, 4, candidate("D16", 0, 300, 40, 4), candidate("D4", 1, 80, 30, 9));
    first.getData().scoreMeanIsBlackPerspective = true;
    for (MoveData m : first.getData().bestMoves) m.scoreMeanIsBlackPerspective = true;
    StudyMove move = GameMoves.of(root, false, n -> StudyQueryTest.game()).get(0).move();
    assertEquals(-4, move.lead(), 1e-9);
    assertEquals(5, move.pointsLost(), 1e-9);
  }

  @Test
  void pointsGivenAwayInADecidedGameAreNoMistake() {
    assertTrue(GameMoves.isMistake(judged(4, 0.9, 0.2)));
    assertEquals(false, GameMoves.isMistake(judged(1.9, 0.6, 0.2)), "too small");
    assertEquals(false, GameMoves.isMistake(judged(5, 0.999, 0.01)), "still winning");
    assertEquals(false, GameMoves.isMistake(judged(9, 0.02, 0.01)), "already lost");
    assertTrue(GameMoves.isMistake(judged(20, 0.999, 0.4)), "a win thrown away");
  }

  private static StudyMove judged(double lost, double winrate, double winrateLost) {
    return new StudyMove(
        1, true, "D4", lost, 0, winrate, winrateLost, List.of(), StudyQueryTest.game());
  }

  @Test
  void onlyTheBiggestMistakesAreKeptInGameOrder() {
    List<GameMoves.Played> moves = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      moves.add(
          new GameMoves.Played(
              new StudyMove(
                  i + 1,
                  true,
                  "D4",
                  2 + i % 20,
                  0,
                  0.5,
                  0.1,
                  List.of(),
                  StudyQueryTest.game()),
              root));
    }
    List<GameMoves.Played> mistakes = GameMoves.mistakes(moves);
    assertEquals(GameMoves.MOST_MISTAKES, mistakes.size());
    assertEquals(9, mistakes.get(0).move().number());
    assertTrue(
        mistakes.stream().allMatch(p -> p.move().pointsLost() >= 10), "the smallest are left out");
  }
}
