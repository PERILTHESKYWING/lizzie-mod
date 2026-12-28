package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.GameMovesTest;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuessToolTest {
  @TempDir Path folder;
  private final FakeStudyDesk desk = new FakeStudyDesk(() -> new FakeEngine(this::slowly));
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));

  @BeforeEach
  void practice() {
    desk.practice = new FakePracticeDesk(folder, () -> new FakeEngine(GuessToolTest::answer));
    desk.game.root = root;
    desk.game.current = root;
  }

  @AfterEach
  void stop() {
    desk.practice.close();
    desk.engine.close();
    desk.myGames.close();
  }

  /** Holds KataGo's answers back until it is counted down. */
  private volatile CountDownLatch slow = new CountDownLatch(0);

  private volatile boolean broken;

  private JSONObject slowly(JSONObject query) {
    try {
      slow.await();
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
    if (broken) throw new IllegalStateException("no KataGo here");
    return answer(query);
  }

  /** The best move is worth 5 points, Q16 is 0.2 worse, and everything else 4 points worse. */
  private static JSONObject answer(JSONObject query) {
    String only = FakeEngine.only(query);
    double lead = only.isEmpty() || only.equals("D4") ? 5 : only.equals("Q16") ? 4.8 : 1;
    String move = only.isEmpty() ? "D4" : only;
    return FakeEngine.lead(lead)
        .put("moveInfos", new JSONArray().put(FakeEngine.move(move, 100, lead)));
  }

  private GuessTool open() throws Exception {
    GuessTool tool = StudyEdt.get(() -> new GuessTool(desk));
    StudyEdt.run(tool::opened);
    return tool;
  }

  @Test
  void theMoveOfTheGameComesWithTheClickAndThenTheNextQuestion() throws Exception {
    BoardHistoryNode first = root.add(GameMovesTest.move(3, 15, true, 1)); // D4
    BoardHistoryNode second = first.add(GameMovesTest.move(9, 9, false, 2)); // K10
    GuessTool tool = open();
    assertTrue(desk.suggestionsHidden);
    assertEquals(StudyTexts.get("Study.live.ask", "Black"), tool.asked());
    StudyEdt.run(() -> assertTrue(tool.boardClicked(15, 3)));
    assertEquals(first, desk.game.current, "the board shows the move");
    assertEquals(first, desk.game.redrawn);
    assertEquals(StudyTexts.get("Study.live.ask", "White"), tool.asked());
    StudyEdt.until(() -> tool.detail().equals(StudyTexts.get("Study.guess.asGood", "Q16")));
    assertEquals(StudyTexts.get("Study.guess.played", "D4"), tool.word());
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    assertEquals(StudyTexts.get("Study.live.same", "K10"), tool.word());
    assertEquals(second, desk.game.current);
    StudyEdt.until(() -> !tool.detail().isEmpty());
    assertEquals(
        StudyTexts.get("Study.live.costs", "4.0", "D4"), tool.detail(), "not praised for it");
    assertEquals(StudyTexts.get("Study.live.end"), tool.asked());
    StudyEdt.run(() -> assertFalse(tool.boardClicked(5, 5), "the board is the player's again"));
    StudyEdt.until(() -> desk.practice.answers().of("guess").size() == 2);
    List<AnswerLog.Answer> kept = desk.practice.answers().of("guess");
    assertEquals("Q16", kept.get(0).answer());
    assertEquals("D4", kept.get(0).right());
    assertTrue(kept.get(0).ok());
    assertEquals(0.2, kept.get(0).off(), 1e-9);
    StudyEdt.run(tool::closed);
    assertFalse(desk.suggestionsHidden);
  }

  @Test
  void aPointThatCannotBePlayedIsNoGuess() throws Exception {
    BoardHistoryNode corner =
        root.add(GameMovesTest.move(0, 1, true, 1)) // A18
            .add(GameMovesTest.move(9, 9, false, 2))
            .add(GameMovesTest.move(1, 0, true, 3)); // B19
    corner.add(GameMovesTest.move(3, 15, false, 4));
    desk.game.current = corner;
    GuessTool tool = open();
    StudyEdt.run(() -> assertTrue(tool.boardClicked(0, 0), "White has no liberty there"));
    assertEquals("", tool.word());
    assertEquals(corner, desk.game.current);
    StudyEdt.run(() -> assertTrue(tool.boardClicked(9, 9), "nor on a stone"));
    assertEquals(corner, desk.game.current);
  }

  @Test
  void aSecondGuessBeforeKataGoAnsweredKeepsTheFirst() throws Exception {
    root.add(GameMovesTest.move(3, 15, true, 1)).add(GameMovesTest.move(9, 9, false, 2));
    GuessTool tool = open();
    slow = new CountDownLatch(1);
    StudyEdt.run(() -> tool.boardClicked(15, 3));
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    slow.countDown();
    StudyEdt.until(() -> desk.practice.answers().of("guess").size() == 2);
    assertEquals(
        Set.of("Q16", "K10"),
        desk.practice.answers().of("guess").stream()
            .map(AnswerLog.Answer::answer)
            .collect(Collectors.toSet()));
    StudyEdt.run(
        () -> assertEquals(StudyTexts.get("Study.live.same", "K10"), tool.word(), "the newer one"));
  }

  @Test
  void aVerdictStaysOffAnotherGame() throws Exception {
    root.add(GameMovesTest.move(3, 15, true, 1));
    GuessTool tool = open();
    slow = new CountDownLatch(1);
    StudyEdt.run(() -> tool.boardClicked(15, 3));
    StudyEdt.run(
        () -> {
          desk.game.root = desk.game.current = new BoardHistoryNode(BoardData.empty(9, 9));
          tool.boardChanged();
        });
    slow.countDown();
    StudyEdt.until(() -> desk.practice.answers().of("guess").size() == 1);
    StudyEdt.run(() -> assertEquals("", tool.word()));
    StudyEdt.run(() -> assertTrue(desk.drawing.isEmpty()));
  }

  @Test
  void aFailureIsToldAndTheGuessCountsLater() throws Exception {
    root.add(GameMovesTest.move(3, 15, true, 1));
    broken = true;
    GuessTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(15, 3));
    StudyEdt.until(() -> tool.notice().isShown());
    assertTrue(tool.notice().text().contains("no KataGo here"), tool.notice().text());
    broken = false;
    StudyEdt.run(() -> tool.notice().button().doClick());
    StudyEdt.until(() -> tool.detail().equals(StudyTexts.get("Study.guess.asGood", "Q16")));
    assertFalse(tool.notice().isShown());
    assertEquals(1, desk.practice.answers().of("guess").size());
  }

  @Test
  void aPassInTheGameIsSteppedOver() throws Exception {
    BoardHistoryNode pass =
        root.add(
            new BoardHistoryNode(
                BoardData.pass(
                    root.getData().stones.clone(),
                    Stone.BLACK,
                    false,
                    new Zobrist(),
                    1,
                    new int[19 * 19],
                    0,
                    0,
                    50,
                    0)));
    pass.add(GameMovesTest.move(3, 15, false, 2));
    GuessTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(15, 3));
    assertEquals(pass, desk.game.current, "the board goes on");
    StudyEdt.run(tool::boardChanged);
    assertEquals(StudyTexts.get("Study.live.ask", "White"), tool.asked());
  }

  @Test
  void aLiveGuessWaitsForTheMove() throws Exception {
    desk.live = true;
    GuessTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    StudyEdt.run(() -> tool.boardClicked(9, 10)); // another thought
    assertEquals(StudyTexts.get("Study.live.yours", "K9"), tool.word());
    assertEquals(StudyTexts.get("Study.live.waiting", "Black"), tool.detail());
    StudyEdt.run(
        () -> {
          desk.game.current = root.add(GameMovesTest.move(3, 15, true, 1));
          tool.boardChanged();
        });
    assertEquals(StudyTexts.get("Study.live.ask", "White"), tool.asked());
    StudyEdt.until(
        () -> tool.detail().equals(StudyTexts.get("Study.guess.worse", "K9", "4.0", "D4")));
    assertEquals(StudyTexts.get("Study.guess.played", "D4"), tool.word());
  }

  @Test
  void aVariationOfALiveGameIsThePlayersOwn() throws Exception {
    desk.live = true;
    BoardHistoryNode tried = root.add(GameMovesTest.move(9, 9, true, 1));
    root.add(GameMovesTest.move(3, 15, true, 1)); // takes the place of all there was
    root.getVariations().add(tried);
    desk.game.current = tried;
    GuessTool tool = open();
    assertEquals(StudyTexts.get("Study.live.end"), tool.asked());
    StudyEdt.run(() -> assertFalse(tool.boardClicked(5, 5), "nobody will answer here"));
  }

  @Test
  void theRingOfAGoodGuessStaysOffALaterPosition() throws Exception {
    desk.live = true;
    GuessTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(15, 3));
    StudyEdt.run(
        () -> {
          BoardHistoryNode first = root.add(GameMovesTest.move(3, 15, true, 1));
          desk.game.current = first;
          tool.boardChanged();
          desk.game.current = first.add(GameMovesTest.move(9, 9, false, 2));
          tool.boardChanged();
        });
    StudyEdt.until(() -> tool.detail().equals(StudyTexts.get("Study.guess.asGood", "Q16")));
    StudyEdt.run(() -> assertTrue(desk.drawing.isEmpty()));
  }

  @Test
  void aMoveThatCameBeforeTheGuessAsksForTheNext() throws Exception {
    desk.live = true;
    GuessTool tool = open();
    StudyEdt.run(
        () -> {
          desk.game.current = root.add(GameMovesTest.move(3, 15, true, 1));
          tool.boardChanged();
        });
    assertEquals(StudyTexts.get("Study.live.ask", "White"), tool.asked());
    assertEquals("", tool.word());
    assertTrue(desk.practice.answers().of("guess").isEmpty());
  }
}
