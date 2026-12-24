package featurecat.lizzie.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyEngine;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class AskAiTest {
  /** Black leads by 3 and wants C6; after K10 White answers C5 and leads by 9. */
  private static JSONObject answer(JSONObject query) {
    if (query.getJSONArray("moves").isEmpty()) {
      return FakeEngine.lead(3)
          .put("moveInfos", new JSONArray().put(FakeEngine.move("C6", 200, 3, "D5")));
    }
    return FakeEngine.lead(9)
        .put("moveInfos", new JSONArray().put(FakeEngine.move("C5", 200, 9, "D4")));
  }

  private final List<List<AskAi.Turn>> heard = new ArrayList<>();
  private final List<List<String>> tested = new ArrayList<>();

  private AskAi.Reply ask(String... replies) throws Exception {
    Deque<String> next = new ArrayDeque<>(List.of(replies));
    try (StudyEngine engine = new StudyEngine(() -> new FakeEngine(AskAiTest::answer))) {
      return new AskAi(engine, 50)
          .ask(
              talk -> {
                heard.add(List.copyOf(talk));
                return next.removeFirst();
              },
              "Why not K10?",
              "English",
              WhyNotTest.POSITION,
              List.of(),
              new StudyEngine.Job(),
              tested::add);
    }
  }

  @Test
  void theModelAsksForTestsAndAnswersWithWhatTheyShow() throws Exception {
    AskAi.Reply reply =
        ask(
            "{\"test\": [[\"K10\"], [\"C3\"]]}",
            "Here you go: {\"say\": [{\"text\": \"White cuts at C5 and leads by 9 points.\","
                + " \"test\": 1}, {\"text\": \"C6 keeps the corner.\", \"test\": 0}]}");
    assertEquals(2, reply.said().size());
    assertEquals(1, reply.said().get(0).test());
    assertEquals(List.of("K10", "C5", "D4"), reply.tests().get(1).line());
    assertTrue(reply.tests().get(1).blackFirst());
    assertEquals(-9, reply.tests().get(1).blackLead());
    assertEquals(List.of(List.of(), List.of("K10")), tested, "C3 is taken");
    String told = heard.get(1).get(heard.get(1).size() - 1).text();
    assertTrue(told.contains("Test 1: after K10. White to move, White is ahead by 9.0"), told);
    assertTrue(told.contains("12.0 points better for White than test 0"), told);
    assertTrue(told.contains("C3 cannot be played there"), told);
    String first = heard.get(0).get(1).text();
    assertTrue(first.contains("Black to move."), first);
    assertTrue(first.endsWith("The question: Why not K10?"), first);
  }

  @Test
  void aSentenceItsTestDoesNotShowIsSentBackAndThenLeftOut() throws Exception {
    String mixed =
        "{\"say\": [{\"text\": \"C6 is big.\", \"test\": 0},"
            + " {\"text\": \"White dies at R4.\", \"test\": 0},"
            + " {\"text\": \"It is worth 20 points.\", \"test\": 0},"
            + " {\"text\": \"Trust me.\", \"test\": 7}]}";
    AskAi.Reply reply = ask(mixed, mixed);
    assertEquals(List.of("C6 is big."), reply.said().stream().map(s -> s.text()).toList());
    String told = heard.get(1).get(heard.get(1).size() - 1).text();
    assertTrue(told.contains("R4 is not in test 0"), told);
    assertTrue(told.contains("20 points is not what test 0 says"), told);
    assertTrue(told.contains("\"Trust me.\" names no test there is"), told);
  }

  @Test
  void anAnswerWithNothingBehindItIsNone() {
    String loose = "White is simply stronger here.";
    assertThrows(AskAi.NothingShown.class, () -> ask(loose, loose, loose, loose, loose));
  }

  @Test
  void theBoardIsWrittenWithItsCoordinates() {
    String facts = AskAi.facts(WhyNotTest.POSITION);
    assertTrue(facts.contains("    A B C D E F G H J K"), facts);
    assertTrue(facts.contains("16  . . . . . . . . . . . . . . . O"), facts);
    assertTrue(facts.contains(" 4  . . X"), facts);
  }
}
