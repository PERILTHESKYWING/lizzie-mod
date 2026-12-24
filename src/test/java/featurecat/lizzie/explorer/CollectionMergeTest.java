package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Combining several collections into one. */
class CollectionMergeTest {
  @TempDir Path tmp;
  private int files;

  private void add(OpeningDatabase db, String collection, String... firstMoves) throws IOException {
    List<Path> paths = new java.util.ArrayList<>();
    for (String move : firstMoves) {
      Path p = tmp.resolve("g" + files++ + ".sgf");
      Files.writeString(
          p, "(;SZ[19]PB[b]PW[w];B[" + move + "];W[dd];B[pp])", StandardCharsets.UTF_8);
      paths.add(p);
    }
    OpeningImporter.importFiles(
        db, paths, db.createCollection(collection), false, (a, b, c, d) -> {}, () -> false);
  }

  private static Map<String, Integer> sizes(OpeningDatabase db) {
    return db.collections().stream()
        .collect(
            Collectors.toMap(OpeningDatabase.Collection::name, OpeningDatabase.Collection::games));
  }

  private static int id(OpeningDatabase db, String name) {
    return db.collections().stream().filter(c -> c.name().equals(name)).findFirst().get().id();
  }

  @Test
  void combiningMovesEveryGameIntoTheNewCollectionAndRemovesTheOthers() throws IOException {
    Path dir = tmp.resolve("db");
    OpeningDatabase db = OpeningDatabase.open(dir);
    add(db, "Top 2025", "aa", "ab");
    add(db, "Top 2026", "ab", "ac"); // "ab" is in both
    add(db, "Other", "ad");
    int merged = db.mergeCollections(Set.of(id(db, "Top 2025"), id(db, "Top 2026")), "Top 30");
    assertEquals(Map.of("Top 30", 3, "Other", 1), sizes(db));
    assertEquals(merged, id(db, "Top 30"));
    assertEquals(Map.of("Top 30", 3, "Other", 1), sizes(OpeningDatabase.open(dir)));
    assertEquals(4, db.gameCount());
  }

  @Test
  void combiningIntoOneOfTheirNamesKeepsThatCollection() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("db2"));
    add(db, "Fox", "aa");
    add(db, "Pros", "ab", "ac");
    int pros = id(db, "Pros");
    assertEquals(pros, db.mergeCollections(Set.of(id(db, "Fox"), pros), "pros"));
    assertEquals(Map.of("Pros", 3), sizes(db));
  }

  @Test
  void aLongNameFindsItsCollectionAgain() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("db3"));
    String name = "All games of the national team league ".repeat(3);
    int first = db.createCollection(name);
    assertEquals(first, db.createCollection(name), "importing again adds to the same collection");
    assertEquals(1, db.collections().size());
    assertEquals(first, db.createCollection(db.collections().get(0).name()));
  }

  @Test
  void aCollectionCannotTakeAnothersName() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("db4"));
    int fox = db.createCollection("Fox");
    int pros = db.createCollection("Pros");
    assertThrows(IllegalArgumentException.class, () -> db.renameCollection(fox, " pros "));
    db.renameCollection(pros, "PROS"); // its own name in another case
    assertEquals(Map.of("Fox", 0, "PROS", 0), sizes(db));
  }

  @Test
  void anAbandonedImportTakesItsGamesOutOfTheCollectionAgain() throws IOException {
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("db5"));
    add(db, "Pros", "aa", "ab");
    int fox = db.createCollection("Fox");
    assertTrue(db.linkGame(1, fox));
    assertTrue(db.linkGame(2, fox));
    db.rollback();
    assertEquals(Map.of("Pros", 2, "Fox", 0), sizes(db));

    assertTrue(db.linkGame(1, fox));
    db.commit();
    db.rollback(); // of the next import
    assertEquals(Map.of("Pros", 2, "Fox", 1), sizes(db));
  }
}
