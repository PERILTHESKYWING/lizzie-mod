package featurecat.lizzie.practice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyAnswer;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ReadingFinderTest {
  private static final GameMetadata INFO =
      new GameMetadata("", "", "", "", "", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");

  @Test
  void theClassicsHaveQuestionsOfEveryLength() {
    ReadingFinder finder = new ReadingFinder(new Random(1));
    for (int length = 3; length <= 15; length++) {
      int found = 0;
      for (PlayedGame game : Classics.games()) {
        Optional<Reading> reading = finder.find(game, length);
        if (reading.isEmpty()) continue;
        found++;
        check(reading.get());
      }
      assertTrue(found > 20, "length " + length + ": " + found);
    }
  }

  private static void check(Reading reading) {
    GoPosition before = reading.before();
    GoPosition after = reading.after();
    if (reading.kind() == Reading.Kind.LIBERTIES) {
      Chain chain = Chain.at(after, reading.mark());
      assertEquals(Math.min(chain.liberties().size(), Reading.MANY), reading.number());
      assertEquals(before.get(reading.mark()), after.get(reading.mark()), "the mark is visible");
      assertNotEquals(
          Chain.at(before, reading.mark()).liberties().size(),
          chain.liberties().size(),
          "the moves change the answer");
      assertTrue(reading.isRight(reading.number()));
      assertFalse(reading.isRight(reading.number() + 1));
    } else {
      assertEquals(Reading.Kind.CAPTURED, reading.kind());
      assertTrue(
          reading.points().stream().anyMatch(p -> before.get(p) != GoPosition.EMPTY),
          "a captured stone can be clicked");
    }
  }

  @Test
  void aCaptureIsFoundWithEveryStoneOfIt() {
    // White D16 and D17 are surrounded; Black takes them with the third move.
    PlayedGame game = game("C16 D16 C17 D17 E16 Q4 E17 Q16 D15 R10 D18 R5");
    Optional<Reading> reading = ReadingFinder.captured(game, new ReadingFinder.Run(6, 5, 1));
    assertTrue(reading.isPresent());
    assertEquals(java.util.Set.of(point("D16"), point("D17")), reading.get().points());
    assertTrue(reading.get().isRight(point("D17")));
    assertFalse(reading.get().isRight(point("C17")));
  }

  @Test
  void aGroupThatDiesOnTheWayIsAskedAbout() {
    PlayedGame game = game("C16 D16 C17 D17 E16 D18 E17 Q16 D15 R10 Q3 R5");
    ReadingFinder.Run run = new ReadingFinder.Run(6, 3, 1);
    double[] was = new double[361];
    double[] is = new double[361];
    for (String name : List.of("D16", "D17", "D18")) {
      was[point(name)] = -0.2; // Black to move: a little more White's
      is[point(name)] = -0.95; // White to move: Black's by now
    }
    Optional<Reading> reading =
        ReadingFinder.alive(game, run, answer(was, List.of()), answer(is, List.of()));
    assertTrue(reading.isPresent());
    assertEquals(0, reading.get().number(), "dead");
    assertEquals(GoPosition.WHITE, game.after(9).get(reading.get().mark()));
  }

  @Test
  void theNextMoveIsAskedOnlyWhenItIsUrgent() {
    PlayedGame game = game("C16 D16 C17 D17 E16 D18 E17 Q16 D15 R10 Q3 R5");
    ReadingFinder.Run run = new ReadingFinder.Run(6, 3, 1);
    double[] none = new double[361];
    StudyAnswer urgent = answer(none, List.of(move("C18", 5), move("E18", 4.4), move("K10", 0)));
    assertEquals(
        java.util.Set.of(point("C18"), point("E18")),
        ReadingFinder.next(game, run, urgent).orElseThrow().points());
    StudyAnswer calm = answer(none, List.of(move("C18", 5), move("K10", 4)));
    assertTrue(ReadingFinder.next(game, run, calm).isEmpty());
    StudyAnswer far = answer(none, List.of(move("Q4", 5), move("C18", 0)));
    assertTrue(ReadingFinder.next(game, run, far).isEmpty(), "not where the moves were");
  }

  private static StudyAnswer.Move move(String name, double lead) {
    return new StudyAnswer.Move(name, 20, 0.5, lead, 0.1, List.of(name));
  }

  private static StudyAnswer answer(double[] ownership, List<StudyAnswer.Move> moves) {
    return new StudyAnswer(100, 0.5, 0, moves, ownership, new double[0], new double[0]);
  }

  private static int point(String name) {
    return featurecat.lizzie.study.StudyQuery.point(name, 19, 19);
  }

  static PlayedGame game(String names) {
    String[] parts = names.split(" ");
    int[] moves = new int[parts.length];
    boolean[] black = new boolean[parts.length];
    for (int i = 0; i < parts.length; i++) {
      moves[i] = point(parts[i]);
      black[i] = i % 2 == 0;
    }
    return new PlayedGame("test", INFO, new GoPosition(19, 19), moves, black);
  }
}
