package featurecat.lizzie.house;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import featurecat.lizzie.rating.KifuGame;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MannerTest {
  private static KifuGame game(int size, boolean setup, List<String> moves) {
    List<String[]> all = new ArrayList<>();
    for (int i = 0; i < moves.size(); i++) {
      all.add(new String[] {i % 2 == 0 ? "B" : "W", moves.get(i)});
    }
    return new KifuGame(size, 7.5, "chinese", setup, all.size(), all);
  }

  /** Black on the fourth line at both ends in turn, White on the third beside White's own stone. */
  private static List<String> twoWays() {
    String letters = "ABCDEFGHJKLMNOPQRST";
    List<String> moves = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      moves.add((i % 2 == 0 ? "D" : "Q") + (5 + i / 12));
      moves.add(letters.charAt(4 + i / 6) + "17");
    }
    return moves;
  }

  @Test
  void whoRunsAroundReachesFartherThanWhoStaysAndTheFourthLineIsHigher() {
    List<Manner> both = Manner.of(game(19, false, twoWays()));
    Manner black = both.get(0);
    Manner white = both.get(1);
    // Black leaves both stones just played every time but the first, White only the other's
    assertEquals(49 / 25.0, black.reach(), 1e-9);
    assertEquals(1 / 50.0, white.reach(), 1e-9);
    assertEquals(1, black.height(), 1e-9);
    assertEquals(-1, white.height(), 1e-9);
  }

  @Test
  void starPointsCountOnceMore() {
    List<String> moves = twoWays();
    moves.set(0, "D4");
    moves.set(1, "C4");
    List<Manner> both = Manner.of(game(19, false, moves));
    assertEquals(1 + 1 / 8.0, both.get(0).height(), 1e-9);
    assertEquals(-1 - 1 / 8.0, both.get(1).height(), 1e-9);
  }

  @Test
  void otherBoardsHandicapAndShortGamesSayNothing() {
    List<String> moves = twoWays();
    assertNull(Manner.of(game(13, false, moves)));
    assertNull(Manner.of(game(19, true, moves)));
    assertNull(Manner.of(game(19, false, moves.subList(0, Manner.MOVES - 1))));
  }

  @Test
  void whatComesLaterChangesNothing() {
    List<String> moves = twoWays();
    assertEquals(
        Manner.of(game(19, false, moves.subList(0, Manner.MOVES))),
        Manner.of(game(19, false, moves)));
  }

  @Test
  void aPassIsNoMove() {
    List<String> moves = twoWays();
    moves.set(98, "pass");
    assertEquals(96 / 49.0, Manner.of(game(19, false, moves)).get(0).reach(), 1e-9);
  }
}
