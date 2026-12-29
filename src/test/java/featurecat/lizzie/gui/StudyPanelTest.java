package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class StudyPanelTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));

  {
    root.add(GameMovesTest.move(15, 3, true, 1));
    desk.game.root = root;
    desk.game.current = root;
  }

  @AfterEach
  void stop() {
    desk.engine.close();
    desk.myGames.close();
  }

  @Test
  void aGrillMeRoundGetsACleanBoardAndItsOwnHints() throws Exception {
    for (StudyTool tool :
        StudyEdt.get(() -> List.of(new WorthTool(desk), new AgesTool(desk), new GuessTool(desk)))) {
      StudyEdt.run(
          () -> {
            StudyPanel panel = new StudyPanel(desk);
            panel.open(tool);
            assertTrue(desk.suggestionsHidden, tool.title());
            desk.drawing.ring(5, StudyUi.MARK, 0).play(desk.boardArea());
            desk.taken = true;
            panel.look();
            assertTrue(desk.drawing.isEmpty(), tool.title() + " left its drawing on the board");
            assertFalse(desk.suggestionsHidden, tool.title() + " hides what the round may show");
            desk.taken = false;
            panel.look();
            assertTrue(desk.suggestionsHidden, tool.title() + " asks again");
            panel.close();
            assertFalse(desk.suggestionsHidden);
          });
    }
    assertEquals(root, desk.game.current);
  }
}
