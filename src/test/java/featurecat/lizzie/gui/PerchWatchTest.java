package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.gui.PerchWatch.Event;
import featurecat.lizzie.gui.PerchWatch.Facts;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PerchWatchTest {
  private static final int[] MOVE = {3, 3};

  @Test
  void aMoveThatCostsFifteenPointsIsABlunder() {
    // Black at 60 % plays; White is then at 85 %, so Black is at 15 %: a loss of 45.
    assertEquals(Event.BLUNDER, judge(position(true, 60, 100), move(false, 85, 100, 0, 0)));
    // Black at 60 % plays; White at 54 %: Black at 46, a loss of 14.
    assertEquals(Event.MOVE, judge(position(true, 60, 100), move(false, 54, 100, 0, 0)));
    assertEquals(Event.BLUNDER, judge(position(true, 60, 100), move(false, 55, 100, 0, 0)));
  }

  @Test
  void positionsWithoutAnalysisAreNotJudged() {
    Facts facts =
        PerchWatch.facts(node(position(true, 60, 0), move(false, 95, 100, 0, 0)), "", null);
    assertFalse(facts.judged());
    assertEquals(Event.MOVE, PerchWatch.judge(facts));
  }

  @Test
  void takingThreeStonesIsACapture() {
    assertEquals(Event.CAPTURE, judge(position(true, 50, 100), move(false, 50, 100, 3, 0)));
    assertEquals(Event.MOVE, judge(position(true, 50, 100), move(false, 50, 100, 2, 0)));
    // White's captures count when White moves.
    assertEquals(Event.CAPTURE, judge(position(false, 50, 100), move(true, 50, 100, 0, 4)));
  }

  @Test
  void theOnlyGoodMoveIsGreat() {
    String played = Board.convertCoordinatesToName(MOVE[0], MOVE[1]);
    BoardData before = position(true, 50, 100);
    before.bestMoves = new ArrayList<>(List.of(choice(played, 62), choice("Q4", 51)));
    assertEquals(Event.GREAT, judge(before, move(false, 40, 100, 0, 0)));
    before.bestMoves = new ArrayList<>(List.of(choice(played, 62), choice("Q4", 56)));
    assertEquals(Event.MOVE, judge(before, move(false, 40, 100, 0, 0)), "second choice close");
    before.bestMoves = new ArrayList<>(List.of(choice("Q4", 62), choice(played, 51)));
    assertEquals(Event.MOVE, judge(before, move(false, 40, 100, 0, 0)), "not the first choice");
  }

  @Test
  void thePassAndTheLastMoveOfAFinishedGame() {
    BoardData pass =
        BoardData.pass(stones(), Stone.BLACK, false, new Zobrist(), 1, new int[361], 0, 0, 50, 100);
    assertEquals(Event.PASS, judge(position(true, 50, 100), pass));
    BoardHistoryNode last = node(position(true, 50, 100), move(false, 50, 100, 0, 0));
    Facts facts = PerchWatch.facts(last, "W+R", null);
    assertEquals(Event.GAME_END, PerchWatch.judge(facts));
    assertEquals(Boolean.FALSE, facts.blackWon());
    assertEquals(Event.MOVE, PerchWatch.judge(PerchWatch.facts(last, "", null)));
  }

  @Test
  void aMovePlayedOnPastTheEndOfAFinishedGameIsNotItsEnd() {
    BoardHistoryNode end = node(position(true, 50, 100), move(false, 50, 100, 0, 0));
    BoardHistoryNode playedOn = end.add(new BoardHistoryNode(move(true, 50, 100, 0, 0)));
    BoardHistoryNode next = playedOn.add(new BoardHistoryNode(move(false, 50, 100, 0, 0)));
    assertEquals(Event.MOVE, PerchWatch.judge(PerchWatch.facts(playedOn, "W+R", playedOn)));
    assertEquals(Event.MOVE, PerchWatch.judge(PerchWatch.facts(next, "W+R", playedOn)));
    assertEquals(Event.GAME_END, PerchWatch.judge(PerchWatch.facts(next, "W+R", null)));
  }

  @Test
  void theFirstFewVisitsOfANewPositionAreNotJudged() {
    // Black at 60 % plays; after 30 visits White looks at 85 %: too early to call a blunder.
    Facts early =
        PerchWatch.facts(node(position(true, 60, 4000), move(false, 85, 30, 0, 0)), "", null);
    assertFalse(early.judged());
    assertEquals(Event.MOVE, PerchWatch.judge(early));
    assertEquals(Event.BLUNDER, judge(position(true, 60, 4000), move(false, 85, 100, 0, 0)));
    // A shallow position before the move is no yardstick for a deep one after it.
    assertFalse(
        PerchWatch.facts(node(position(true, 60, 20), move(false, 85, 4000, 0, 0)), "", null)
            .judged());
    // Both shallow alike: judged as they are.
    assertEquals(Event.BLUNDER, judge(position(true, 60, 40), move(false, 85, 30, 0, 0)));
  }

  @Test
  void noMoveLedToTheStart() {
    assertNull(PerchWatch.facts(new BoardHistoryNode(position(true, 50, 100)), "", null));
    assertNull(PerchWatch.facts(null, "", null));
  }

  @Test
  void theEndOfTheGameOutranksABlunderWhichOutranksACapture() {
    Facts everything = new Facts(false, 5, true, 40, 60, true, true, Boolean.TRUE);
    assertEquals(Event.GAME_END, PerchWatch.judge(everything));
    Facts blunderAndCapture = new Facts(false, 5, true, 40, 60, true, false, null);
    assertEquals(Event.BLUNDER, PerchWatch.judge(blunderAndCapture));
    Facts captureAndGreat = new Facts(false, 5, true, 0, 60, true, false, null);
    assertEquals(Event.CAPTURE, PerchWatch.judge(captureAndGreat));
  }

  @Test
  void theWinnerComesFromTheResult() {
    assertEquals(Boolean.TRUE, PerchWatch.winner("B+R"));
    assertEquals(Boolean.FALSE, PerchWatch.winner(" w+0.5"));
    assertNull(PerchWatch.winner("Draw"));
    assertNull(PerchWatch.winner(""));
    assertNull(PerchWatch.winner(null));
    assertTrue(new Facts(false, 0, true, 1, 50, false, false, null).judged());
  }

  private static Event judge(BoardData before, BoardData after) {
    return PerchWatch.judge(PerchWatch.facts(node(before, after), "", null));
  }

  private static BoardHistoryNode node(BoardData before, BoardData after) {
    return new BoardHistoryNode(before).add(new BoardHistoryNode(after));
  }

  /** The position before the move: {@code blackToPlay} moves next, at {@code winrate}. */
  private static BoardData position(boolean blackToPlay, double winrate, int playouts) {
    return BoardData.move(
        stones(),
        new int[] {15, 15},
        blackToPlay ? Stone.WHITE : Stone.BLACK,
        blackToPlay,
        new Zobrist(),
        10,
        new int[361],
        0,
        0,
        winrate,
        playouts);
  }

  /** The position after the move; {@code winrate} is for the side now to play. */
  private static BoardData move(
      boolean blackToPlay, double winrate, int playouts, int blackCaptures, int whiteCaptures) {
    return BoardData.move(
        stones(),
        MOVE.clone(),
        blackToPlay ? Stone.WHITE : Stone.BLACK,
        blackToPlay,
        new Zobrist(),
        11,
        new int[361],
        blackCaptures,
        whiteCaptures,
        winrate,
        playouts);
  }

  private static MoveData choice(String coordinate, double winrate) {
    MoveData move = new MoveData();
    move.coordinate = coordinate;
    move.winrate = winrate;
    move.playouts = 100;
    return move;
  }

  private static Stone[] stones() {
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    return stones;
  }
}
