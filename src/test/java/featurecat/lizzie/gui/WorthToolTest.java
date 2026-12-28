package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.GameMovesTest;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorthToolTest {
  private static final int Q4 = 15 * 19 + 15;

  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(GameMovesTest.move(3, 3, true, 1));
  private final FakeStudyDesk desk = new FakeStudyDesk(() -> new FakeEngine(this::answer));
  private WorthTool tool;
  private volatile boolean boardFull;

  /** Q4 is worth 4 points in gote; leaving D16 unanswered costs 6. */
  private JSONObject answer(JSONObject query) {
    String played = FakeEngine.played(query, query.getJSONArray("moves").length() > 0 ? 1 : 0);
    String only = FakeEngine.only(query);
    if (boardFull) return FakeEngine.answer(i -> 0);
    if (only.startsWith("A") || only.startsWith("G") || only.startsWith("H")) {
      return only.equals("A19") && played.isEmpty()
          ? FakeEngine.answer(i -> 0, FakeEngine.move("D17", 50, 3))
          : FakeEngine.answer(i -> 0, FakeEngine.move("Q3", 50, 3));
    }
    if (!only.isEmpty()) return FakeEngine.answer(i -> 0, FakeEngine.move("Q4", 50, -3));
    return FakeEngine.answer(
        i -> Math.abs(i % 19 - 15) + Math.abs(i / 19 - 15) <= 1 && !played.isEmpty() ? -0.6 : 0,
        FakeEngine.move("Q4", 50, 3),
        FakeEngine.move("C3", 40, 2.8));
  }

  private static <T> T edt(Callable<T> task) throws Exception {
    FutureTask<T> run = new FutureTask<>(task);
    SwingUtilities.invokeLater(run);
    return run.get();
  }

  private static void until(Callable<Boolean> done) throws Exception {
    long end = System.nanoTime() + 10_000_000_000L;
    while (!edt(done)) {
      assertTrue(System.nanoTime() < end, "nothing happened");
      Thread.sleep(5);
    }
  }

  @BeforeEach
  void open() throws Exception {
    desk.game.root = root;
    desk.game.current = root;
    tool = edt(() -> new WorthTool(desk));
    edt(
        () -> {
          tool.opened();
          return null;
        });
  }

  @AfterEach
  void stop() throws Exception {
    edt(
        () -> {
          tool.closed();
          return null;
        });
    desk.engine.close();
  }

  @Test
  void aClickInTheRightAreaIsRightAndShowsEverySize() throws Exception {
    assertTrue(desk.suggestionsHidden, "the engine's moves would give it away");
    assertTrue(tool.rows().isEmpty());
    assertTrue(edt(() -> tool.boardClicked(15, 16)));
    edt(
        () -> {
          tool.ask();
          return null;
        });
    until(() -> !tool.rows().isEmpty());
    assertEquals(StudyTexts.get("Study.right"), edt(tool::word));
    assertEquals("Q4  " + StudyTexts.get("Study.gote"), tool.rows().get(0).word());
    assertTrue(tool.rows().get(0).isOpen());
    assertFalse(desk.drawing.isEmpty());
    assertFalse(edt(() -> tool.boardClicked(3, 3)), "the answer is given");
  }

  @Test
  void aClickElsewhereNamesTheBiggerMove() throws Exception {
    edt(
        () -> {
          tool.boardClicked(3, 9);
          tool.ask();
          return null;
        });
    until(() -> !tool.rows().isEmpty());
    assertEquals(StudyTexts.get("Study.worth.bigger", "Q4"), edt(tool::word));
  }

  @Test
  void aPointThatCannotBePlayedIsNoAnswer() throws Exception {
    desk.game.current =
        root.add(GameMovesTest.move(15, 14, true, 1)) // Q5
            .add(GameMovesTest.move(9, 9, false, 2))
            .add(GameMovesTest.move(14, 15, true, 3)) // P4
            .add(GameMovesTest.move(9, 10, false, 4))
            .add(GameMovesTest.move(16, 15, true, 5)) // R4
            .add(GameMovesTest.move(9, 11, false, 6))
            .add(GameMovesTest.move(15, 16, true, 7)); // Q3
    StudyEdt.run(tool::boardChanged);
    StudyEdt.run(() -> assertTrue(tool.boardClicked(15, 15), "inside Black's ponnuki"));
    StudyEdt.run(() -> assertTrue(tool.boardClicked(15, 14), "on a stone"));
    StudyEdt.run(() -> assertTrue(desk.drawing.isEmpty()));
    StudyEdt.run(() -> assertTrue(tool.boardClicked(3, 3)));
    StudyEdt.run(() -> assertFalse(desk.drawing.isEmpty()));
  }

  @Test
  void theQuestionTurnsWithTheTurn() throws Exception {
    assertEquals(StudyTexts.get("Study.worth.askBlack"), edt(tool::line));
    root.getData().blackToPlay = false; // "change turn" in the main window
    StudyEdt.run(tool::boardChanged);
    assertEquals(StudyTexts.get("Study.worth.askWhite"), edt(tool::line));
  }

  @Test
  void anotherPositionIsANewQuestion() throws Exception {
    edt(
        () -> {
          tool.answer(Q4, null);
          tool.ask();
          return null;
        });
    until(() -> !tool.rows().isEmpty());
    desk.game.current = first;
    edt(
        () -> {
          tool.boardChanged();
          return null;
        });
    assertTrue(tool.rows().isEmpty());
    assertTrue(desk.drawing.isEmpty());
    assertEquals(StudyTexts.get("Study.worth.askWhite"), edt(tool::line));
  }

  @Test
  void leavingAForcingMoveCostsPoints() throws Exception {
    desk.game.current = first;
    edt(
        () -> {
          tool.boardChanged();
          tool.showPage(WorthTool.Page.TENUKI);
          return null;
        });
    assertEquals(StudyTexts.get("Study.tenuki.askWhite", "D16"), edt(tool::line));
    edt(
        () -> {
          tool.answer(-1, true);
          tool.ask();
          return null;
        });
    until(() -> !tool.word().isEmpty());
    assertEquals(StudyTexts.get("Study.tenuki.no"), edt(tool::word));
    assertEquals(StudyTexts.get("Study.tenuki.no.why", "6", "D17", "Q4"), edt(tool::line));
    assertFalse(desk.drawing.isEmpty());
  }

  @Test
  void onAFullBoardItSaysThatNothingIsLeft() throws Exception {
    boardFull = true;
    desk.game.current = first;
    edt(
        () -> {
          tool.boardChanged();
          tool.showPage(WorthTool.Page.TENUKI);
          tool.answer(-1, true);
          tool.ask();
          return null;
        });
    until(() -> tool.line().equals(StudyTexts.get("Study.worth.nothing")));
  }

  @Test
  void beforeTheFirstMoveThereIsNothingToLeave() throws Exception {
    edt(
        () -> {
          tool.showPage(WorthTool.Page.TENUKI);
          return null;
        });
    assertEquals(StudyTexts.get("Study.tenuki.noMove"), edt(tool::line));
  }

  @Test
  void closingGivesTheEnginesMovesBack() throws Exception {
    edt(
        () -> {
          tool.closed();
          return null;
        });
    assertFalse(desk.suggestionsHidden);
  }
}
