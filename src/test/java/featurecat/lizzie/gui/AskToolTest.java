package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.ask.AskAi;
import featurecat.lizzie.ask.WhyNot;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.GameMovesTest;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AskToolTest {
  private final FakeStudyDesk desk = new FakeStudyDesk(() -> new FakeEngine(AskToolTest::answer));
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));

  {
    desk.game.root = root;
    desk.game.current = root;
  }

  @AfterEach
  void stop() {
    desk.engine.close();
    desk.myGames.close();
  }

  /** D4 is best for Black; after anything else White answers at R4 and is 5 points better off. */
  private static JSONObject answer(JSONObject query) {
    JSONArray moves = query.getJSONArray("moves");
    if (moves.isEmpty()) {
      return FakeEngine.lead(1)
          .put("moveInfos", new JSONArray().put(FakeEngine.move("D4", 200, 1, "Q16")));
    }
    double lead = moves.getJSONArray(0).getString(1).equals("D4") ? -1 : 4;
    return FakeEngine.lead(lead)
        .put("moveInfos", new JSONArray().put(FakeEngine.move("R4", 200, lead, "C16")));
  }

  private AskTool open() throws Exception {
    AskTool tool = StudyEdt.get(() -> new AskTool(desk));
    StudyEdt.run(tool::opened);
    return tool;
  }

  @Test
  void aClickShowsTheAnswerToTheMoveAndTheBetterOne() throws Exception {
    AskTool tool = open();
    assertFalse(desk.suggestionsHidden, "the engine's moves help to choose what to ask about");
    StudyEdt.run(() -> assertTrue(tool.boardClicked(9, 9)));
    assertTrue(desk.suggestionsHidden, "but not beside the answer's stones");
    StudyEdt.until(() -> tool.word().equals(StudyTexts.get("Study.ask.loses", "K10", "5")));
    assertEquals(
        StudyTexts.get("Study.ask.answer", StudyTexts.get("Study.white"), "R4"), tool.line());
    StudyEdt.run(() -> tool.betterButton().doClick());
    assertEquals(StudyTexts.get("Study.ask.best", "D4"), tool.word(), "what is on the board");
    assertEquals("", tool.line());
    StudyEdt.run(() -> tool.boardClicked(3, 15));
    StudyEdt.until(() -> tool.word().equals(StudyTexts.get("Study.ask.best", "D4")));
    assertEquals("", tool.line());
  }

  @Test
  void aGroupIsNamedByItsPointOnThisBoard() {
    WhyNot.Fate middle = new WhyNot.Fate(false, false, Set.of(4 * 9 + 4));
    WhyNot.Reason reason =
        new WhyNot.Reason(
            "C3", true, "G7", 9, List.of("C3"), List.of("G7"), List.of(middle), List.of());
    assertEquals(
        StudyTexts.get("Study.ask.lives", StudyTexts.get("Study.white"), "E5"),
        AskTool.why(reason, 9, 9));
  }

  @Test
  void anotherPositionStartsAnew() throws Exception {
    AskTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    StudyEdt.until(() -> !tool.line().isEmpty());
    StudyEdt.run(
        () -> {
          desk.game.current = root.add(GameMovesTest.move(15, 3, true, 1));
          tool.boardChanged();
          assertEquals(StudyTexts.get("Study.ask.hint"), tool.word());
          assertTrue(desk.drawing.isEmpty());
          assertFalse(desk.suggestionsHidden);
        });
  }

  @Test
  void anotherTurnOrAnotherModeStartsAnewToo() throws Exception {
    AskTool tool = open();
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    StudyEdt.until(() -> !tool.line().isEmpty());
    StudyEdt.run(
        () -> {
          root.getData().blackToPlay = false; // "change turn"
          tool.boardChanged();
          assertEquals(StudyTexts.get("Study.ask.hint"), tool.word(), "it was Black's answer");
          assertTrue(desk.drawing.isEmpty());
          root.getData().blackToPlay = true;
          tool.boardChanged();
          tool.boardClicked(9, 9);
          assertTrue(desk.suggestionsHidden);
          desk.taken = true; // a Grill Me round begins at this position
          tool.boardChanged();
          assertFalse(desk.suggestionsHidden, "the round has hints of its own");
          assertFalse(tool.boardClicked(9, 9), "and takes the clicks");
          desk.taken = false;
          tool.boardChanged();
          assertTrue(tool.boardClicked(9, 9));
        });
  }

  @Test
  void aFailureGivesTheBoardBack() throws Exception {
    FakeStudyDesk broken =
        new FakeStudyDesk(
            () -> {
              throw new IOException("no engine here");
            });
    broken.game.root = root;
    broken.game.current = root;
    AskTool tool = StudyEdt.get(() -> new AskTool(broken));
    StudyEdt.run(tool::opened);
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    StudyEdt.until(() -> tool.notice().isShown());
    StudyEdt.run(
        () -> {
          assertFalse(broken.suggestionsHidden);
          assertTrue(broken.drawing.isEmpty(), "the stone that was tried");
        });
    broken.engine.close();
    broken.myGames.close();
  }

  @Test
  void tryAgainAsksTheSameAgain() throws Exception {
    boolean[] works = {false};
    FakeStudyDesk shaky =
        new FakeStudyDesk(
            () -> {
              if (!works[0]) throw new IOException("no engine here");
              return new FakeEngine(AskToolTest::answer);
            });
    shaky.game.root = root;
    shaky.game.current = root;
    shaky.model =
        new AskModels.Talk() {
          @Override
          public String reply(List<AskAi.Turn> talk) throws IOException {
            if (!works[0]) throw new IOException("no network");
            return "{\"say\": [{\"text\": \"Black takes D4.\", \"test\": 0}]}";
          }

          @Override
          public void stop() {}
        };
    AskTool tool = StudyEdt.get(() -> new AskTool(shaky));
    StudyEdt.run(tool::opened);
    StudyEdt.run(() -> tool.boardClicked(9, 9));
    StudyEdt.until(() -> tool.notice().isShown());
    works[0] = true;
    StudyEdt.run(() -> tool.notice().button().doClick());
    StudyEdt.until(() -> tool.word().equals(StudyTexts.get("Study.ask.loses", "K10", "5")));
    StudyEdt.run(() -> assertFalse(tool.notice().isShown()));

    works[0] = false;
    StudyEdt.until(tool::canTalk);
    StudyEdt.run(
        () -> {
          tool.field().setText("Where?");
          tool.send();
        });
    StudyEdt.until(() -> tool.notice().isShown());
    works[0] = true;
    StudyEdt.run(() -> tool.notice().button().doClick());
    StudyEdt.until(() -> tool.sentences().size() == 1);
    assertEquals("Where?", tool.word());
    shaky.engine.close();
    shaky.myGames.close();
  }

  @Test
  void aQuestionInWordsIsAnsweredWithSentencesThatPlayTheirLine() throws Exception {
    Deque<String> replies =
        new ArrayDeque<>(
            List.of(
                "{\"test\": [[\"K10\"]]}",
                "{\"say\": [{\"text\": \"White takes R4.\", \"test\": 1}]}"));
    desk.model =
        new AskModels.Talk() {
          @Override
          public String reply(List<AskAi.Turn> talk) {
            return replies.removeFirst();
          }

          @Override
          public void stop() {}
        };
    AskTool tool = open();
    StudyEdt.until(tool::canTalk);
    StudyEdt.run(
        () -> {
          tool.field().setText("Why not the middle?");
          tool.send();
        });
    StudyEdt.until(() -> tool.sentences().size() == 1);
    assertEquals("Why not the middle?", tool.word());
    assertEquals("White takes R4.", tool.sentences().get(0).text());
    StudyEdt.run(() -> assertFalse(desk.drawing.isEmpty(), "its line is on the board"));
  }

  @Test
  void theModelIsToldTheLanguageByItsEnglishName() {
    assertEquals("English", AskTool.language(Locale.ROOT));
    assertEquals("Korean", AskTool.language(Locale.KOREA));
    assertEquals("Simplified Chinese", AskTool.language(Locale.SIMPLIFIED_CHINESE));
    assertEquals("Traditional Chinese", AskTool.language(new Locale("zh", "HK")));
  }
}
