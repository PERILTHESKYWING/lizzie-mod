package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EarnedTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  @TempDir Path folder;

  @Test
  void anAchievementIsToldOnceWhenItIsReached() throws Exception {
    assertEquals(List.of(), Earned.by(folder, Games.puzzles(TODAY, 1, 2), TODAY));
    try (var books = Files.list(folder)) {
      assertEquals(2, books.count(), "the first training opens the book");
    }
    List<Ledger.News> news = Earned.by(folder, Games.puzzles(TODAY, 1, 10), TODAY);
    assertTrue(news.stream().anyMatch(n -> n.feat() == Feat.PUZZLES && n.step() == 0));
    assertEquals(List.of(), Earned.by(folder, Games.puzzles(TODAY, 1, 10), TODAY));
  }

  @Test
  void whatWasTrainedBeforeTheBookWasOpenedEarnsNothing() {
    assertEquals(List.of(), Earned.by(folder, Games.puzzles(TODAY.minusDays(30), 30, 50), TODAY));
    assertEquals(0, Book.mine(folder, TODAY).games.size());
  }

  @Test
  void pointsBringATitle() {
    // 60 puzzles are 6,000 points: more than a rooster asks for
    List<Ledger.News> news = Earned.by(folder, Games.puzzles(TODAY, 1, 60), TODAY);
    assertTrue(news.stream().anyMatch(n -> n.feat() == null && n.title() != Title.FROG));
  }
}
