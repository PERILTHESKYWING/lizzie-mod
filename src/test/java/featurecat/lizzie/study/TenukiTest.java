package featurecat.lizzie.study;

import static featurecat.lizzie.study.FakeEngine.answer;
import static featurecat.lizzie.study.FakeEngine.move;
import static featurecat.lizzie.study.FakeEngine.only;
import static featurecat.lizzie.study.FakeEngine.played;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class TenukiTest {
  /** White just played Q4; leaving it costs what {@code elsewhere} is short of the answer's 5. */
  private static Tenuki.Verdict judge(double elsewhere) throws Exception {
    try (StudyEngine engine =
        new StudyEngine(
            () ->
                new FakeEngine(
                    query -> {
                      if (played(query, 1).isEmpty()) {
                        if (only(query).isEmpty()) return answer(i -> 0);
                        return only(query).startsWith("M")
                            ? answer(i -> i == 16 * 19 + 16 ? 1 : 0, move("R4", 90, 5))
                            : answer(i -> 0, move("D16", 90, elsewhere));
                      }
                      assertEquals("D16", played(query, 1));
                      return answer(
                          i -> i == 16 * 19 + 16 ? 1 : 0,
                          move("R3", 50, -elsewhere, "Q3", "R5", "D4", "R6"));
                    }))) {
      return new Tenuki(engine)
          .judge(StudyQueryTest.game().upTo(0).play("Q4"), "Q4", new StudyEngine.Job())
          .get();
    }
  }

  @Test
  void aMoveThatHasToBeAnswered() throws Exception {
    Tenuki.Verdict verdict = judge(-4);
    assertEquals(Tenuki.Answer.NO, verdict.answer());
    assertEquals(9, verdict.cost(), 1e-9);
    assertEquals("R4", verdict.reply());
    assertEquals(
        List.of("D16", "R3", "Q3", "R5"),
        verdict.line(),
        "the line ends where it leaves the fight");
    assertTrue(verdict.lost().contains(16 * 19 + 16));
    assertEquals(2, verdict.lost().sum(), 1e-9);
  }

  @Test
  void aMoveThatCanWait() throws Exception {
    assertEquals(Tenuki.Answer.YES, judge(8).answer());
    assertEquals(Tenuki.Answer.EITHER, judge(5.4).answer());
    assertEquals(Tenuki.Answer.EITHER, judge(4.6).answer());
  }

  @Test
  void theAreasAMistakeGaveAway() {
    double[] best = new double[361];
    double[] played = new double[361];
    for (int i = 0; i < 5; i++) {
      best[i] = -1; // ours after the best move
      played[i] = 1;
    }
    played[360] = 0.3;
    List<Region> areas = PointLoss.areas(best, played, 19, 10);
    assertEquals(1, areas.size(), "the far corner is too little to show");
    assertEquals(10, areas.get(0).sum(), 1e-9);
  }
}
