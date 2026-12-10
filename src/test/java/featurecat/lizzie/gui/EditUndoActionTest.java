package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EditUndoActionTest {
  private static final class FakeHost implements EditUndoAction.Host {
    final List<String> calls = new ArrayList<>();
    boolean blocked;
    int undoLeft;
    int redoLeft;

    @Override
    public boolean editingBlocked() {
      return blocked;
    }

    @Override
    public boolean step(boolean back) {
      calls.add(back ? "undo" : "redo");
      if (back && undoLeft > 0) {
        undoLeft--;
        redoLeft++;
        return true;
      }
      if (!back && redoLeft > 0) {
        redoLeft--;
        undoLeft++;
        return true;
      }
      return false;
    }

    @Override
    public void showNothingLeft(boolean back) {
      calls.add(back ? "nothing to undo" : "nothing to redo");
    }

    @Override
    public void refresh() {
      calls.add("refresh");
    }
  }

  @Test
  void eachPressStepsBackUntilNothingIsLeft() {
    FakeHost host = new FakeHost();
    host.undoLeft = 2;
    EditUndoAction action = new EditUndoAction(host);

    assertTrue(action.run(true));
    assertTrue(action.run(true));
    assertFalse(action.run(true));

    assertEquals(
        List.of("undo", "refresh", "undo", "refresh", "undo", "nothing to undo"), host.calls);
  }

  @Test
  void redoComesForwardAgain() {
    FakeHost host = new FakeHost();
    host.redoLeft = 1;
    EditUndoAction action = new EditUndoAction(host);

    assertTrue(action.run(false));
    assertFalse(action.run(false));

    assertEquals(List.of("redo", "refresh", "redo", "nothing to redo"), host.calls);
  }

  @Test
  void aBlockedGameIsNotTouched() {
    FakeHost host = new FakeHost();
    host.undoLeft = 1;
    host.blocked = true;

    assertFalse(new EditUndoAction(host).run(true));

    assertTrue(host.calls.isEmpty());
  }
}
