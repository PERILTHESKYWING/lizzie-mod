package featurecat.lizzie.practice;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class PracticeSourcesTest {
  private static final GameMetadata INFO =
      new GameMetadata(
          "A", "B", "9p", "9p", "2024-01-02", "", "", "", "B+R", 19, 19, "", 6.5, 0, "");

  @Test
  void everyClassicReplaysWithoutAStoneOnAStone() {
    assertEquals(61, Classics.games().size());
    for (PlayedGame game : Classics.games()) {
      GoPosition position = game.after(0);
      for (int i = 0; i < game.length(); i++) {
        assertTrue(position.play(game.moves()[i], game.colour(i)), game.id() + " move " + (i + 1));
      }
      assertTrue(
          game.info().blackPlayer().contains("Shusaku")
              || game.info().whitePlayer().contains("Shusaku"));
    }
  }

  @Test
  void aRecordIsReadAlongItsMainLine() {
    PlayedGame game =
        PlayedGame.read("7", INFO, "(;SZ[19]HA[2]AB[pd][dp]PL[W];W[dd];B[pq](;W[cn];B[])(;W[aa]))");
    assertEquals(4, game.length());
    assertFalse(game.black()[0]);
    assertEquals(GoPosition.PASS, game.moves()[3]);
    assertEquals(GoPosition.BLACK, game.after(0).get(3 * 19 + 15));
    assertFalse(game.after(0).isBlackToMove());
    assertEquals(GoPosition.WHITE, game.after(1).get(3 * 19 + 3));
    assertEquals(6.5, game.komi(7.5));
    assertNull(PlayedGame.read("8", INFO, "no game"));
    assertNull(PlayedGame.read("9", INFO, "(;SZ[19])"));
  }

  @Test
  void theLibraryComesFirstAndTheClassicsWhenItIsEmpty() throws Exception {
    GameShelf empty = shelf(List.of(), null);
    PlayedGame classic = empty.next(info -> true, 60).get(10, TimeUnit.SECONDS);
    assertTrue(classic.id().startsWith("classic-"));
    empty.close();

    String record = "(;SZ[19];B[pd];W[dd];B[pq];W[dp])";
    GameShelf own = shelf(List.of(new OpeningDatabase.GameRef(42, INFO, true)), record);
    PlayedGame game = own.next(info -> true, 4).get(10, TimeUnit.SECONDS);
    assertEquals("42", game.id());
    assertArrayEquals(new boolean[] {true, false, true, false}, game.black());
    PlayedGame longer = own.next(info -> true, 100).get(10, TimeUnit.SECONDS);
    assertTrue(longer.id().startsWith("classic-"), "too short, so one of the app's own");
    own.close();
  }

  @Test
  void theSameGameDoesNotComeTwiceInARow() throws Exception {
    GameShelf empty = shelf(List.of(), null);
    Set<String> ids = new HashSet<>();
    for (int i = 0; i < 12; i++) {
      ids.add(empty.next(info -> true, 60).get(10, TimeUnit.SECONDS).id());
    }
    assertEquals(12, ids.size());
    empty.close();

    List<OpeningDatabase.GameRef> two =
        List.of(
            new OpeningDatabase.GameRef(1, INFO, true), new OpeningDatabase.GameRef(2, INFO, true));
    GameShelf own = shelf(two, "(;SZ[19];B[pd];W[dd];B[pq];W[dp])");
    Set<String> both = new HashSet<>();
    for (int i = 0; i < 2; i++) both.add(own.next(i1 -> true, 4).get(10, TimeUnit.SECONDS).id());
    assertEquals(Set.of("1", "2"), both);
    // with both just played, every other game is one of the app's own
    assertFalse(own.next(i -> true, 4).get(10, TimeUnit.SECONDS).id().startsWith("classic-"));
    assertTrue(own.next(i -> true, 4).get(10, TimeUnit.SECONDS).id().startsWith("classic-"));
    assertFalse(own.next(i -> true, 4).get(10, TimeUnit.SECONDS).id().startsWith("classic-"));
    own.close();
  }

  @Test
  void aGameImportedLaterIsPlayedToo() throws Exception {
    List<OpeningDatabase.GameRef> games = new ArrayList<>();
    GameShelf own = shelf(games, "(;SZ[19];B[pd];W[dd];B[pq];W[dp])");
    assertTrue(own.next(i -> true, 4).get(10, TimeUnit.SECONDS).id().startsWith("classic-"));
    games.add(new OpeningDatabase.GameRef(42, INFO, true));
    assertEquals("42", own.next(i -> true, 4).get(10, TimeUnit.SECONDS).id());
    own.close();
  }

  private static GameShelf shelf(List<OpeningDatabase.GameRef> games, String record) {
    return new GameShelf(
        new GameShelf.Library() {
          @Override
          public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
            result.accept(games);
          }

          @Override
          public String record(int id) {
            return record;
          }
        },
        new Random(3));
  }

  @Test
  void twoRightGoUpAndOneWrongGoesDown() {
    Staircase stairs = new Staircase(3, 5);
    assertEquals(3, stairs.level());
    assertEquals(0, stairs.reached());
    stairs.answer(3, true);
    assertEquals(3, stairs.level());
    stairs.answer(3, true);
    assertEquals(4, stairs.level());
    assertEquals(3, stairs.reached());
    stairs.answer(4, false);
    assertEquals(3, stairs.level());
    stairs.answer(3, false);
    assertEquals(3, stairs.level(), "not below the lowest");
    for (int i = 0; i < 9; i++) stairs.answer(stairs.level(), true);
    assertEquals(5, stairs.level(), "not above the highest");
    assertEquals(5, stairs.reached());
  }
}
