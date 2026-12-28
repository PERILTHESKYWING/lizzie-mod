package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import featurecat.lizzie.rules.Board;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RatingRunTest {
  @TempDir Path dir;

  /** What a run told its listener. */
  static final class Heard implements RatingRun.Listener {
    final Map<Integer, GameRating> rated = new HashMap<>();
    final List<Integer> analysed = new ArrayList<>();
    final Map<Integer, Unrated> unrated = new HashMap<>();
    final List<Integer> pending = new ArrayList<>();
    String error = "not finished";
    Runnable onRated = () -> {};

    @Override
    public void rated(int gameId, GameRating rating, boolean wasAnalysed) {
      rated.put(gameId, rating);
      if (wasAnalysed) analysed.add(gameId);
      onRated.run();
    }

    @Override
    public void unrated(int gameId, Unrated why) {
      unrated.put(gameId, why);
    }

    @Override
    public void pending(int gameId) {
      pending.add(gameId);
    }

    @Override
    public void finished(String e) {
      error = e;
    }
  }

  private final Map<Integer, String> records = new HashMap<>();

  private RatingRun run(List<Integer> ids, FakeKataGo fake, Heard heard) {
    return run(ids, fake, heard, 48);
  }

  private RatingRun run(List<Integer> ids, FakeKataGo fake, Heard heard, int visits) {
    return new RatingRun(
        ids,
        records::get,
        RatingStore.open(dir),
        () -> new GameEngine(fake),
        visits,
        "b18.bin.gz",
        heard);
  }

  @Test
  void ratesEachSideFromTheEngineAndSortsOutGamesTheModelCannotJudge() {
    records.put(1, FakeKataGo.game(120, "Strong", "Weak", "B+R", ""));
    records.put(2, FakeKataGo.game(120, "A", "B", "W+R", "HA[2]AB[dd][pp]"));
    records.put(4, FakeKataGo.game(30, "A", "B", "W+R", ""));
    records.put(5, "(;SZ[9];B[ee])");
    records.put(6, "garbage");
    FakeKataGo fake = new FakeKataGo();
    Heard heard = new Heard();

    run(List.of(1, 2, 3, 4, 5, 6), fake, heard).run(true);

    assertNull(heard.error);
    assertEquals(1, fake.queries);
    assertTrue(fake.closed);
    assertEquals(List.of(1), heard.analysed);
    assertEquals(Unrated.HANDICAP, heard.unrated.get(2));
    assertEquals(Unrated.NO_RECORD, heard.unrated.get(3));
    assertEquals(Unrated.SHORT, heard.unrated.get(4));
    assertEquals(Unrated.NOT_19, heard.unrated.get(5));
    assertEquals(Unrated.UNREADABLE, heard.unrated.get(6));
    GameRating r = heard.rated.get(1);
    assertEquals(120, r.analysedMoves());
    assertEquals(120, r.totalMoves());
    assertEquals("b18.bin.gz", r.network());
    assertEquals(60, r.black().moves());
    assertEquals(60, r.white().moves());
    assertEquals(1.0, r.black().firstChoice(), 1e-9);
    assertEquals(0.0, r.white().firstChoice(), 1e-9);
    assertTrue(r.black().counts() && r.white().counts());
    assertTrue(r.black().rank() > r.white().rank() + 3, r.black() + " vs " + r.white());
    assertTrue(r.black().aiLikeness() >= PlayerRatings.AI_LIKE);
    assertTrue(r.white().aiLikeness() < 0.3);
  }

  @Test
  void theNextGamesAreInTheEngineBeforeTheFirstIsRated() {
    for (int id = 1; id <= 5; id++) records.put(id, FakeKataGo.game(100 + id, "A", "B", "B+R", ""));
    FakeKataGo fake = new FakeKataGo();
    Heard heard = new Heard();
    List<Integer> sentWhenRated = new ArrayList<>();
    heard.onRated = () -> sentWhenRated.add(fake.queries);

    run(List.of(1, 2, 3, 4, 5), fake, heard).run(true);

    assertNull(heard.error);
    assertEquals(List.of(1, 2, 3, 4, 5), heard.analysed);
    int n = RatingRun.IN_FLIGHT;
    assertEquals(List.of(n, n + 1, 5, 5, 5), sentWhenRated);
  }

  @Test
  void judgesPlayedPointsWhateverBoardTheMainWindowShows() {
    records.put(1, FakeKataGo.game(120, "Strong", "Weak", "B+R", ""));
    int width = Board.boardWidth;
    int height = Board.boardHeight;
    try {
      Board.boardWidth = 13;
      Board.boardHeight = 13;
      Heard heard = new Heard();
      run(List.of(1), new FakeKataGo(), heard).run(true);
      assertEquals(1.0, heard.rated.get(1).black().firstChoice(), 1e-9);
    } finally {
      Board.boardWidth = width;
      Board.boardHeight = height;
    }
  }

  @Test
  void ratesAGameOnceAndOnlyTheFirst210Moves() throws IOException {
    records.put(1, FakeKataGo.game(260, "Strong", "Weak", "B+R", ""));
    Heard first = new Heard();
    run(List.of(1), new FakeKataGo(), first).run(true);
    assertEquals(210, first.rated.get(1).analysedMoves());
    assertEquals(260, first.rated.get(1).totalMoves());
    assertEquals(105, first.rated.get(1).black().moves());

    // The same record under another id (imported twice): found in the store, no engine.
    records.put(7, records.get(1));
    Heard again = new Heard();
    new RatingRun(
            List.of(1, 7),
            records::get,
            RatingStore.open(dir),
            () -> fail("no engine needed"),
            48,
            "",
            again)
        .run(true);
    assertNull(again.error);
    assertTrue(again.analysed.isEmpty());
    assertEquals(first.rated.get(1), again.rated.get(7));
    assertEquals(
        1, Files.readAllLines(dir.resolve("xgboost20tun.jsonl"), StandardCharsets.UTF_8).size());
  }

  @Test
  void aDeeperRunRedoesShallowerGamesAndKeepsTheDeeperResult() {
    records.put(1, FakeKataGo.game(120, "Strong", "Weak", "B+R", ""));
    run(List.of(1), new FakeKataGo(), new Heard(), 48).run(true);

    // Deeper: the shallow result is shown first, then the game is searched again.
    Heard scan = new Heard();
    new RatingRun(
            List.of(1), records::get, RatingStore.open(dir), () -> fail("scan"), 200, "", scan)
        .run(false);
    assertEquals(48, scan.rated.get(1).visits());
    assertEquals(List.of(1), scan.pending);
    Heard deeper = new Heard();
    FakeKataGo fake = new FakeKataGo();
    run(List.of(1), fake, deeper, 200).run(true);
    assertEquals(1, fake.queries);
    assertEquals(List.of(1), deeper.analysed);
    assertEquals(200, RatingStore.open(dir).get(deeper.rated.get(1).digest()).visits());

    // Shallower than what is stored: nothing to do.
    Heard shallow = new Heard();
    new RatingRun(
            List.of(1), records::get, RatingStore.open(dir), () -> fail("stored"), 64, "", shallow)
        .run(true);
    assertTrue(shallow.analysed.isEmpty());
    assertEquals(200, shallow.rated.get(1).visits());
  }

  @Test
  void aGameRatedBeforeItsCourseWasKeptIsRatedAgainOnlyWhenAskedFor() throws IOException {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    GameRating.Side side = new GameRating.Side(3, 60, 0.4, 0.7, 1.5, 0.05);
    RatingStore.open(dir)
        .add(
            new GameRating(
                RatingStore.digest(records.get(1)), 120, 120, 48, "old", side, side, null));

    Heard plain = new Heard();
    run(List.of(1), new FakeKataGo(), plain).run(true);
    assertTrue(plain.analysed.isEmpty());

    Heard heard = new Heard();
    new RatingRun(
            List.of(1),
            records::get,
            RatingStore.open(dir),
            () -> new GameEngine(new FakeKataGo()),
            48,
            "",
            heard,
            true)
        .run(true);
    assertEquals(List.of(1), heard.analysed);
    assertNotNull(RatingStore.open(dir).get(heard.rated.get(1).digest()).story());
  }

  @Test
  void aGradeAddedAfterACutOffLineIsKept() throws Exception {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    records.put(2, FakeKataGo.game(100, "A", "B", "B+R", ""));
    run(List.of(1), new FakeKataGo(), new Heard(), 48).run(true);
    // the app was closed in the middle of writing the next grade, half a character in
    Path file = dir.resolve("xgboost20tun.jsonl");
    byte[] half = "{\"net\":\"围".getBytes(StandardCharsets.UTF_8);
    Files.write(
        file,
        java.util.Arrays.copyOf(half, half.length - 1),
        java.nio.file.StandardOpenOption.APPEND);

    run(List.of(2), new FakeKataGo(), new Heard(), 48).run(true);

    assertEquals(2, RatingStore.open(dir).size());
  }

  @Test
  void aScanCountsWhatNeedsAnalysingWithoutAnEngine() {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    Heard heard = new Heard();
    new RatingRun(
            List.of(1), records::get, RatingStore.open(dir), () -> fail("scan"), 48, "", heard)
        .run(false);
    assertEquals(List.of(1), heard.pending);
    assertNull(heard.error);
  }

  @Test
  void aGameTheEngineRefusesIsSkippedAndTheRunGoesOn() {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    records.put(2, FakeKataGo.game(100, "A", "B", "B+R", ""));
    FakeKataGo fake = new FakeKataGo();
    fake.reject = true;
    Heard heard = new Heard();
    heard.onRated = () -> fail("refused");
    RatingRun run = run(List.of(1, 2), fake, heard);
    run.run(true);
    assertEquals(Unrated.REJECTED, heard.unrated.get(1));
    assertEquals(Unrated.REJECTED, heard.unrated.get(2));
    assertNull(heard.error);
  }

  @Test
  void anEngineThatStopsEndsTheRunWithItsLastWords() {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    FakeKataGo fake = new FakeKataGo();
    fake.dies = true;
    Heard heard = new Heard();
    run(List.of(1), fake, heard).run(true);
    assertNotNull(heard.error);
    assertTrue(heard.error.contains("out of memory"), heard.error);
  }

  @Test
  void anEngineThatCannotStartEndsTheRunWithTheReason() {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    Heard heard = new Heard();
    new RatingRun(
            List.of(1),
            records::get,
            RatingStore.open(dir),
            () -> {
              throw new IOException("no KataGo set up");
            },
            48,
            "",
            heard)
        .run(true);
    assertEquals("no KataGo set up", heard.error);
  }

  @Test
  void stoppingEndsTheRunAfterTheGameInHandWithoutAnError() {
    records.put(1, FakeKataGo.game(120, "A", "B", "B+R", ""));
    records.put(2, FakeKataGo.game(110, "A", "B", "B+R", ""));
    FakeKataGo fake = new FakeKataGo();
    Heard heard = new Heard();
    RatingRun run = run(List.of(1, 2), fake, heard);
    heard.onRated = run::stop;
    run.run(true);
    assertEquals(List.of(1), heard.analysed);
    assertFalse(heard.rated.containsKey(2));
    assertNull(heard.error);
    assertTrue(fake.closed);
  }

  @Test
  void aGentleRunLooksAtOneGameAtATimeAndAsksBeforeEach() {
    for (int id = 1; id <= 4; id++) records.put(id, FakeKataGo.game(100 + id, "A", "B", "B+R", ""));
    FakeKataGo fake = new FakeKataGo();
    Heard heard = new Heard();
    List<Integer> sentWhenRated = new ArrayList<>();
    heard.onRated = () -> sentWhenRated.add(fake.queries);
    RatingRun run = run(List.of(1, 2, 3, 4), fake, heard);
    List<Integer> ratedWhenAsked = new ArrayList<>();
    run.gently(
        () -> {
          ratedWhenAsked.add(heard.analysed.size());
          if (heard.analysed.size() == 3) run.stop();
        });
    run.run(true);
    assertNull(heard.error);
    assertEquals(List.of(1, 2, 3), sentWhenRated);
    assertEquals(List.of(0, 1, 2, 3), ratedWhenAsked);
    assertEquals(List.of(1, 2, 3), heard.analysed, "stopped before the last one went in");
    assertTrue(fake.closed);
  }
}
