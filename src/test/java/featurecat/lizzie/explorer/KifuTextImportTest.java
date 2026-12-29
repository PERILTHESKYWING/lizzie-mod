package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Kifus as they lie about on people's computers: cut short, broken, in old encodings. */
class KifuTextImportTest {
  @TempDir Path folder;
  private OpeningDatabase db;

  @BeforeEach
  void open() throws IOException {
    db = OpeningDatabase.open(folder.resolve("library"));
  }

  private OpeningImporter.Report add(String name, byte[] content) throws IOException {
    Path file = Files.write(folder.resolve(name), content);
    return OpeningImporter.importFiles(
        db,
        List.of(file),
        db.createCollection("All"),
        false,
        (done, total, added, current) -> {},
        () -> false);
  }

  private OpeningImporter.Report add(String text) throws IOException {
    return add("games.sgf", text.getBytes(StandardCharsets.UTF_8));
  }

  /** The players with Black and how many moves are kept of each game, in the order they came. */
  private List<String> kept() throws IOException {
    List<OpeningDatabase.GameRef> games = db.games(OpeningFilter.ALL);
    return games.stream()
        .sorted(java.util.Comparator.comparingInt(OpeningDatabase.GameRef::id))
        .map(
            g -> {
              try {
                String record = db.record(g.id());
                return g.metadata().blackPlayer() + " " + record.split(";[BW]\\[", -1).length;
              } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
              }
            })
        .toList();
  }

  @Test
  void oneBrokenGameDoesNotCostTheRestOfItsFile() throws IOException {
    OpeningImporter.Report report =
        add(
            "Games of the year (3)\n"
                + "(;GM[1]SZ[19]PB[a];B[pd];W[dp])\n"
                + "(;GM[1]SZ[19]PB[b];B[pd];?W[dp])\n"
                + "(;GM[1]SZ[19]PB[c];B[pd];W[dp];B[dd](;W[pp])(;W[qq]))\n");
    assertEquals(List.of("a 3", "c 5"), kept());
    assertEquals(2, report.gamesAdded());
    assertEquals(1, report.failedGames());
    assertEquals(1, report.failures().size());
  }

  @Test
  void aGameWithoutItsLastBracketIsNoPartOfTheNextOne() throws IOException {
    OpeningImporter.Report report =
        add(
            "(;GM[1]SZ[19]PB[a];B[pd];W[dp](;B[dd])\n"
                + "(;FF[4]AP[x\\]y]SZ[19]PB[b];B[qd];W[dp];B[dd])\n");
    assertEquals(List.of("a 4", "b 4"), kept());
    assertEquals(0, report.failedGames());
  }

  @Test
  void aFileThatWasCutShortKeepsWhatIsThere() throws IOException {
    add("(;GM[1]SZ[19]PB[a];B[pd];W[dp];B[dd]C[a good mo");
    add("(;GM[1]SZ[19]PB[b];B[pd];W[dp];B[d");
    assertEquals(List.of("a 4", "b 3"), kept());
  }

  @Test
  void chineseNamesAreReadWhateverTheFileSaysOfItsEncoding() throws IOException {
    // 谞 is not among the characters of GB2312, which such files say they are written in
    String record = "(;GM[1]CA[%s]SZ[19]PB[申真谞]PW[柯洁];B[pd];W[%s])";
    add("a.sgf", record.formatted("GB2312", "dp").getBytes(Charset.forName("GB18030")));
    add("b.sgf", record.formatted("GB2312", "dd").getBytes(StandardCharsets.UTF_8));
    assertEquals(List.of("申真谞 3", "申真谞 3"), kept());
  }

  @Test
  void whatAMacAddsToAnArchiveIsNoKifuThatFailed() throws IOException {
    Path zip = folder.resolve("mac.zip");
    try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
      out.putNextEntry(new ZipEntry("games/one.sgf"));
      out.write("(;GM[1]SZ[19]PB[a];B[pd])".getBytes(StandardCharsets.UTF_8));
      out.putNextEntry(new ZipEntry("__MACOSX/games/._one.sgf"));
      out.write(new byte[] {0, 5, 22, 7});
    }
    OpeningImporter.Report report = add("mac2.zip", Files.readAllBytes(zip));
    assertEquals(1, report.gamesAdded());
    assertEquals(0, report.failedGames());
  }

  @Test
  void aRankIsNotFoundInALongerNumber() throws IOException {
    add("(;SZ[19]PB[a]BR[11k]WR[12k];B[pd])(;SZ[19]PB[b]BR[1k]WR[2d];B[pd])");
    OpeningFilter first = new OpeningFilter(null, "", "1K", "", 0, 0);
    assertEquals(1, db.games(first).size());
    assertEquals("b", db.games(first).get(0).metadata().blackPlayer());
    assertEquals(2, db.games(new OpeningFilter(null, "", "k", "", 0, 0)).size());
    assertTrue(db.games(new OpeningFilter(null, "", "11k", "", 0, 0)).size() == 1);
  }
}
