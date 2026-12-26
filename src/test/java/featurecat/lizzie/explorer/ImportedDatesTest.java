package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What an import finds out from the names of files when the records do not say it. */
class ImportedDatesTest {
  @TempDir Path folder;
  private OpeningDatabase db;
  private int all;

  @BeforeEach
  void open() throws IOException {
    db = OpeningDatabase.open(folder.resolve("db"));
    all = db.createCollection("All");
  }

  private static String sgf(String head, int seed) {
    StringBuilder s = new StringBuilder("(;GM[1]SZ[19]" + head);
    for (int i = 0; i < 6; i++) {
      s.append(i % 2 == 0 ? ";B[" : ";W[");
      s.append((char) ('a' + (seed + i) % 19)).append((char) ('a' + i)).append(']');
    }
    return s.append(')').toString();
  }

  private Path file(String name, String sgf) throws IOException {
    Path file = folder.resolve("kifus").resolve(name);
    Files.createDirectories(file.getParent());
    return Files.writeString(file, sgf, StandardCharsets.UTF_8);
  }

  private OpeningImporter.Report add(Path... files) throws IOException {
    return OpeningImporter.importFiles(
        db, List.of(files), all, false, (a, b, c, d) -> {}, () -> false);
  }

  private GameMetadata only(OpeningImporter.Report report) {
    assertEquals(1, report.ids().size());
    return db.metadata(report.ids().get(0));
  }

  @Test
  void aRecordWithoutADateTakesItFromTheNameOfItsFile() throws IOException {
    GameMetadata m = only(add(file("Bob 4 Mar 2025.sgf", sgf("PB[me]PW[Bob]", 1))));
    assertEquals("2025-03-04", m.date());
    assertEquals("me", m.blackPlayer());
  }

  @Test
  void aFolderIsReadWithTheFoldersInIt() throws IOException {
    file("2025/3/4/bob.sgf", sgf("PB[me]PW[Bob]", 1));
    assertEquals("2025-03-04", only(add(folder.resolve("kifus"))).date());
  }

  @Test
  void theFilesOfAFolderSettleTheOrderTogether() throws IOException {
    file("03-04-2025.sgf", sgf("", 1));
    file("03-28-2025.sgf", sgf("", 2));
    add(folder.resolve("kifus"));
    assertEquals(
        List.of("2025-03-28", "2025-03-04"),
        db.games(OpeningFilter.ALL).stream().map(g -> g.metadata().date()).toList());
  }

