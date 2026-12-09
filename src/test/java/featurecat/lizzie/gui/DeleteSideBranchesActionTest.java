package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.SideBranches;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeleteSideBranchesActionTest {
  private static final class FakeHost implements DeleteSideBranchesAction.Host {
    final List<String> calls = new ArrayList<>();
    final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(3, 3));
    boolean blocked;
    boolean confirms = true;
    boolean deletes = true;
    SideBranches.Count asked;

    FakeHost withBranch() {
      root.add(new BoardHistoryNode(BoardData.empty(3, 3)));
      new BoardHistoryNode(BoardData.empty(3, 3)).reparentAsLastVariationOf(root);
      return this;
    }

    @Override
    public boolean editingBlocked() {
      calls.add("blocked?");
      return blocked;
    }

    @Override
    public BoardHistoryNode gameRoot() {
      return root;
    }

    @Override
    public void showNothingToDelete() {
      calls.add("nothing");
    }

    @Override
    public boolean confirm(SideBranches.Count count) {
      calls.add("confirm");
      asked = count;
      return confirms;
    }

    @Override
    public boolean keepMainLine() {
      calls.add("delete");
      return deletes;
    }

    @Override
    public void refresh() {
      calls.add("refresh");
    }
  }

  @Test
  void asksWithTheCountThenDeletesAndRedraws() {
    FakeHost host = new FakeHost().withBranch();

    assertEquals(
        DeleteSideBranchesAction.Outcome.DELETED, new DeleteSideBranchesAction(host).run());

    assertEquals(List.of("blocked?", "confirm", "delete", "refresh"), host.calls);
    assertEquals(new SideBranches.Count(1, 1), host.asked);
  }

  @Test
  void aBlockedGameIsNotTouched() {
    FakeHost host = new FakeHost().withBranch();
    host.blocked = true;

    assertEquals(
        DeleteSideBranchesAction.Outcome.BLOCKED, new DeleteSideBranchesAction(host).run());

    assertEquals(List.of("blocked?"), host.calls);
  }

  @Test
  void aGameWithoutBranchesSaysSoWithoutAsking() {
    FakeHost host = new FakeHost();

    assertEquals(
        DeleteSideBranchesAction.Outcome.NOTHING_TO_DELETE,
        new DeleteSideBranchesAction(host).run());

    assertEquals(List.of("blocked?", "nothing"), host.calls);
  }

  @Test
  void cancelingTheQuestionKeepsTheBranches() {
    FakeHost host = new FakeHost().withBranch();
    host.confirms = false;

    assertEquals(
        DeleteSideBranchesAction.Outcome.CANCELED, new DeleteSideBranchesAction(host).run());

    assertEquals(List.of("blocked?", "confirm"), host.calls);
  }

  @Test
  void aBoardThatCannotLeaveTheBranchStillRedraws() {
    FakeHost host = new FakeHost().withBranch();
    host.deletes = false;

    assertEquals(
        DeleteSideBranchesAction.Outcome.NOT_DELETED, new DeleteSideBranchesAction(host).run());

    assertEquals(List.of("blocked?", "confirm", "delete", "refresh"), host.calls);
  }
}
