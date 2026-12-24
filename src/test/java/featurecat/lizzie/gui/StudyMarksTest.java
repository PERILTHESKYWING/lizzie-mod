package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyMarksTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(GameMovesTest.move(9, 9, true, 1));
  private final BoardHistoryNode second = first.add(GameMovesTest.move(3, 3, false, 2));

  @Test
  void goingFromOneMoveOfAListToTheNextShowsItsPosition() throws Exception {
    desk.game.root = root;
    desk.game.current = second;
    List<String> drawn = new ArrayList<>();
    StudyEdt.run(
        () -> {
          StudyMarks marks = new StudyMarks(desk, this);
          marks.show(root, "K10", "Q16", () -> drawn.add("root"));
          assertSame(root, desk.game.redrawn);
          marks.show(first, "D16", "Q4", () -> drawn.add("first"));
          assertSame(first, desk.game.redrawn, "the window shows the second move's position");
          assertEquals(List.of("root", "first"), drawn, "with what belongs to it");
          assertNotNull(desk.game.marks);
          desk.game.current = second;
          marks.update();
          assertNull(desk.game.marks);
          assertSame(second, desk.game.redrawn);
          marks.show(root, "K10", "Q16", () -> drawn.add("root"));
          assertEquals(3, drawn.size());
        });
  }
}
