package featurecat.lizzie.practice;

import static featurecat.lizzie.practice.ReadingFinderTest.game;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PuzzleTest {
  private static final PlayedGame GAME = game("Q16 D4 C16 Q4 E3 D3 E4 D5 F2 C11");

  static int point(String name) {
    return StudyQuery.point(name, 19, 19);
  }

  private static StudyAnswer.Move move(String name, int visits, double lead, double winrate) {
    return new StudyAnswer.Move(name, visits, winrate, lead, 0.1, List.of(name, "Q10"));
  }

  private static StudyAnswer answer(StudyAnswer.Move... moves) {
    return new StudyAnswer(
        400, 0.5, 0, List.of(moves), new double[0], new double[0], new double[0]);
  }

  @Test
  void onlyAMoveFarBetterThanAllOthersMakesAPuzzle() {
    Puzzle open = PuzzleFinder.open(GAME, 7);
    assertFalse(open.isBlackToMove());
    Puzzle puzzle =
        PuzzleFinder.choose(open, answer(move("D6", 300, 5, 0.6), move("C3", 60, 1, 0.5)), 8)
            .orElseThrow();
    assertEquals(List.of(point("D6")), puzzle.right());
    assertEquals(4, puzzle.gap(), 1e-9);
    assertEquals(List.of("D6", "Q10"), puzzle.line());
    assertTrue(
        PuzzleFinder.choose(open, answer(move("D6", 300, 5, 0.6), move("C3", 60, 3, 0.55)), 8)
            .isEmpty(),
        "two points decide nothing");
    assertEquals(
        2.5,
        PuzzleFinder.choose(open, answer(move("D6", 300, 1, 0.55), move("C3", 60, -1.5, 0.4)), 8)
            .orElseThrow()
            .gap(),
        1e-9,
        "but they do when the game hangs on them");
    assertEquals(
        8,
        PuzzleFinder.choose(
                open,
                answer(move("D6", 398, 5, 0.6), move("C3", 1, -3, 0.2), move("K10", 1, -9, 0.1)),
                8)
            .orElseThrow()
            .gap(),
        1e-9,
        "all others lose, and got one visit each");
    assertTrue(
        PuzzleFinder.choose(open, answer(move("D6", 300, 45, 0.99), move("C3", 60, 40, 0.99)), 8)
            .isEmpty(),
        "the game is over");
    assertEquals(
        List.of(point("D6"), point("C3")),
        PuzzleFinder.choose(
                open,
                answer(move("D6", 300, 5, 0.6), move("C3", 60, 4.5, 0.6), move("K10", 40, 0, 0.4)),
                8)
            .orElseThrow()
            .right(),
        "two moves that do the same");
  }

  @Test
  void whereNothingElseWasTriedTheOthersAreSearchedToo() throws Exception {
    List<JSONObject> asked = new ArrayList<>();
    FakeEngine link =
        new FakeEngine(
            query -> {
              asked.add(query);
              boolean others = query.has("avoidMoves");
              return FakeEngine.lead(9)
                  .put(
                      "moveInfos",
                      new JSONArray()
                          .put(
                              others
                                  ? FakeEngine.move("C3", 90, -4).put("winrate", 0.3)
                                  : FakeEngine.move("D6", 400, 9)));
            });
    try (StudyEngine engine = new StudyEngine(() -> link)) {
      Puzzle open = PuzzleFinder.open(GAME, 7);
      StudyAnswer answer = engine.compare(open.query(), 400, new StudyEngine.Job()).get();
      Puzzle puzzle = PuzzleFinder.choose(open, answer, 8).orElseThrow();
      assertEquals(List.of(point("D6")), puzzle.right());
      assertEquals(13, puzzle.gap(), 1e-9);
      JSONObject avoid = asked.get(1).getJSONArray("avoidMoves").getJSONObject(0);
      assertEquals("W", avoid.getString("player"));
      assertEquals(List.of("D6"), avoid.getJSONArray("moves").toList());
      assertEquals(100, asked.get(1).getInt("maxVisits"));
    }
  }

  @Test
  void itLooksWhereAMistakeWasPlayedAndRightAfterIt() {
    // After 3 moves the side to move leads by 1; its move leaves the other side 4 ahead.
    double[] leads = {1, 4, -4, 5, -5, 5};
    assertEquals(Set.of(3, 4), PuzzleFinder.places(GAME, 3, leads));
    double[] quiet = {1, -1, 1.4, -1, 1};
    assertEquals(Set.of(), PuzzleFinder.places(GAME, 3, quiet));
  }

  @Test
  void aMoveThatWaitsOnTheBoardIsAskedForOnce() {
    Puzzle early = answered(puzzle(5, 1500), 4, 60);
    Puzzle clearest = answered(puzzle(7, 1500), 9, 60, 61);
    Puzzle other = answered(puzzle(9, 1500), 3, 80);
    assertEquals(List.of(clearest, other), PuzzleFinder.apart(List.of(early, clearest, other)));
  }

  private static Puzzle answered(Puzzle puzzle, double gap, Integer... right) {
    return new Puzzle(
        puzzle.game(), List.of(right), List.of(), gap, puzzle.rating(), puzzle.phase(), false);
  }

  @Test
  void theRatingIsWhereHalfOfThePlayersFindIt() {
    int middle = PuzzleFinder.rating(new double[] {0.05, 0.1, 0.2, 0.5, 0.7, 0.8, 0.85, 0.9});
    assertEquals(PuzzleRating.DAN, middle, 160);
    int hard = PuzzleFinder.rating(new double[] {0.01, 0.01, 0.02, 0.05, 0.1, 0.2, 0.3, 0.4});
    assertTrue(hard > middle + 300, hard + " after " + middle);
    assertEquals(
        -1, PuzzleFinder.rating(new double[] {0, 0, 0, 0, 0, 0.01, 0.05, 0.1}), "for machines");
    assertEquals(
        -1, PuzzleFinder.rating(new double[] {0.7, 0.8, 0.9, 0.9, 1, 1, 1, 1}), "no thought");
  }

  private static AnswerLog.Answer solved(int level, boolean ok, Instant at) {
    return new AnswerLog.Answer(at, "puzzle", "", "", "", ok, level, 0, "", 0, "", 1000);
  }

  @Test
  void theRatingFollowsTheAnswersAndSettles() {
    PuzzleRating start = PuzzleRating.after(StudyRank.dan(1), List.of());
    assertEquals(2000, start.value());
    assertEquals("1d", PuzzleRating.rank(2000).label());
    assertEquals("5k", PuzzleRating.rank(PuzzleRating.of(StudyRank.kyu(5))).label());
    assertEquals(0.5, start.chance(2000), 1e-9);
    List<AnswerLog.Answer> answers = new ArrayList<>();
    Instant at = Instant.parse("2026-01-01T10:00:00Z");
    double lastStep = Double.MAX_VALUE;
    for (int i = 0; i < 60; i++) {
      // A 4 dan solves what is below 2225 and misses what is above it.
      double rating = PuzzleRating.after(StudyRank.dan(1), answers).value();
      answers.add(solved((int) rating, rating < 2225, at.plusSeconds(60L * i)));
      if (i == 0) lastStep = Math.abs(PuzzleRating.after(StudyRank.dan(1), answers).change());
    }
    PuzzleRating later = PuzzleRating.after(StudyRank.dan(1), answers);
    assertEquals(2225, later.value(), 60);
    assertTrue(Math.abs(later.change()) < lastStep / 4, "small steps by now");
    assertTrue(later.deviation() < 70);
    answers.add(solved(2225, true, at.plus(Duration.ofDays(400))));
    assertTrue(
        PuzzleRating.after(StudyRank.dan(1), answers).change() > 20, "a long rest leaves doubt");
  }

  @Test
  void aPuzzleIsReadBackAsItWasWritten() {
    Puzzle puzzle = puzzle(7, 1900);
    Puzzle read = Puzzle.read(new JSONObject(puzzle.json().toString()));
    assertEquals(puzzle.id(), read.id());
    assertEquals(puzzle.right(), read.right());
    assertEquals(puzzle.line(), read.line());
    assertEquals(puzzle.rating(), read.rating());
    assertEquals(puzzle.isBlackToMove(), read.isBlackToMove());
    assertEquals(puzzle.query().json().toMap(), read.query().json().toMap());
  }

  static Puzzle puzzle(int moves, int rating) {
    Puzzle open = PuzzleFinder.open(GAME, moves);
    return new Puzzle(
        open.game(), List.of(point("D6")), List.of("D6", "C3"), 4, rating, open.phase(), false);
  }

  @Test
  void thePoolFillsKeepsAndHandsOutTheOneThatFits(@TempDir Path folder) throws IOException {
    Path file = folder.resolve("puzzles.jsonl");
    Deque<CompletableFuture<List<Puzzle>>> searches = new ArrayDeque<>();
    PuzzlePool pool = pool(file, searches);
    List<Throwable> heard = new ArrayList<>();
    pool.open(heard::add);
    searches.removeFirst().complete(List.of(puzzle(5, 1500), puzzle(6, 2100)));
    searches.removeFirst().complete(List.of(puzzle(6, 2100), puzzle(7, 1900)));
    assertEquals(3, pool.waiting(p -> true), "the same position counts once");
    assertEquals(java.util.Arrays.asList(null, null), heard);
    pool.close();
    assertEquals(3, Files.readAllLines(file).size());

    PuzzlePool later = pool(file, searches);
    assertEquals(1900, later.take(1800, p -> true, Set.of()).orElseThrow().rating());
    assertEquals(
        2100,
        later.take(1500, p -> true, Set.of(puzzle(5, 0).id())).orElseThrow().rating(),
        "one that was solved is not given again");
    assertEquals(0, later.waiting(p -> true));
  }

  @Test
  void theFirstPuzzlesComeWithTheApp(@TempDir Path folder) {
    List<String> shipped = PuzzlePool.shipped();
    assertTrue(shipped.size() >= 12, "enough for a first Three minutes");
    PuzzlePool pool = new PuzzlePool(folder.resolve("p.jsonl"), () -> shipped, job -> null, null);
    assertEquals(shipped.size(), pool.waiting(p -> true), "every one can be read");
    Map<String, List<Puzzle>> games =
        shipped.stream()
            .map(line -> Puzzle.read(new JSONObject(line)))
            .collect(Collectors.groupingBy(p -> p.game().id()));
    for (List<Puzzle> game : games.values()) {
      assertEquals(game.size(), PuzzleFinder.apart(game).size(), "the same move asked for twice");
    }
  }

  @Test
  void newPuzzlesOfTheAppJoinTheOnesKept(@TempDir Path folder) throws IOException {
    Path file = folder.resolve("p.jsonl");
    Files.writeString(file, puzzle(5, 1500).json() + "\n");
    List<String> shipped =
        List.of(puzzle(5, 1500).json().toString(), puzzle(6, 2100).json().toString());
    PuzzlePool pool = new PuzzlePool(file, () -> shipped, job -> null, null);
    assertEquals(2, pool.waiting(p -> true));
  }

  @Test
  void aSearchThatFailsStopsAndCanBeStartedAgain(@TempDir Path folder) {
    Deque<CompletableFuture<List<Puzzle>>> searches = new ArrayDeque<>();
    PuzzlePool pool = pool(folder.resolve("p.jsonl"), searches);
    List<Throwable> heard = new ArrayList<>();
    pool.open(heard::add);
    searches.removeFirst().completeExceptionally(new IOException("no engine"));
    assertEquals("no engine", heard.get(0).getMessage());
    assertTrue(searches.isEmpty());
    pool.open(heard::add);
    assertEquals(1, searches.size());
    pool.close();
    searches.removeFirst().complete(List.of(puzzle(5, 1500)));
    assertEquals(0, pool.waiting(p -> true), "nobody waits for it any more");
  }

  private static PuzzlePool pool(Path file, Deque<CompletableFuture<List<Puzzle>>> searches) {
    return new PuzzlePool(
        file,
        List::of,
        job -> {
          CompletableFuture<List<Puzzle>> search = new CompletableFuture<>();
          searches.add(search);
          return search;
        },
        StudyEngine.Job::new);
  }
}
