package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.MoveData;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Inserting a forgotten move keeps the analysis of the moves after it (on a real board). */
class InsertedMoveAnalysisTest {
  private static final int SIZE = 5;
  private static final String GAME = "(;SZ[5];B[aa];W[bb];B[cc];W[dd](;B[ad])(;B[da]))";

  @Test
  void insertedMoveKeepsLaterAnalysisAndMarksChangedPositionsStale() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit(GAME));
      Board board = Lizzie.board;
      List<BoardHistoryNode> before = mainLine(board);
      for (BoardHistoryNode node : before) analyse(node, 800, "E1", "E5");
      before.get(3).getData().comment = "nice shape";
      BoardHistoryNode side = before.get(4).getVariations().get(1);
      analyse(side, 700, "E1", "A1");
      BoardHistoryNode first = before.get(1);
      board.moveToAnyPosition(before.get(2)); // W[bb]

      Lizzie.frame.insertMove(new int[] {4, 4}, true); // B at E1, after W[bb]

      List<BoardHistoryNode> after = mainLine(board);
      assertEquals(7, after.size(), "root, 5 moves and the inserted one");
      assertSame(first, after.get(1), "moves before the insertion are not touched");
      BoardData replayed = after.get(2).getData();
      assertEquals(800, replayed.getPlayouts(), "the replayed W[bb] keeps its analysis");
      assertFalse(replayed.isChanged, "its position did not change, so it stays fresh");
      assertEquals(List.of("E1", "E5"), coordinates(replayed.bestMoves));

      BoardData inserted = after.get(3).getData();
      assertTrue(RulesLayerTestHarness.sameLastMove(inserted, 4, 4));
      assertEquals(0, inserted.getPlayouts(), "the inserted move still needs analysis");

      BoardData later = after.get(4).getData(); // B[cc], now with E1 on the board
      assertEquals(800, later.getPlayouts());
      assertTrue(later.isChanged, "its position changed: Re-analyse redoes it");
      assertEquals(List.of("E5"), coordinates(later.bestMoves), "no candidate on the new stone");
      assertEquals(List.of("E5"), later.bestMoves.get(0).variation, "line cut before E1");
      assertEquals(List.of("9"), later.bestMoves.get(0).pvVisits);
      assertEquals("nice shape", later.comment);
      assertTrue(after.get(6).getData().isChanged);
      assertEquals(800, after.get(6).getData().getPlayouts());

      BoardHistoryNode keptSide = after.get(5).getVariations().get(1);
      assertTrue(RulesLayerTestHarness.sameLastMove(keptSide.getData(), 3, 0));
      assertEquals(700, keptSide.getData().getPlayouts(), "side branches keep theirs too");
      assertEquals(List.of("A1"), coordinates(keptSide.getData().bestMoves));
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void positionWhoseOnlyCandidateIsTakenLosesItsAnalysis() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb];B[cc])"));
      Board board = Lizzie.board;
      List<BoardHistoryNode> before = mainLine(board);
      analyse(before.get(3), 600, "E1");
      board.moveToAnyPosition(before.get(1));

      Lizzie.frame.insertMove(new int[] {4, 4}, false);

      BoardData last = mainLine(board).get(4).getData();
      assertEquals(0, last.getPlayouts(), "nothing worth showing is left there");
      assertFalse(last.isChanged);
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void stoneOfTheSameColourDropsTheOtherPlayersCandidatesButKeepsTheComment() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb];B[cc])"));
      Board board = Lizzie.board;
      List<BoardHistoryNode> before = mainLine(board);
      for (BoardHistoryNode node : before) analyse(node, 800, "E1", "E5");
      before.get(2).getData().comment = "keep me";
      assertTrue(before.get(2).getData().blackToPlay);
      board.moveToAnyPosition(before.get(2)); // W[bb]

      Lizzie.frame.insertMove(new int[] {4, 4}, false); // W at E1, so white plays twice

      List<BoardHistoryNode> after = mainLine(board);
      BoardData replayed = after.get(2).getData();
      assertFalse(replayed.blackToPlay, "white plays next there now");
      assertEquals(0, replayed.getPlayouts(), "black's candidates would be shown for white");
      assertEquals("keep me", replayed.comment);
      BoardData last = after.get(4).getData(); // B[cc]
      assertEquals(800, last.getPlayouts());
      assertTrue(last.isChanged);
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void editedLineStaysTheMainLineWhenItsParentHasVariations() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa](;W[bb];B[cc])(;W[ae]))"));
      Board board = Lizzie.board;
      List<BoardHistoryNode> before = mainLine(board);
      for (BoardHistoryNode node : before) analyse(node, 800, "E1", "E5");
      board.moveToAnyPosition(before.get(2)); // W[bb]

      Lizzie.frame.insertMove(new int[] {4, 4}, true);

      List<BoardHistoryNode> after = mainLine(board);
      assertEquals(5, after.size(), "root, B[aa], W[bb], the inserted move and B[cc]");
      assertTrue(RulesLayerTestHarness.sameLastMove(after.get(2).getData(), 1, 1));
      assertTrue(RulesLayerTestHarness.sameLastMove(after.get(3).getData(), 4, 4));
      assertEquals(800, after.get(2).getData().getPlayouts());
      BoardHistoryNode variation = after.get(1).getVariations().get(1);
      assertTrue(RulesLayerTestHarness.sameLastMove(variation.getData(), 0, 4));
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void insertingAtTheStartKeepsTheAnalysisToo() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb];B[cc])"));
      Board board = Lizzie.board;
      List<BoardHistoryNode> before = mainLine(board);
      for (BoardHistoryNode node : before) analyse(node, 800, "E1", "E5");
      before.get(3).getData().comment = "c3";
      board.moveToAnyPosition(before.get(0));

      Lizzie.frame.insertMove(new int[] {4, 4}, false); // goes after the first move, as before

      List<BoardHistoryNode> after = mainLine(board);
      assertEquals(5, after.size());
      assertTrue(RulesLayerTestHarness.sameLastMove(after.get(2).getData(), 4, 4));
      assertEquals(800, after.get(1).getData().getPlayouts(), "B[aa] is the same position");
      assertFalse(after.get(1).getData().isChanged);
      assertEquals(0, after.get(2).getData().getPlayouts());
      assertEquals(800, after.get(3).getData().getPlayouts());
      assertTrue(after.get(3).getData().isChanged);
      assertEquals("c3", after.get(4).getData().comment);
      assertTrue(after.get(4).getData().isChanged);
      awaitMoveListRefresh(board);
    }
  }

  @Test
  void differentPrisonerCountsMakeTheCopiedAnalysisStale() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(SIZE)) {
      Lizzie.leelaz = null; // the harness engine cannot take the changed position
      assertTrue(SGFParser.loadFromStringforedit("(;SZ[5];B[aa];W[bb])"));
      BoardHistoryNode played = mainLine(Lizzie.board).get(2);
      analyse(played, 800, "E5");
      BoardHistoryNode old = new BoardHistoryNode(played.getData().clone());
      BoardData same = played.getData().clone();
      same.clearAnalysisPayloadState();
      BoardData captured = same.clone();
      captured.whiteCaptures = 1;

      assertTrue(InsertedMoveAnalysis.restore(old, new BoardHistoryNode(same)));
      assertFalse(same.isChanged, "same stones, same prisoners: fresh");
      assertTrue(InsertedMoveAnalysis.restore(old, new BoardHistoryNode(captured)));
      assertTrue(captured.isChanged, "an inserted stone was captured: one more prisoner");
    }
  }

  private static List<BoardHistoryNode> mainLine(Board board) {
    List<BoardHistoryNode> nodes = new ArrayList<>();
    BoardHistoryNode node = board.getHistory().getStart();
    nodes.add(node);
    while (node.next().isPresent()) {
      node = node.next().get();
      nodes.add(node);
    }
    return nodes;
  }

  private static void analyse(BoardHistoryNode node, int visits, String... candidates) {
    List<MoveData> moves = new ArrayList<>();
    for (int i = 0; i < candidates.length; i++) {
      MoveData move = new MoveData();
      move.coordinate = candidates[i];
      move.playouts = visits / (i + 2);
      move.winrate = 50.0 - i;
      move.order = i;
      move.variation = new ArrayList<>(List.of(candidates[i], "E1", "A5"));
      move.pvVisits = new ArrayList<>(List.of("9", "8", "7"));
      moves.add(move);
    }
    BoardData data = node.getData();
    data.setPlayouts(visits);
    data.winrate = 50.0;
    data.bestMoves = moves;
  }

  private static List<String> coordinates(List<MoveData> moves) {
    List<String> names = new ArrayList<>();
    for (MoveData move : moves) names.add(move.coordinate);
    return names;
  }

  /** The move-list refresh runs on its own thread; let it finish before the harness closes. */
  private static void awaitMoveListRefresh(Board board) throws InterruptedException {
    CountDownLatch done = new CountDownLatch(1);
    board.setMovelistAll(done::countDown);
    assertTrue(done.await(10, TimeUnit.SECONDS), "move-list refresh should finish");
  }
}
