package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpeningExplorerServiceTest {
  @TempDir Path folder;

  private static final String GAME = "(;SZ[19]PB[%s];B[pd];W[%s])";

  private static OpeningImporter.Report add(OpeningDatabase db, String record)
      throws java.io.IOException {
    return OpeningImporter.importRecords(db, List.of(record), "t", db.createCollection("All"));
  }

  /** An account with one game that does not come before {@code arrived} is over. */
  private static OpeningImporter.FoxSource slowFox(CountDownLatch arrived) {
    return new OpeningImporter.FoxSource() {
      @Override
      public String findUid(String accountName) {
        return "1";
      }

      @Override
      public List<OpeningImporter.FoxGame> games(String uid, String after) {
        return after.equals("0") ? List.of(new OpeningImporter.FoxGame("7", null)) : List.of();
      }

      @Override
      public String download(String gameId) throws java.io.IOException {
        try {
          arrived.await();
        } catch (InterruptedException e) {
          throw new java.io.IOException(e);
        }
        return GAME.formatted("fox", "dq");
      }

      @Override
      public String toSgf(String record) {
        return record;
      }
    };
  }

  @Test
  void theExplorerAnswersWhileAnImportWaitsForFox() throws Exception {
    CountDownLatch arrived = new CountDownLatch(1);
    try (OpeningExplorerService service = new OpeningExplorerService(folder, Runnable::run)) {
      service.now(db -> add(db, GAME.formatted("here", "dp")));
      CompletableFuture<OpeningImporter.Report> report = new CompletableFuture<>();
      service.importFox(
          List.of("fox"),
          "Fox",
          new OpeningImporter.FoxOptions(10, null, null, 0, false, 1),
          slowFox(arrived),
          (done, total, added, name) -> {},
          report::complete,
          why -> report.completeExceptionally(new AssertionError(why)));
      CompletableFuture<OpeningExplorerService.QueryResult> answer = new CompletableFuture<>();
      GoPosition board = new GoPosition(19, 19);
      board.play(15 + 3 * 19, GoPosition.BLACK);
      service.query(CanonicalPosition.of(board), OpeningFilter.ALL, false, answer::complete);
      assertEquals(1, answer.get(20, TimeUnit.SECONDS).stats().games());
      arrived.countDown();
      assertEquals(1, report.get(20, TimeUnit.SECONDS).gamesAdded());
      assertEquals(2, service.now(OpeningDatabase::gameCount));
    } finally {
      arrived.countDown();
    }
  }

  @Test
  void whoeverChangesTheGamesTheListenerHearsOfIt() throws Exception {
    AtomicInteger changes = new AtomicInteger();
    try (OpeningExplorerService service = new OpeningExplorerService(folder, Runnable::run);
        OpeningExplorerService other = new OpeningExplorerService(folder, Runnable::run)) {
      service.onChange(changes::incrementAndGet);
      assertEquals(0, service.now(OpeningDatabase::gameCount));
      assertEquals(0, changes.get());
      service.now(db -> add(db, GAME.formatted("a", "dp")));
      assertEquals(1, changes.get());
      other.now(db -> add(db, GAME.formatted("b", "dq")));
      assertEquals(2, service.now(OpeningDatabase::gameCount));
      assertEquals(2, changes.get());
    }
  }
}
