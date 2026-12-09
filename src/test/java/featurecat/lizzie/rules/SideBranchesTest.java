package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SideBranchesTest {
  private static BoardHistoryNode node() {
    return new BoardHistoryNode(BoardData.empty(3, 3));
  }

  private static BoardHistoryNode dummy() {
    BoardData data = BoardData.empty(3, 3);
    data.dummy = true;
    return new BoardHistoryNode(data);
  }

  private static BoardHistoryNode branch(BoardHistoryNode parent) {
    BoardHistoryNode child = node();
    child.reparentAsLastVariationOf(parent);
    return child;
  }

  @Test
  void aGameWithoutForksHasNothingToDelete() {
    BoardHistoryNode root = node();
    BoardHistoryNode last = root.add(node()).add(node());

    assertTrue(SideBranches.count(root).isEmpty());
    assertEquals(0, SideBranches.removeAll(root));
    assertSame(last, root.next().get().next().get());
  }

  @Test
  void countsNestedBranchesAndTheirMoves() {
    BoardHistoryNode root = node();
    BoardHistoryNode m1 = root.add(node());
    m1.add(node());
    // Two branches leave the main line after move 1; the first has a fork of its own.
    BoardHistoryNode a1 = branch(m1);
    BoardHistoryNode a2 = a1.add(node());
    branch(a1);
    a2.add(node());
    branch(m1);

    SideBranches.Count count = SideBranches.count(root);

    assertEquals(3, count.branches());
    assertEquals(5, count.moves());
  }

  @Test
  void removesEveryBranchAndKeepsTheMainLineIntact() {
    BoardHistoryNode root = node();
    BoardHistoryNode m1 = root.add(node());
    BoardHistoryNode m2 = m1.add(node());
    BoardHistoryNode m3 = m2.add(node());
    branch(root);
    branch(m1).add(node());
    branch(m2);
    branch(m2);

    assertEquals(4, SideBranches.removeAll(root));

    assertEquals(List.of(m1), root.getVariations());
    assertEquals(List.of(m2), m1.getVariations());
    assertEquals(List.of(m3), m2.getVariations());
    assertTrue(m3.getVariations().isEmpty());
    assertTrue(SideBranches.count(root).isEmpty());
  }

  @Test
  void aPlaceholderThatHeldTheLineOpenGoesWithItsBranches() {
    BoardHistoryNode root = node();
    BoardHistoryNode last = root.add(node());
    BoardHistoryNode placeholder = dummy();
    placeholder.reparentAsFirstVariationOf(last);
    branch(last).add(node());

    SideBranches.Count count = SideBranches.count(root);
    assertEquals(1, count.branches());
    assertEquals(2, count.moves());

    SideBranches.removeAll(root);

    assertTrue(last.getVariations().isEmpty());
  }

  @Test
  void theMainLineAncestorIsWhereTheBranchLeaves() {
    BoardHistoryNode root = node();
    BoardHistoryNode m1 = root.add(node());
    BoardHistoryNode m2 = m1.add(node());
    BoardHistoryNode a1 = branch(m1);
    BoardHistoryNode a2 = a1.add(node());
    // A branch of the branch still returns to move 1.
    BoardHistoryNode b1 = branch(a1);

    assertSame(m2, SideBranches.mainLineAncestor(m2));
    assertSame(root, SideBranches.mainLineAncestor(root));
    assertSame(m1, SideBranches.mainLineAncestor(a1));
    assertSame(m1, SideBranches.mainLineAncestor(a2));
    assertSame(m1, SideBranches.mainLineAncestor(b1));
  }

  @Test
  void aBranchBesideAnEndPlaceholderReturnsToTheLastMainLineMove() {
    BoardHistoryNode root = node();
    BoardHistoryNode last = root.add(node());
    dummy().reparentAsFirstVariationOf(last);
    BoardHistoryNode tryMove = branch(last);

    assertSame(last, SideBranches.mainLineAncestor(tryMove));
  }
}
