package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import javax.swing.JTextPane;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommentDraftTest {
  private final JTextPane editor = new JTextPane();
  private final CommentDraft draft = new CommentDraft(editor);
  private BoardHistoryNode first;
  private BoardHistoryNode second;

  @BeforeEach
  void twoPositions() {
    first = new BoardHistoryNode(BoardData.empty(Board.boardWidth, Board.boardHeight));
    second = new BoardHistoryNode(BoardData.empty(Board.boardWidth, Board.boardHeight));
    first.getData().comment = "one";
    second.getData().comment = "two";
  }

  private void type(String text) throws Exception {
    editor.getDocument().insertString(editor.getDocument().getLength(), text, null);
  }

  @Test
  void whatIsWrittenStaysWithThePositionItWasWrittenFor() throws Exception {
    draft.open(first);
    assertEquals("one", first.getData().comment);
    type("more");
    assertEquals("one\nmore", first.getData().comment, "a save while writing has it");
    type("!");
    draft.close();
    assertEquals("one\nmore!", first.getData().comment);
    assertEquals("two", second.getData().comment);
  }

  @Test
  void anotherPositionOpensWithoutTouchingTheLastOne() throws Exception {
    draft.open(first);
    draft.close();
    draft.open(second);
    type("x");
    draft.close();
    type("nobody's");
    assertEquals("one", first.getData().comment);
    assertEquals("two\nx", second.getData().comment);
  }
}
