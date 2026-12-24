package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.proverbs.Proverb;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProverbToolTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(GameMovesTest.move(9, 9, true, 1));

  {
    desk.game.root = root;
    desk.game.current = root;
  }

  /** Black opens in the middle; the corner was better, and White would take it next. */
  private void analyse() {
    GameMovesTest.analyse(root, 500, 60, 3, GameMovesTest.candidate("Q16", 0, 300, 60, 3));
    GameMovesTest.analyse(first, 500, 55, 2, GameMovesTest.candidate("Q16", 0, 300, 55, 2));
    first.getData().bestMoves.get(0).variation = List.of("Q16", "D4");
  }

  private ProverbTool open() throws Exception {
    ProverbTool tool = StudyEdt.get(() -> new ProverbTool(desk));
    StudyEdt.run(tool::opened);
    return tool;
  }

  @Test
  void aMistakeIsHeldAgainstItsProverbAndShownOnTheBoard() throws Exception {
    analyse();
    ProverbTool tool = open();
    StudyEdt.run(
        () -> {
          assertEquals(1, tool.found().size());
          assertEquals(Proverb.CORNERS_FIRST, tool.found().get(0).proverb());
          assertFalse(tool.notice().isShown());
          desk.game.current = first;
          tool.open(0, 0);
          assertSame(root, desk.game.current);
          assertTrue(desk.suggestionsHidden);
          assertEquals(3, desk.drawing.count(), "the mistake with its ring, and the answer");
          tool.closed();
          assertFalse(desk.suggestionsHidden);
          assertNull(desk.game.marks);
        });
    assertEquals(
        List.of(new ProverbBook.Count(Proverb.CORNERS_FIRST, 1)), desk.proverbs().counts());
  }

  @Test
  void theSecondPageCountsTheGames() throws Exception {
    analyse();
    desk.proverbs().note("another", java.util.Set.of(Proverb.CORNERS_FIRST, Proverb.WAIST));
    ProverbTool tool = open();
    StudyEdt.run(
        () -> {
          tool.showAll(true);
          assertEquals(4, tool.list().getComponentCount());
          String games = StudyTexts.get("Study.proverbs.games", 2);
          assertEquals(StudyTexts.get("Study.proverbs.over", games), tool.notice().text());
          assertEquals(games, ((StudyText) tool.list().getComponent(1)).text());
          assertEquals(
              StudyTexts.get("Study.proverbs.game.one"),
              ((StudyText) tool.list().getComponent(3)).text());
        });
  }

  @Test
  void aGameWithoutAnalysisOffersIt() throws Exception {
    ProverbTool tool = open();
    StudyEdt.run(
        () -> {
          assertEquals(StudyTexts.get("Study.noAnalysis"), tool.notice().text());
          tool.notice().button().doClick();
          assertEquals(1, desk.game.analyses);
          tool.closed();
        });
    assertEquals(0, desk.proverbs().games(), "nothing is known about it yet");
  }

  @Test
  void everyProverbHasItsWords() {
    for (Proverb proverb : Proverb.values()) {
      assertFalse(ProverbTool.words(proverb).startsWith("Study."), proverb.name());
    }
  }
}
