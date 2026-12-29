package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The same game comes in again with more moves than the library had. */
class FullerCopyTest {
  @TempDir Path folder;
  private OpeningDatabase db;
  private int all;

  @BeforeEach
  void open() throws IOException {
    db = OpeningDatabase.open(folder);
    all = db.createCollection("All");
  }

  private static String sgf(String head, int moves) {
    return sgf(head, moves, moves);
  }

  /** Goes another way after its first {@code same} moves. */
  private static String sgf(String head, int same, int moves) {
    StringBuilder s = new StringBuilder("(;GM[1]SZ[19]" + head);
    for (int i = 0; i < moves; i++) {
      int point = i < same ? i : i + 40;
      s.append(i % 2 == 0 ? ";B[" : ";W[");
      s.append((char) ('a' + point % 19)).append((char) ('a' + point / 19)).append(']');
    }
    return s.append(')').toString();
  }

  private OpeningImporter.Report add(String... records) throws IOException {
    return OpeningImporter.importRecords(db, List.of(records), "board", all);
  }

  @Test
  void aGameThatWasHereBeforeIsNotNewAndSoNotTakenOutByAnUndo() throws IOException {
    assertEquals(1, add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[B+R]", 110)).gamesAdded());
    OpeningImporter.Report again = add(sgf("", 130));
    assertEquals(0, again.gamesAdded());
    assertEquals(1, again.duplicates());
    assertEquals(List.of(), again.ids(), "nothing to take out again");
    assertEquals(1, db.gameCount());
    GameMetadata m = db.games(OpeningFilter.ALL).get(0).metadata();
    assertEquals("me", m.blackPlayer(), "what was known of it stays");
    assertEquals("Bob", m.whitePlayer());
    assertEquals("B+R", m.result());
    assertEquals("2025-03-04", m.date());
  }

  @Test
  void twoCopiesInOneImportAreOneNewGame() throws IOException {
    OpeningImporter.Report report = add(sgf("PB[me]", 110), sgf("PB[me]", 130));
    assertEquals(1, report.gamesAdded());
    assertEquals(1, report.duplicates());
    assertEquals(1, report.ids().size());
    assertNotNull(db.metadata(report.ids().get(0)));
    assertTrue(add(sgf("PB[me]", 140), sgf("PB[me]", 120)).ids().isEmpty());
    assertEquals(1, db.gameCount());
  }

  @Test
  void whatWasCorrectedStaysWhenTheFullerRecordComes() throws IOException {
    add(sgf("PB[me]PW[Bob]DT[2025-03-14]RE[B+R]", 110));
    OpeningDatabase.GameRef game = db.games(OpeningFilter.ALL).get(0);
    db.describe(game.id(), game.metadata().withDate("2025-03-04"));
    db.commit();
    add(sgf("PB[me]PW[Robert]EV[Club]DT[2025-03-14]RE[B+R]", 130));
    assertEquals(1, db.gameCount());
    GameMetadata m = db.games(OpeningFilter.ALL).get(0).metadata();
    assertEquals("2025-03-04", m.date());
    assertEquals("Bob", m.whitePlayer(), "the player's book knows the game by this name");
    assertEquals(130, KifuMoves.in(db.record(db.games(OpeningFilter.ALL).get(0).id())));
  }

  @Test
  void aShortGameThatComesFromTwoPlacesIsOneGame() throws IOException {
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[W+R]", 60));
    assertEquals(1, add(sgf("PB[Me]PW[bob]DT[2025-03-04 20:15:00]RE[W+]", 60)).duplicates());
    assertEquals(1, db.gameCount());
    add(sgf("PB[me]PW[Eve]DT[2025-03-04]", 60), sgf("PB[me]PW[Bob]DT[2025-03-05]", 20));
    add(sgf("PB[me]PW[Bob]DT[2025-03-06]", 20));
    assertEquals(4, db.gameCount(), "other people, or too few moves to be sure");
  }

  @Test
  void aGameSavedWhileItWasPlayedIsTheOneSavedAtItsEnd() throws IOException {
    add(sgf("PB[me]DT[2025-03-04]", 60)); // from the board, with only one name to it
    OpeningImporter.Report end =
        add(sgf("PB[me]PW[Bob]BR[2k]WR[1k]DT[2025-03-04]RE[W+R]KM[7.5]", 90));
    assertEquals(0, end.gamesAdded());
    assertEquals(1, db.gameCount());
    OpeningDatabase.GameRef game = db.games(OpeningFilter.ALL).get(0);
    assertEquals("Bob", game.metadata().whitePlayer());
    assertEquals("1k", game.metadata().whiteRank());
    assertEquals("W+R", game.metadata().result());
    assertEquals(90, KifuMoves.in(db.record(game.id())));
  }

  @Test
  void twoGamesThatGoOnFromTheSameUnfinishedOneStayTwo() throws IOException {
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[B+R]", 150));
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[W+R]", 40, 160));
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]", 40));
    assertEquals(2, db.gameCount());
  }

  @Test
  void gamesThatOnlyBeginAlikeStayApart() throws IOException {
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[B+R]", 60));
    add(sgf("PB[me]PW[Bob]DT[2025-03-04]RE[W+R]", 90)); // the first one had an end of its own
    add(sgf("PB[me]PW[Eve]DT[2025-03-04]", 70));
    add(sgf("PB[me]PW[Bob]DT[2025-03-05]", 80));
    add(sgf("", 40)); // a line somebody studied
    assertEquals(5, db.gameCount());
  }

  private static final class KifuMoves {
    static int in(String record) {
      return record.split(";[BW]\\[", -1).length - 1;
    }
  }
}
