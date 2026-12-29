package featurecat.lizzie.proverbs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProverbBookTest {
  @TempDir Path folder;

  @Test
  void aGameCountsOnceHoweverOftenItIsLookedAt() throws Exception {
    Path file = folder.resolve("study/proverbs.jsonl");
    ProverbBook book = new ProverbBook(file);
    book.note("a", Set.of(Proverb.WAIST));
    book.note("a", Set.of(Proverb.WAIST));
    assertEquals(1, Files.readAllLines(file).size());
    book.note("a", Set.of(Proverb.ATARI)); // a deeper analysis found another one
    book.note("b", Set.of(Proverb.ATARI, Proverb.ONE_TWO));
    book.note("c", Set.of());
    List<ProverbBook.Count> counts =
        List.of(new ProverbBook.Count(Proverb.ATARI, 2), new ProverbBook.Count(Proverb.ONE_TWO, 1));
    assertEquals(counts, book.counts());
    Files.writeString(file, Files.readString(file) + "{\"game\": \"cut o");
    ProverbBook again = new ProverbBook(file);
    assertEquals(counts, again.counts());
    assertEquals(3, again.games());
    again.note("d", Set.of(Proverb.ATARI));
    assertEquals(4, new ProverbBook(file).games(), "what was noted after the cut line");
  }

  @Test
  void aGameThatWentOnIsStillOne() {
    Path file = folder.resolve("proverbs.jsonl");
    ProverbBook book = new ProverbBook(file);
    book.note("ten moves", Set.of(Proverb.WAIST));
    book.note("eleven moves", Set.of(Proverb.WAIST), "ten moves");
    book.note("eleven moves", Set.of(Proverb.WAIST), "eleven moves");
    List<ProverbBook.Count> counts = List.of(new ProverbBook.Count(Proverb.WAIST, 1));
    assertEquals(counts, book.counts());
    ProverbBook again = new ProverbBook(file);
    assertEquals(1, again.games());
    assertEquals(counts, again.counts());
  }
}
