package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.GameMovesTest;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LiveAlertsTest {
  private final AtomicInteger asked = new AtomicInteger();
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () ->
              new FakeEngine(
                  query -> {
                    JSONObject answer = answer(query);
                    asked.incrementAndGet();
                    return answer;
                  }));
  private final AtomicInteger guessing = new AtomicInteger();
  private BoardHistoryNode last = new BoardHistoryNode(BoardData.empty(19, 19));

  {
    desk.game.root = last;
    desk.game.current = last;
    desk.live = true;
  }

  @AfterEach
  void stop() {
    desk.engine.close();
    desk.myGames.close();
  }

  /** One good move after 30 and after 34 moves, and quiet positions everywhere else. */
  private static JSONObject answer(JSONObject query) {
    int moves = query.getJSONArray("moves").length();
    boolean sharp = moves == 30 || moves == 34;
    JSONObject best = FakeEngine.move("D4", 150, 0).put("winrate", 0.6);
    JSONObject second = FakeEngine.move("Q4", 50, sharp ? -6 : 0).put("winrate", sharp ? 0.3 : 0.6);
    JSONArray looked = new JSONArray();
    if (!query.has("avoidMoves")) looked.put(best);
    // All visits go to the only good move, so the others are asked about apart.
    if (!sharp || query.has("avoidMoves")) looked.put(second);
    if (moves == 45) { // the 45th move gave six points away
      return FakeEngine.lead(6)
          .put(
              "moveInfos",
              new JSONArray()
                  .put(FakeEngine.move("D4", 150, 6).put("winrate", 0.8))
                  .put(FakeEngine.move("Q4", 50, 6).put("winrate", 0.8)));
    }
    return FakeEngine.lead(0).put("moveInfos", looked);
  }

  private void play(int count) {
    for (int i = 0; i < count; i++) {
      int number = last.getData().moveNumber + 1;
      last =
          last.add(GameMovesTest.move((number * 5) % 19, number / 19 * 2, number % 2 == 1, number));
    }
  }

  private void arrive(LiveAlerts alerts, int count) throws Exception {
    int before = asked.get();
    StudyEdt.run(
        () -> {
          play(count);
          alerts.look();
        });
    StudyEdt.until(() -> asked.get() > before);
    StudyEdt.run(() -> {});
    StudyEdt.run(() -> {});
  }

  @Test
  void oneCardForADecisiveMomentAndThenQuietForAWhile() throws Exception {
    play(20);
    LiveAlerts alerts = StudyEdt.get(() -> new LiveAlerts(desk, guessing::incrementAndGet));
    arrive(alerts, 0); // joined at move 20
    assertFalse(alerts.card().isVisible());
    arrive(alerts, 9);
    assertFalse(alerts.card().isVisible());
    arrive(alerts, 1);
    StudyEdt.until(() -> alerts.card().isVisible());
    assertEquals(StudyTexts.get("Study.live.key", 30), alerts.card().title());
    assertEquals(StudyTexts.get("Study.live.oneMove", "Black", 6L), alerts.card().detail());
    assertEquals(1, desk.calls);
    StudyEdt.run(alerts.card()::leave);
    arrive(alerts, 4);
    assertFalse(alerts.card().isVisible(), "34 is too soon after 30");
    assertEquals(1, desk.calls);
  }

  @Test
  void aMistakeIsShownWithTheBetterMove() throws Exception {
    play(36);
    LiveAlerts alerts = StudyEdt.get(() -> new LiveAlerts(desk, guessing::incrementAndGet));
    arrive(alerts, 0);
    arrive(alerts, 9);
    StudyEdt.until(() -> alerts.card().isVisible());
    assertEquals(StudyTexts.get("Study.live.turned", "Black", 6L), alerts.card().detail());
    StudyEdt.run(() -> alerts.card().agree().doClick());
    assertSame(last.previous().orElseThrow(), desk.game.current, "the choice the player had");
    assertNotNull(desk.game.marks);
    assertEquals(0, guessing.get());
    StudyEdt.run(
        () -> {
          desk.game.current = last;
          alerts.look();
        });
    assertNull(desk.game.marks, "only on that position");
  }

  @Test
  void aGameThatIsNotLiveIsLeftAlone() throws Exception {
    desk.live = false;
    LiveAlerts alerts = StudyEdt.get(() -> new LiveAlerts(desk, guessing::incrementAndGet));
    StudyEdt.run(
        () -> {
          play(30);
          alerts.look();
        });
    assertEquals(0, asked.get());
    assertTrue(!alerts.card().isVisible());
  }
}
