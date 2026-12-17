package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Folders of kifus in an import, and libraries from before records were stored getting their
 * records when the same kifus are imported again.
 */
class KifuFolderImportTest {
  @TempDir Path tmp;

  private static void write(Path file, String sgf) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, sgf, StandardCharsets.UTF_8);
  }

  /** A game of {@code moves} moves that never captures: Black fills rows 3-6, White rows 12-15. */
  private static String longGame(String black, int moves, int changeAt) {
    StringBuilder sgf = new StringBuilder("(;SZ[19]PB[" + black + "]PW[w]");
    for (int i = 0; i < moves; i++) {
      int pair = i / 2;
      int col = pair % 19;
      int row = pair / 19;
      if (i >= changeAt) col = 18 - col; // the same opening, another game after it
      char x = (char) ('a' + col);
      char y = (char) ('a' + (i % 2 == 0 ? 3 + row : 15 - row));
      sgf.append(i % 2 == 0 ? ";B[" : ";W[").append(x).append(y).append(']');
    }
    return sgf.append(')').toString();
  }

  private static OpeningImporter.Report importAll(OpeningDatabase db, List<Path> files, int into)
      throws IOException {
    return OpeningImporter.importFiles(db, files, into, false, (a, b, c, d) -> {}, () -> false);
  }

  /** Makes the library look like one written before records.bin existed. */
  private static void forgetRecords(Path dir) throws IOException {
    Files.deleteIfExists(dir.resolve("records.bin"));
    try (Stream<Path> files = Files.list(dir)) {
      for (Path f :
          files.filter(p -> p.getFileName().toString().matches("games-\\d+\\.jsonl")).toList()) {
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
          if (line.isBlank()) continue;
          JSONObject o = new JSONObject(line);
          o.remove("ro");
          o.remove("rl");
          lines.add(o.toString());
        }
        Files.write(f, lines, StandardCharsets.UTF_8);
      }
    }
  }

  @Test
  void foldersBringEveryKifuUnderThem() throws IOException {
    Path kifus = tmp.resolve("kifus");
    write(kifus.resolve("2024/a.sgf"), "(;SZ[19]PB[a]PW[b];B[pd];W[dd])");
    write(kifus.resolve("2024/deep/b.SGF"), "(;SZ[19]PB[c]PW[d];B[dp];W[pp])");
    write(kifus.resolve("2025/c.sgf"), "(;SZ[19]PB[e]PW[f];B[qd];W[dc])");
    write(kifus.resolve("2025/notes.txt"), "not a kifu");
    write(kifus.resolve(".hidden/d.sgf"), "(;SZ[19]PB[g]PW[h];B[cc];W[qq])");
    Path single = tmp.resolve("single.sgf");
    write(single, "(;SZ[19]PB[i]PW[j];B[cd];W[qp])");

    List<Path> found = KifuFiles.expand(List.of(kifus, single, kifus.resolve("2025/c.sgf")));
    assertEquals(4, found.size(), found.toString()); // c.sgf once, no notes, nothing hidden
    assertTrue(found.contains(single));

    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("db"));
    OpeningImporter.Report report =
        importAll(db, List.of(kifus, single), db.createCollection("All"));
    assertEquals(4, report.gamesAdded());
    assertEquals(4, db.games(OpeningFilter.ALL).size());
  }

  @Test
  void importingTheSameKifusAgainStoresTheRecordsAnOldLibraryLacks() throws IOException {
    Path kifus = tmp.resolve("kifus");
    write(kifus.resolve("a.sgf"), "(;SZ[19]PB[a]PW[b];B[pd];W[dd];B[pp])");
    write(kifus.resolve("b.sgf"), "(;SZ[19]PB[c]PW[d];B[dp];W[pp];B[dd];W[pd])");
    Path dir = tmp.resolve("db");
    OpeningDatabase db = OpeningDatabase.open(dir);
    int a = db.createCollection("A");
    importAll(db, List.of(kifus), a);
    forgetRecords(dir);
    db = OpeningDatabase.open(dir);
    for (OpeningDatabase.GameRef r : db.games(OpeningFilter.ALL)) assertFalse(r.hasRecord());

    OpeningImporter.Report again = importAll(db, List.of(kifus), a);
    assertEquals(0, again.gamesAdded());

    db = OpeningDatabase.open(dir);
    List<OpeningDatabase.GameRef> games = db.games(OpeningFilter.ALL);
    assertEquals(2, games.size());
    for (OpeningDatabase.GameRef r : games) {
      assertTrue(r.hasRecord());
      String record = db.record(r.id());
      assertNotNull(record);
      assertTrue(record.contains("PB[" + r.metadata().blackPlayer() + "]"), record);
    }
  }

  @Test
  void aKeptOldGameTakesTheRecordOfTheCopyThatWasRemoved() throws IOException {
    Path dir = tmp.resolve("db");
    Path whole = tmp.resolve("whole.sgf");
    write(whole, longGame("a", 110, 110));
    OpeningDatabase db = OpeningDatabase.open(dir);
    int a = db.createCollection("A");
    importAll(db, List.of(whole), a);
    forgetRecords(dir);
    db = OpeningDatabase.open(dir);

    // the same first 100 moves, then another (shorter) game: the old, longer game is kept
    Path copy = tmp.resolve("copy.sgf");
    write(copy, longGame("a", 104, 102));
    OpeningImporter.Report report = importAll(db, List.of(copy), a);
    assertEquals(0, report.gamesAdded());

    db = OpeningDatabase.open(dir);
    List<OpeningDatabase.GameRef> games = db.games(OpeningFilter.ALL);
    assertEquals(1, games.size());
    assertTrue(games.get(0).hasRecord());
    assertNotNull(db.record(games.get(0).id()));
  }
}
