package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import java.nio.file.Path;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhoneQuestionsTest {
  @TempDir Path folder;

  private final BlockingQueue<JSONObject> answers = new LinkedBlockingQueue<>();
  private final PhoneLink.Phone phone =
      new PhoneLink.Phone() {
        @Override
        public void send(JSONObject answer) {
          answers.add(answer);
        }

        @Override
        public boolean isGone() {
          return gone;
        }
      };
  private volatile boolean gone;
  private volatile Function<JSONObject, JSONObject> katago = query -> FakeEngine.lead(0);
  private final FakeEngine link = new FakeEngine(query -> katago.apply(query));
  private final StudyEngine engine = new StudyEngine(() -> link);
  private PhoneGames games;

  private JSONObject ask(JSONObject question) throws InterruptedException {
    if (games == null) games = new PhoneGames(folder);
    new PhoneQuestions(engine, games, () -> new JSONObject().put("name", "PC"))
        .ask(question, phone);
    JSONObject answer = answers.poll(20, TimeUnit.SECONDS);
    assertEquals(question.get("id"), answer.get("id"));
    return answer;
  }

  @AfterEach
  void close() {
    engine.close();
    if (games != null) games.close();
  }

  private static JSONObject question(String what) {
    return new JSONObject()
        .put("id", 5)
        .put("do", what)
        .put("size", 19)
        .put("komi", 6.5)
        .put("moves", new JSONArray("[1,60,2,-1]"));
  }

  @Test
  void aSearchIsAskedAsThePhoneCountsAndAnsweredForTheSideToMove() throws Exception {
    katago =
        query ->
            FakeEngine.answer(
                point -> point == 0 ? 0.987 : 0,
                FakeEngine.move("Q16", 90, 1.234, "D4", "pass"),
                FakeEngine.move("D16", 10, 0.5));
    JSONObject answer =
        ask(
            question("search")
                .put("visits", 400)
                .put("ownership", true)
                .put("territory", true)
                .put("black", new JSONArray("[72]"))
                .put("first", 2));
    JSONObject query = link.asked.get(0);
    assertEquals(400, query.getInt("maxVisits"));
    assertEquals(6.5, query.getDouble("komi"));
    assertEquals("TERRITORY", query.getJSONObject("rules").getString("scoring"));
    assertEquals("0", query.getJSONObject("rules").getString("whiteHandicapBonus"));
    assertEquals("[[\"B\",\"Q16\"]]", query.getJSONArray("initialStones").toString());
    assertEquals("W", query.getString("initialPlayer"));
    assertEquals("[[\"B\",\"D16\"],[\"W\",\"pass\"]]", query.getJSONArray("moves").toString());
    JSONObject best = answer.getJSONArray("moves").getJSONObject(0);
    assertEquals(72, best.getInt("point"));
    assertEquals(90, best.getInt("visits"));
    assertEquals(1.23, best.getDouble("lead"));
    assertEquals("[72,288,-1]", best.getJSONArray("line").toString());
    assertEquals(361, answer.getJSONArray("ownership").length());
    assertEquals(0.99, answer.getJSONArray("ownership").getDouble(0));
  }

  @Test
  void aLookSaysWhatAPlayerOfTheRankWouldDo() throws Exception {
    katago = query -> FakeEngine.human("Q16", 0.25).put("ownership", new JSONArray());
    JSONObject answer = ask(question("look").put("profile", "rank_3k"));
    assertEquals("rank_3k", FakeEngine.profile(link.asked.get(0)));
    assertEquals(0.25, answer.getJSONArray("policy").getDouble(72));
    JSONObject settings = link.asked.get(0).getJSONObject("overrideSettings");
    assertFalse(settings.getBoolean("ignorePreRootHistory"));
  }

  @Test
  void aSearchCanBeKeptToSomeMovesAndSayWhatTheNetworksWant() throws Exception {
    katago = query -> FakeEngine.human("Q16", 0.25).put("policy", new JSONArray("[0.5,-1]"));
    JSONObject answer =
        ask(
            question("search")
                .put("visits", 40)
                .put("policy", true)
                .put("only", new JSONArray("[72,-1]"))
                .put("profile", "proyear_1990"));
    JSONObject query = link.asked.get(0);
    JSONObject only = query.getJSONArray("allowMoves").getJSONObject(0);
    assertEquals("[\"Q16\",\"pass\"]", only.getJSONArray("moves").toString());
    assertEquals("proyear_1990", FakeEngine.profile(query));
    assertEquals("[0.5,-1]", answer.getJSONArray("policy").toString());
    assertEquals(0.25, answer.getJSONArray("human").getDouble(72));
    ask(question("search").put("visits", 40).put("without", 72));
    JSONObject without = link.asked.get(1).getJSONArray("avoidMoves").getJSONObject(0);
    assertEquals("[\"Q16\"]", without.getJSONArray("moves").toString());
  }

  @Test
  void withoutTheHumanNetworkThePhoneIsToldSo() throws Exception {
    StudyEngine without =
        new StudyEngine(
            () ->
                new StudyEngine.Link() {
                  @Override
                  public JSONObject request(JSONObject query, java.time.Duration timeout)
                      throws Exception {
                    throw new HumanLens.NoHumanNetwork();
                  }

                  @Override
                  public void close() {}
                });
    try (without) {
      new PhoneQuestions(without, null, JSONObject::new)
          .ask(question("look").put("profile", "rank_3k"), phone);
      JSONObject answer = answers.poll(20, TimeUnit.SECONDS);
      assertTrue(answer.has("error"));
      assertFalse(answer.getBoolean("human"));
    }
  }

  @Test
  void whatKataGoCouldNotTakeNeverReachesIt() throws Exception {
    for (JSONObject bad :
        new JSONObject[] {
          question("search").put("visits", 10).put("size", 25),
          question("search").put("visits", 10).put("komi", 6.3),
          question("search").put("visits", 10).put("moves", new JSONArray("[1,361]")),
          question("search").put("visits", 10).put("black", new JSONArray("[-1]")),
          question("search"),
          question("search").put("visits", 10).put("only", new JSONArray("[361]")),
          question("search").put("visits", 10).put("only", new JSONArray()),
          question("look").put("profile", "rank_3k\",\"x"),
          question("dance"),
          question("save")
        }) {
      assertTrue(ask(bad).has("error"), bad.toString());
    }
    assertTrue(link.asked.isEmpty());
    assertThrows(
        IllegalArgumentException.class,
        () -> PhoneQuestions.position(question("search").put("komi", 1000)));
  }

  @Test
  void questionsOfAPhoneThatLeftAreDropped() throws Exception {
    gone = true;
    assertTrue(ask(question("search").put("visits", 10)).has("error"));
    assertTrue(link.asked.isEmpty());
  }

  @Test
  void theGreetingSaysWhoThisIsAndGamesAreKept() throws Exception {
    assertEquals("PC", ask(question("hello")).getString("name"));
    JSONObject saved =
        ask(question("save").put("game", "abcd1").put("day", "2026-12-25").put("sgf", "(;GM[1])"));
    assertFalse(saved.has("error"));
    assertTrue(folder.resolve("2026-12-25 (abcd1).sgf").toFile().exists());
  }
}