  @Test
  void anArchiveIsReadLikeAFolderAlsoFromAComputerInChina() throws IOException {
    Path zip = folder.resolve("棋谱 2026-12-20.zip");
    try (ZipOutputStream out =
        new ZipOutputStream(Files.newOutputStream(zip), Charset.forName("GBK"))) {
      ZipEntry entry = new ZipEntry("我的棋谱/2025年3月4日 小李.sgf");
      out.putNextEntry(entry);
      out.write(sgf("PB[me]PW[李]", 1).getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
    assertEquals("2025-03-04", only(add(zip)).date(), "not the day it was packed");
  }

  @Test
  void aDayWithoutAYearGoesByWhenTheFileWasWritten() throws IOException {
    Path file = file("12月30日.sgf", sgf("", 1));
    Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2025-01-02T12:00:00Z")));
    assertEquals("2024-12-30", only(add(file)).date());
  }

  @Test
  void theNamesOfThePlayersComeFromTheFileOnlyWhenTheRecordHasNone() throws IOException {
    GameMetadata m = only(add(file("2025-03-04 Alice Tan vs Bob B+2.5.sgf", sgf("", 1))));
    assertEquals("Alice Tan", m.blackPlayer());
    assertEquals("Bob", m.whitePlayer());
    assertEquals("B+2.5", m.result());
    m = only(add(file("小王对小李 W+R.sgf", sgf("", 2))));
    assertEquals("小王", m.blackPlayer());
    assertEquals("小李", m.whitePlayer());
    m = only(add(file("Alice vs Bob.sgf", sgf("PB[me]", 3))));
    assertEquals("me", m.blackPlayer());
    assertEquals("", m.whitePlayer());
    m = only(add(file("my best game.sgf", sgf("", 4))));
    assertEquals("", m.blackPlayer());
  }

  @Test
  void wordsForAGameAndTheNumberOfARoundAreNoPlayers() throws IOException {
    int seed = 1;
    for (String nobody :
        List.of(
            "\u6211\u7684\u5bf9\u5c401",
            "\u4eba\u673a\u5bf9\u5f08",
            "\u7b2c3\u5bf9\u5c40",
            "\u53cb\u8c0a\u5bf9\u6297")) {
      GameMetadata m = only(add(file(nobody + ".sgf", sgf("", seed++))));
      assertEquals("", m.blackPlayer() + m.whitePlayer(), nobody);
    }
    GameMetadata m = only(add(file("Round 2 Alice vs Bob game 3 final.sgf", sgf("", 7))));
    assertEquals("Alice", m.blackPlayer());
    assertEquals("Bob", m.whitePlayer());
    m = only(add(file("R2D2 vs Bob99.sgf", sgf("", 8))));
    assertEquals("R2D2", m.blackPlayer());
    assertEquals("Bob99", m.whitePlayer());
  }

  @Test
  void theSameGameAgainBringsTheDayAlong() throws IOException {
    int id = add(file("bob.sgf", sgf("PB[me]PW[Bob]", 1))).ids().get(0);
    assertEquals("", db.metadata(id).date());
    OpeningImporter.Report again = add(file("2025-03-04 bob.sgf", sgf("PB[me]PW[Bob]", 1)));
    assertEquals(List.of(), again.ids());
    assertEquals(1, again.duplicates());
    assertEquals("2025-03-04", db.metadata(id).date());
  }

  @Test
  void aLibraryFromBeforeFindsItsDaysWhenItIsOpened() throws IOException {
    int id = add(file("bob.sgf", sgf("PB[me]PW[Bob]", 1))).ids().get(0);
    GameMetadata m = db.metadata(id);
    db.describe(
        id,
        new GameMetadata(
            "me", "Bob", "", "", "", "", "", "", "", 19, 19, "", 6.5, 0, "2025-03-04 Bob.sgf"));
    db.commit();
    assertEquals("", m.date());
    Path library = folder.resolve("db/library.json");
    Files.writeString(
        library, Files.readString(library).replaceAll("\"datesVersion\": *\\d", "\"old\": 1"));
    assertEquals("2025-03-04", OpeningDatabase.open(folder.resolve("db")).metadata(id).date());
    db = OpeningDatabase.open(folder.resolve("db"));
    assertEquals("2025-03-04", db.metadata(id).date(), "and keeps them");
  }

  @Test
  void recordsWithoutAFileAreTakenInAndCanBeTakenOutAgain() throws IOException {
    OpeningImporter.Report report =
        OpeningImporter.importRecords(
            db, List.of(sgf("DT[2025-03-04]", 1), "no game"), "copied", all);
    assertEquals(1, report.gamesAdded());
    assertEquals(1, report.failedGames());
    assertEquals("2025-03-04", only(report).date());
    db.removeGames(report.ids());
    assertEquals(0, db.gameCount());
    assertNull(OpeningDatabase.open(folder.resolve("db")).metadata(report.ids().get(0)));
    assertEquals(
        1,
        OpeningImporter.importRecords(db, List.of(sgf("DT[2025-03-04]", 1)), "copied", all)
            .gamesAdded(),
        "and come back");
  }

  @Test
  void aFolderTellsWhatCameIntoItSince() throws IOException {
    Path old = file("old.sgf", sgf("", 1));
    long now = System.currentTimeMillis() + 60_000;
    assertTrue(KifuFiles.since(folder.resolve("kifus"), now).isEmpty());
    Files.setLastModifiedTime(old, FileTime.fromMillis(now + 1000));
    assertEquals(List.of(old), KifuFiles.since(folder.resolve("kifus"), now));
  }

  @Test
  void blackIsNotTheNameOfAPlayer() throws IOException {
    GameMetadata both = only(add(file("one.sgf", sgf("PB[Black]PW[White]", 11))));
    assertEquals("", both.blackPlayer());
    assertEquals("", both.whitePlayer());
    GameMetadata named = only(add(file("Ann vs Bob.sgf", sgf("PB[Player 1]PW[Player 2]", 12))));
    assertEquals("Ann", named.blackPlayer());
    assertEquals("Bob", named.whitePlayer());
    GameMetadata side = only(add(file("two.sgf", sgf("PB[\u9ed1\u65b9]PW[Whitefield]", 13))));
    assertEquals("", side.blackPlayer());
    assertEquals("Whitefield", side.whitePlayer());
  }

  @Test
  void aGameGivenAsTextComesInWithWhereItIsFrom() throws Exception {
    try (OpeningExplorerService service =
        new OpeningExplorerService(folder.resolve("other"), Runnable::run)) {
      CompletableFuture<OpeningImporter.Report> came = new CompletableFuture<>();
      service.importRecords(
          List.of(sgf("PB[me]PW[Bob]DT[2025-03-04]", 14)),
          "Pasted game",
          "My games",
          came::complete,
          why -> came.completeExceptionally(new IOException(why)));
      OpeningImporter.Report report = came.get(20, TimeUnit.SECONDS);
      assertEquals(1, report.gamesAdded());
      int id = report.ids().get(0);
      GameMetadata m = service.now(d -> d.metadata(id));
      assertEquals("Pasted game", m.source());
      assertEquals(
          "My games",
          service.now(d -> d.collections().get(0).name()),
          "in a collection of its own");
      assertEquals(
          "gone",
          assertThrows(
                  IOException.class,
                  () ->
                      service.now(
                          d -> {
                            throw new IOException("gone");
                          }))
              .getMessage());
    }
  }
}
