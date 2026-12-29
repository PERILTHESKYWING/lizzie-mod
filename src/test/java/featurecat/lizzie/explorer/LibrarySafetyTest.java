package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What must never happen to the user's library, whatever goes wrong while it is written. */
class LibrarySafetyTest {
  @TempDir Path folder;

  private static String sgf(String black, int number) {
    char column = (char) ('a' + number % 19);
    char row = (char) ('a' + number / 19 % 19);
    return "(;GM[1]SZ[19]PB[" + black + "]PW[w];B[" + column + row + "];W[dd];B[pp])";
  }

  private static OpeningImporter.Report add(OpeningDatabase db, String... records)
      throws IOException {
    return OpeningImporter.importRecords(
        db, List.of(records), "test", db.createCollection("Games"));
  }

  /** The disk is full: no new list of games can be written. */
  private List<Path> fill() throws IOException {
    JSONObject library = new JSONObject(Files.readString(folder.resolve("library.json")));
    List<Path> taken = new ArrayList<>();
    for (int n = library.getInt("nextFileNumber"); taken.size() < 5; n++) {
      taken.add(Files.createDirectory(folder.resolve("games-" + n + ".jsonl.tmp")));
    }
    return taken;
  }

  @Test
  void aFullDiskDoesNotLeaveALibraryThatNeverOpensAgain() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(folder);
    add(db, sgf("first", 1));
    fill();
    assertThrows(IOException.class, () -> add(db, sgf("second", 2)));
    db.createCollection("Another"); // a small file still finds room

    OpeningDatabase later = OpeningDatabase.open(folder);
    assertEquals(1, later.gameCount());
    assertEquals("first", later.games(OpeningFilter.ALL).get(0).metadata().blackPlayer());
  }

  @Test
  void anImportStopsAtTheFirstGameThatCannotBeSaved() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(folder);
    add(db, sgf("first", 1));
    fill();
    Path kifus = Files.createDirectory(folder.resolve("kifus"));
    StringBuilder games = new StringBuilder();
    for (int i = 0; i < OpeningImporter.BATCH_GAMES; i++) games.append(sgf("p" + i, i));
    Files.writeString(kifus.resolve("a.sgf"), games);
    List<String> begun = new ArrayList<>();
    for (int i = 0; i < 30; i++) Files.writeString(kifus.resolve("b" + i + ".sgf"), sgf("b", i));
    int collection = db.createCollection("Games");
    assertThrows(
        IOException.class,
        () ->
            OpeningImporter.importFiles(
                db,
                List.of(kifus),
                collection,
                false,
                (done, total, added, name) -> begun.add(name),
                () -> false));
    assertEquals(List.of("a.sgf"), begun);
  }

  @Test
  void anOldFileThatIsHeldOpenDoesNotSpoilAnImport() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(folder);
    add(db, sgf("first", 1));
    Path old = folder.resolve(named());
    Files.delete(old);
    Files.createDirectory(old);
    Files.createFile(old.resolve("held")); // a folder that is not empty cannot be deleted either
    assertEquals(1, add(db, sgf("second", 2)).gamesAdded());
    assertEquals(2, OpeningDatabase.open(folder).gameCount());
  }

  private String named() throws IOException {
    return new JSONObject(Files.readString(folder.resolve("library.json"))).getString("games");
  }

  @Test
  void twoCopiesOfTheAppDoNotThrowAwayEachOthersGames() throws IOException {
    try (OpeningExplorerService one = new OpeningExplorerService(folder, Runnable::run);
        OpeningExplorerService two = new OpeningExplorerService(folder, Runnable::run)) {
      assertEquals(0, two.now(OpeningDatabase::gameCount));
      assertEquals(0, one.now(OpeningDatabase::gameCount));
      one.now(db -> add(db, sgf("one", 1), sgf("one", 2)));
      two.now(db -> add(db, sgf("two", 3)));
      assertEquals(3, one.now(OpeningDatabase::gameCount));
      assertEquals(3, two.now(OpeningDatabase::gameCount));
    }
    assertEquals(3, OpeningDatabase.open(folder).gameCount());
  }

  @Test
  void whatAnotherCopySavedInTheMiddleOfAnImportIsNotWrittenOver() throws IOException {
    OpeningDatabase mine = OpeningDatabase.open(folder);
    int collection = mine.createCollection("Games");
    OpeningDatabase other = OpeningDatabase.open(folder);
    SgfReader.Node root = SgfReader.parse(sgf("mine", 1)).get(0);
    mine.addGame(SgfGameIndexer.index(root, "test", false), collection);
    add(other, sgf("other", 2));
    assertThrows(IOException.class, mine::commit);
    OpeningDatabase later = OpeningDatabase.open(folder);
    assertEquals(1, later.gameCount());
    assertEquals("other", later.games(OpeningFilter.ALL).get(0).metadata().blackPlayer());
  }

  @Test
  void settingsThatCannotBeReadAreKeptBeforeTheyAreWrittenOver() throws IOException {
    String broken = "{\"foxNicknames\": \"me = other\", \"visible\": tr";
    Files.writeString(folder.resolve(OpeningExplorerSettings.FILE), broken);
    OpeningExplorerSettings.load(folder).save(folder);
    assertEquals(
        broken, Files.readString(folder.resolve(OpeningExplorerSettings.FILE + ".unreadable")));
  }

  @Test
  void openingLeavesFilesAloneThatAnotherCopyIsJustWriting() throws IOException {
    add(OpeningDatabase.open(folder), sgf("first", 1));
    Path fresh = Files.createFile(folder.resolve("seg-77.bin"));
    Path stale = Files.createFile(folder.resolve("seg-78.bin"));
    Files.setLastModifiedTime(stale, java.nio.file.attribute.FileTime.fromMillis(0));
    OpeningDatabase.open(folder);
    assertTrue(Files.exists(fresh));
    try (Stream<Path> files = Files.list(folder)) {
      assertTrue(files.noneMatch(stale::equals));
    }
  }
}
