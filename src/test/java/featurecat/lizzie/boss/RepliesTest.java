package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyQuery;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RepliesTest {
  private static StudyAnswer.Move move(String name, int visits, double lead) {
    return new StudyAnswer.Move(name, visits, FakeKataGo.odds(lead), lead, 0, List.of(name));
  }

  /** What the boss plays in a thousand fights. */
  private static Map<String, Integer> plays(
      Challenge challenge, Map<String, Double> people, StudyAnswer.Move... moves) {
    double[] human = new double[82];
    people.forEach((name, share) -> human[StudyQuery.point(name, 9, 9)] = share);
    StudyAnswer answer =
        new StudyAnswer(
            100, 0.5, moves[0].lead(), List.of(moves), new double[81], new double[0], human);
    Replies replies = new Replies(challenge, Manner.USUAL, new Random(3)::nextDouble);
    GoPosition position = challenge.position();
    Map<String, Integer> plays = new HashMap<>();
    for (int i = 0; i < 1000; i++) {
      int point = replies.choose(position, answer, 2);
      plays.merge(StudyQuery.name(point, 9, 9), 1, Integer::sum);
    }
    return plays;
  }

  @Test
  void theDragonSeesTheOneMoveThatSavesItMoreOftenThanPeopleDo() {
    Challenge dragon = BoardFightTest.challenge(Boss.DRAGON, true);
    Map<String, Integer> plays =
        plays(
            dragon,
            Map.of("A1", 0.9, "G6", 0.09, "F3", 0.004),
            move("F3", 60, 10),
            move("G6", 30, 4));
    assertFalse(plays.containsKey("A1"), "far away, however much people like it");
    assertTrue(plays.get("F3") > 80, "what matters is seen now and then: " + plays);
    assertTrue(plays.get("G6") > plays.get("F3"), "but it plays like its rank: " + plays);
  }

  @Test
  void theMonkeyOnlyMakesTheBlundersThatManyMake() {
    Challenge monkey = BoardFightTest.challenge(Boss.MONKEY, true);
    Map<String, Double> people = Map.of("C3", 0.3, "D7", 0.2, "H2", 0.1, "B8", 0.4);
    Map<String, Integer> plays =
        plays(monkey, people, move("C3", 50, 5), move("D7", 30, -10), move("B8", 20, -10));
    assertEquals(java.util.Set.of("C3", "B8"), plays.keySet(), "D7 is rare, H2 nobody looked at");
  }
}
