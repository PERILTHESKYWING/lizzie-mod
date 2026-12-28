package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.get;
import static featurecat.lizzie.gui.StudyEdt.run;
import static featurecat.lizzie.gui.StudyEdt.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Classics;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyQuery;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PuzzleDrillsTest {
  private static final PlayedGame GAME = Classics.games().get(0);

  @TempDir Path folder;
  private FakePracticeDesk desk;
  private PuzzlePool pool;

  @BeforeEach
  void open() throws Exception {
    StringBuilder lines = new StringBuilder();
    for (int moves = 30; moves < 60; moves++) {
      lines.append(PuzzleLines.of(GAME, moves, 1500 + 20 * (moves - 30))).append('\n');
    }
    Files.writeString(folder.resolve("puzzles.jsonl"), lines);
    desk =
        new FakePracticeDesk(
            folder,
            () ->
                new FakeEngine(
                    query -> {
                      String only = FakeEngine.only(query);
                      double lead =
                          only.isEmpty()
                              ? 5
                              : only.startsWith("A") ? 4.5 : only.startsWith("K") ? -5 : -2;
                      return FakeEngine.answer(
                          i -> 0,
                          FakeEngine.move(only.isEmpty() ? "T1" : only, 50, lead, "T2", "S1"));
                    }));
    pool = desk.puzzles();
  }

  @AfterEach
  void close() {
    desk.close();
  }

  /** An empty point whose column is {@code letter}. */
  private static int empty(Puzzle puzzle, String letter) {
    return IntStream.range(0, 361)
        .filter(p -> puzzle.position().get(p) == 0 && !puzzle.right().contains(p))
        .filter(p -> StudyQuery.name(p, 19, 19).startsWith(letter))
        .findFirst()
        .orElseThrow();
  }

  private AnswerLog.Answer last(String kind) {
    List<AnswerLog.Answer> all = desk.answers.of(kind);
    return all.get(all.size() - 1);
  }

  @Test
  void theFirstTryMovesTheRatingAndTheNextOnesDoNot() throws Exception {
    PuzzleDrill drill = get(() -> new PuzzleDrill(desk, new PracticeBoard(desk), pool));
    assertEquals(StudyTexts.get("Study.puzzle.about"), drill.reached());
    run(drill::opened);
    until(() -> drill.puzzle() != null);
    int before = drill.score().number();
    run(
        () -> {
          drill.clicked(empty(drill.puzzle(), "K"));
          drill.stillLooking();
          assertEquals(StudyTexts.get("Study.ask.thinking"), drill.said());
        });
    until(() -> drill.stage() == PuzzleDrill.Stage.WRONG);
    assertTrue(drill.score().number() < before);
    assertFalse(last(PuzzleDrill.KIND).ok());
    run(() -> drill.clicked(drill.puzzle().right().get(0)));
    assertEquals(1, desk.answers.of(PuzzleDrill.KIND).size(), "retry first");
    run(drill::next);
    until(() -> drill.puzzle() != null);
    int low = drill.score().number();
    run(() -> drill.clicked(drill.puzzle().right().get(0)));
    assertEquals(PuzzleDrill.Stage.DONE, drill.stage());
    assertTrue(last(PuzzleDrill.KIND).ok());
    assertTrue(drill.score().number() > low);
    assertTrue(drill.reached().contains(String.valueOf(drill.score().number())));
    run(drill::closed);
  }

  @Test
  void aMoveKataGoFindsAsGoodIsRight() throws Exception {
    PuzzleDrill drill = get(() -> new PuzzleDrill(desk, new PracticeBoard(desk), pool));
    run(drill::opened);
    until(() -> drill.puzzle() != null);
    run(() -> drill.clicked(empty(drill.puzzle(), "A")));
    until(() -> drill.stage() == PuzzleDrill.Stage.DONE);
    assertTrue(last(PuzzleDrill.KIND).ok());
    run(drill::closed);
  }

  /** Moves of Black, White, Black and so on. */
  private static PlayedGame game(String names) {
    String[] parts = names.split(" ");
    int[] moves = new int[parts.length];
    boolean[] black = new boolean[parts.length];
    for (int i = 0; i < parts.length; i++) {
      moves[i] = StudyQuery.point(parts[i], 19, 19);
      black[i] = i % 2 == 0;
    }
    return new PlayedGame("test", GAME.info(), GAME.start(), moves, black);
  }

  @Test
  void aPointThatCannotBePlayedIsNoAnswer() throws Exception {
    // A1 is suicide for Black, and White has just taken the ko at Q10.
    PlayedGame game = game("P10 A2 Q11 B1 Q9 Q12 C3 R11 C5 S10 C7 R9 R10 Q10 C9");
    int suicide = StudyQuery.point("A1", 19, 19);
    int ko = StudyQuery.point("R10", 19, 19);
    PlayedGame part =
        new PlayedGame(
            "test",
            game.info(),
            game.start(),
            java.util.Arrays.copyOf(game.moves(), 14),
            java.util.Arrays.copyOf(game.black(), 14));
    Puzzle puzzle =
        new Puzzle(
            part,
            List.of(StudyQuery.point("K10", 19, 19)),
            List.of("K10"),
            5,
            1500,
            Puzzle.Phase.OPENING,
            false);
    PuzzleDrill drill = get(() -> new PuzzleDrill(desk, new PracticeBoard(desk), pool));
    run(
        () -> {
          drill.ask(puzzle);
          drill.clicked(suicide);
          drill.clicked(ko);
        });
    assertEquals(PuzzleDrill.Stage.ASKING, drill.stage(), "KataGo would find it as good as any");
    run(() -> drill.clicked(StudyQuery.point("D10", 19, 19)));
    assertEquals(PuzzleDrill.Stage.JUDGING, drill.stage());
    run(drill::closed);

    GuessDrill guess = get(() -> new GuessDrill(desk, new PracticeBoard(desk)));
    run(() -> guess.start(game));
    for (int moves = 8; moves < 14; moves += 2) {
      int next = moves + 2;
      run(guess::opened);
      run(() -> guess.clicked(game.moves()[guess.moves()]));
      until(() -> guess.moves() == next);
    }
    run(
        () -> {
          guess.clicked(suicide);
          guess.clicked(ko);
        });
    assertEquals(GuessDrill.Stage.ASKING, guess.stage());
    run(guess::closed);
  }

  @Test
  void theRushEndsWithTheTimeOrTheThirdMiss() throws Exception {
    long[] now = {0};
    RushDrill drill = get(() -> new RushDrill(desk, new PracticeBoard(desk), pool, () -> now[0]));
    run(drill::opened);
    run(drill::start);
    int first = drill.puzzle().rating();
    run(() -> drill.clicked(drill.puzzle().right().get(0)));
    assertEquals(1, drill.solved());
    now[0] += 60_000; // between two puzzles the clock stands still
    run(drill::goOn);
    assertTrue(drill.puzzle().rating() >= first);
    now[0] += 100_000;
    run(drill::tick);
    assertEquals(RushDrill.Stage.PLAYING, drill.stage());
    now[0] += 80_000;
    run(drill::tick);
    assertEquals(RushDrill.Stage.OVER, drill.stage());
    assertEquals(1, last(RushDrill.RESULT).level());
    assertEquals(StudyTexts.get("Study.rush.best", 1), drill.reached());

    run(drill::start);
    String right = StudyQuery.name(drill.puzzle().right().get(0), 19, 19);
    for (int i = 0; i < 3; i++) {
      run(() -> drill.clicked(empty(drill.puzzle(), "K")));
      run(drill::goOn);
    }
    assertEquals(RushDrill.Stage.OVER, drill.stage());
    assertEquals(3, drill.missed());
    run(drill::lookAtMiss);
    assertTrue(get(drill::said).contains(right + ","), "the first one that was missed");
    assertEquals(2, desk.answers.of(RushDrill.RESULT).size());
    run(drill::closed);
    assertTrue(get(() -> drill.timers().stream().noneMatch(javax.swing.Timer::isRunning)));
  }

  @Test
  void guessingAGameFromTheWinnersSide() throws Exception {
    GuessDrill drill = get(() -> new GuessDrill(desk, new PracticeBoard(desk)));
    PlayedGame game =
        Classics.games().stream()
            .filter(g -> g.info().result().startsWith("W"))
            .findFirst()
            .orElseThrow();
    run(() -> drill.start(game));
    assertEquals(9, drill.moves(), "White's first move after the opening ones");
    int first = game.moves()[9];
    run(() -> drill.clicked(first));
    until(() -> !desk.answers.of(GuessDrill.KIND).isEmpty());
    assertTrue(last(GuessDrill.KIND).ok());
    assertEquals(1, drill.counts().get(0).number());
    run(drill::opened); // asks the same move again, now with the window there
    run(() -> drill.clicked(first));
    until(() -> drill.moves() > 9);

    assertFalse(get(() -> drill.why().isVisible()));
    int second = drill.moves();
    String mine = "K10".equals(StudyQuery.name(game.moves()[second], 19, 19)) ? "K11" : "K10";
    run(() -> drill.clicked(StudyQuery.point(mine, 19, 19)));
    until(() -> drill.why().isVisible());
    assertTrue(drill.said().contains(mine), drill.said());
    assertTrue(drill.said().contains(StudyQuery.name(game.moves()[second], 19, 19)), drill.said());
    run(() -> drill.why().doClick());
    run(drill::closed);
  }
}
