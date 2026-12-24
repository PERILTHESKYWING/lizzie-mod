package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.run;
import static featurecat.lizzie.gui.StudyEdt.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.HumanView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AgesToolTest {
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final FakeStudyDesk desk = new FakeStudyDesk(() -> new FakeEngine(this::answer));
  private AgesTool tool;

  /** Holds back what 2023 plays until it is open. */
  private volatile CountDownLatch late = new CountDownLatch(0);

  /** Old masters play R14, from 1990 on it is Q3, as KataGo does; later moves go along a line. */
  private JSONObject answer(JSONObject query) {
    String profile = FakeEngine.profile(query);
    if (profile.isEmpty()) {
      return FakeEngine.answer(
          i -> 0, FakeEngine.move("Q3", 80, 4), FakeEngine.move("R14", 30, 1.8));
    }
    if (profile.equals("proyear_2023")) await(late);
    int moves = query.getJSONArray("moves").length();
    if (moves > 0) return FakeEngine.human("ABCDEFGHJKLMNOPQRST".charAt(moves) + "10", 0.7);
    return profile.compareTo("proyear_1990") < 0
        ? FakeEngine.human("R14", 0.6, "C3", 0.2)
        : FakeEngine.human("Q3", 0.5, "R14", 0.1);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Another position on the board, asked about at once. */
  private void step() {
    desk.game.current =
        desk.game.current.add(featurecat.lizzie.study.GameMovesTest.move(3, 3, true, 1));
    tool.boardChanged();
    tool.ask();
  }

  @BeforeEach
  void open() throws Exception {
    desk.game.root = root;
    desk.game.current = root;
    run(
        () -> {
          tool = new AgesTool(desk);
          tool.opened();
          tool.ask();
        });
    until(() -> tool.rows().values().stream().allMatch(r -> r.detail().contains("KataGo")));
  }

  @AfterEach
  void stop() throws Exception {
    run(tool::closed);
    desk.engine.close();
  }

  private StudyMoveRow row(int index) {
    return tool.rows().get(AgesTool.ERAS.get(index));
  }

  @Test
  void everyEraShowsItsMoveAndWhatKataGoThinksOfIt() throws Exception {
    run(
        () -> {
          assertTrue(desk.suggestionsHidden);
          assertEquals("R14", row(0).word());
          assertEquals("Q3", row(4).word());
          assertTrue(row(0).detail().contains("2.2"), row(0).detail());
          assertTrue(row(4).detail().endsWith(StudyTexts.get("Study.ages.best")));
          assertEquals(2, desk.drawing.count(), "one tag for each different move");
        });
  }

  @Test
  void aPlayerPlaysOnAndTheLineCanBeKept() throws Exception {
    run(
        () -> {
          tool.choose(AgesTool.ERAS.get(0));
          assertTrue(row(0).isOpen());
          assertEquals(2, desk.drawing.count(), "its two moves with their share");
          tool.playOn();
        });
    until(() -> !tool.isPlaying());
    run(
        () -> {
          assertEquals(AgesTool.PLAY_ON, tool.line().size());
          assertEquals(AgesTool.PLAY_ON, desk.drawing.count());
          assertTrue(tool.keepButton().isVisible());
          tool.keepButton().doClick(0);
          assertEquals(tool.line(), desk.game.played);
        });
  }

  @Test
  void aPlayerChosenEarlyLeavesTheOthersTheirAnswer() throws Exception {
    late = new CountDownLatch(1);
    run(this::step);
    until(() -> row(0).word() != null);
    run(() -> tool.choose(AgesTool.ERAS.get(0)));
    late.countDown();
    until(() -> row(4).word() != null);
    until(() -> !row(0).detail().equals(StudyTexts.get("Study.ages.1850")));
    run(() -> assertTrue(row(0).isOpen()));
  }

  @Test
  void theBoardMovingOnDoesNotSpoilPlayingOn() throws Exception {
    run(
        () -> {
          tool.choose(AgesTool.ERAS.get(0));
          tool.playOn();
          assertFalse(tool.playOnButton().isEnabled());
          step();
        });
    until(() -> row(0).word() != null);
    run(
        () -> {
          tool.choose(AgesTool.ERAS.get(0));
          assertTrue(tool.playOnButton().isEnabled());
          tool.playOnButton().doClick(0);
          assertTrue(tool.isPlaying());
          tool.choose(AgesTool.ERAS.get(0));
          tool.choose(AgesTool.ERAS.get(0));
          assertTrue(tool.playOnButton().isEnabled(), "another click on the row stops it");
        });
  }

  @Test
  void aNewPositionStartsAnew() throws Exception {
    run(
        () -> {
          tool.choose(AgesTool.ERAS.get(0));
          desk.game.current = root.add(featurecat.lizzie.study.GameMovesTest.move(3, 3, true, 1));
          tool.boardChanged();
          assertTrue(desk.drawing.isEmpty());
          assertFalse(row(0).isWritten());
          tool.closed();
          assertFalse(desk.suggestionsHidden);
        });
  }

  @Test
  void movesAreMarkedWithWhoeverPlaysThem() {
    List<AgesTool.Player> players = AgesTool.ERAS;
    Map<AgesTool.Player, HumanView> views = new HashMap<>();
    String[] moves = {"A1", "B2", "A1", "C3", "C3"};
    for (int i = 0; i < 5; i++) views.put(players.get(i), new HumanView(Map.of(moves[i], 0.5)));
    assertEquals(Map.of("A1", "1850", "B2", "1935", "C3", "2015"), AgesTool.tags(players, views));
    for (AgesTool.Player player : players) views.put(player, new HumanView(Map.of("D6", 0.8)));
    assertEquals(Map.of("D6", StudyTexts.get("Study.ages.all")), AgesTool.tags(players, views));
  }

  @Test
  void aLongTitleFitsBesideTheCross() {
    StudyText title = StudyText.title("What would they play right here?").within(262);
    title.setSize(262, 40);
    assertEquals(1, StudyUi.wrap(title.metrics(), title.text(), 262).size());
    assertTrue(title.metrics().stringWidth(title.text()) <= 262);
  }
}
