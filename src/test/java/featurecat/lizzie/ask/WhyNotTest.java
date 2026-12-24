package featurecat.lizzie.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class WhyNotTest {
  /** Black has two stones at C3 and C4, White one at Q16; Black to move. */
  static final StudyQuery POSITION =
      StudyQuery.of(
          new JSONObject()
              .put(
                  "initialStones",
                  new JSONArray()
                      .put(new JSONArray(List.of("B", "C3")))
                      .put(new JSONArray(List.of("B", "C4")))
                      .put(new JSONArray(List.of("W", "Q16"))))
              .put("initialPlayer", "B")
              .put("rules", "chinese")
              .put("komi", 7.5)
              .put("boardXSize", 19)
              .put("boardYSize", 19));

  /** An answer for White to move: the lead for White, and who holds Black's two stones. */
  private static JSONObject after(double lead, String reply, double corner) {
    JSONArray ownership = new JSONArray();
    for (int i = 0; i < 361; i++) {
      boolean there = i % 19 <= 3 && i / 19 >= 15;
      ownership.put(there ? corner : 0);
    }
    return new JSONObject()
        .put(
            "rootInfo",
            new JSONObject().put("visits", 200).put("winrate", 0.5).put("scoreLead", lead))
        .put("moveInfos", new JSONArray().put(FakeEngine.move(reply, 150, lead, "R4", "D5")))
        .put("ownership", ownership);
  }

  private static JSONObject answer(JSONObject query) {
    JSONArray moves = query.getJSONArray("moves");
    if (moves.isEmpty()) {
      return FakeEngine.lead(3)
          .put("moveInfos", new JSONArray().put(FakeEngine.move("C6", 200, 3, "D5")));
    }
    boolean best = moves.getJSONArray(0).getString(1).equals("C6");
    return best ? after(-3, "D5", -0.9) : after(9, "C5", 0.9);
  }

  @Test
  void aBadMoveIsShownByItsAnswerItsCostAndTheGroupItKills() {
    try (StudyEngine engine = new StudyEngine(() -> new FakeEngine(WhyNotTest::answer))) {
      WhyNot.Reason reason =
          new WhyNot(engine, 100).ask(POSITION, "K10", new StudyEngine.Job()).join();
      assertTrue(reason.black());
      assertEquals("C6", reason.best());
      assertEquals(12, reason.lost(), 1e-9);
      assertFalse(reason.isGood());
      assertEquals(List.of("K10", "C5"), reason.line(), "R4 is another matter");
      assertEquals(List.of("C6", "D5"), reason.better());
      assertEquals(1, reason.fates().size(), "White's stone keeps its fate");
      WhyNot.Fate fate = reason.fates().get(0);
      assertTrue(fate.dies());
      assertTrue(fate.black());
      assertEquals(
          Set.of(StudyQuery.point("C3", 19, 19), StudyQuery.point("C4", 19, 19)), fate.stones());
      assertEquals(1, reason.areas().size());
      assertTrue(reason.areas().get(0).contains(StudyQuery.point("A1", 19, 19)));
    }
  }

  @Test
  void theBestMoveNeedsNoReason() {
    try (StudyEngine engine = new StudyEngine(() -> new FakeEngine(WhyNotTest::answer))) {
      WhyNot.Reason reason =
          new WhyNot(engine, 100).ask(POSITION, "C6", new StudyEngine.Job()).join();
      assertTrue(reason.isGood());
      assertEquals(0, reason.lost());
      assertTrue(reason.fates().isEmpty());
    }
  }

  @Test
  void onlyMovesThatCanBePlayedAreAskedAbout() {
    assertTrue(WhyNot.isLegal(POSITION, "K10"));
    assertFalse(WhyNot.isLegal(POSITION, "C3"));
    assertFalse(WhyNot.isLegal(POSITION, "pass"));
  }
}
