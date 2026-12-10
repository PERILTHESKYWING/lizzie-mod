package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class EditUndoHistoryTest {
  private static EditUndoHistory.State game(String sgf) {
    return new EditUndoHistory.State(sgf, List.of());
  }

  @Test
  void undoStepsBackThroughEveryEditAndRedoComesForwardAgain() {
    EditUndoHistory history = new EditUndoHistory();
    history.beforeEdit(game("A"));
    history.beforeEdit(game("B"));
    history.beforeEdit(game("C"));

    assertEquals("C", history.undo(() -> game("D")).orElseThrow().sgf());
    assertEquals("B", history.undo(() -> game("C")).orElseThrow().sgf());
    assertEquals("A", history.undo(() -> game("B")).orElseThrow().sgf());
    assertFalse(history.canUndo());
    assertTrue(history.undo(() -> game("A")).isEmpty(), "nothing is left to undo");

    assertEquals("B", history.redo(() -> game("A")).orElseThrow().sgf());
    assertEquals("C", history.redo(() -> game("B")).orElseThrow().sgf());
    assertEquals("D", history.redo(() -> game("C")).orElseThrow().sgf());
    assertFalse(history.canRedo());
    assertTrue(history.canUndo());
  }

  @Test
  void aNewEditAfterUndoDropsWhatCouldBeRedone() {
    EditUndoHistory history = new EditUndoHistory();
    history.beforeEdit(game("A"));
    history.undo(() -> game("B"));
    assertTrue(history.canRedo());

    history.beforeEdit(game("A"));

    assertFalse(history.canRedo());
    assertEquals(1, history.undoSteps());
  }

  @Test
  void theOldestStepsGoFirstPastTheLimit() {
    EditUndoHistory history = new EditUndoHistory();
    for (int i = 0; i < EditUndoHistory.MAX_STEPS + 5; i++) history.beforeEdit(game("s" + i));

    assertEquals(EditUndoHistory.MAX_STEPS, history.undoSteps());
    assertEquals(
        "s" + (EditUndoHistory.MAX_STEPS + 4), history.undo(() -> game("now")).orElseThrow().sgf());
  }

  @Test
  void hugeGamesKeepAtLeastTheLastStep() {
    EditUndoHistory history = new EditUndoHistory();
    String huge = "x".repeat((int) (EditUndoHistory.MAX_CHARS / 2 + 1));
    history.beforeEdit(game(huge));
    history.beforeEdit(game(huge));
    history.beforeEdit(game(huge));

    assertEquals(1, history.undoSteps());
    assertTrue(history.canUndo());
  }

  @Test
  void aCopyDoesNotFollowLaterEdits() {
    EditUndoHistory history = new EditUndoHistory();
    history.beforeEdit(game("A"));
    EditUndoHistory copy = history.copy();
    history.beforeEdit(game("B"));

    assertEquals(1, copy.undoSteps());
    assertEquals(2, history.undoSteps());
  }
}
