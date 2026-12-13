package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.List;

/**
 * Decides what Clawd on his perch reacts to when a move appears on the board: a blunder (the move
 * cost its player a lot of win rate), the only good move found, stones taken, a pass, or the last
 * move of a finished game. Everything comes from the positions' own analysis, so it is a pure
 * function of the two positions.
 */
final class PerchWatch {
  /** How many points of win rate a move must cost its player to count as a blunder. */
  static final double BLUNDER_LOSS = 15;

  /** How much better than the second choice the AI's first choice must be to be the only move. */
  static final double ONLY_MOVE_GAP = 10;

  /** How many stones one move must take for Clawd to hold one up. */
  static final int CAPTURE_STONES = 3;

  /**
   * The visits a position needs before its win rate is compared with the other position's: this
   * many, or half the other's when that is fewer. The first few visits of a new position swing too
   * much to call a blunder.
   */
  static final int JUDGE_VISITS = 100;

  enum Event {
    GAME_END,
    PASS,
    BLUNDER,
    CAPTURE,
    GREAT,
    /** An ordinary move: Clawd just looks at the board. */
    MOVE
  }

  /**
   * What the move that led to a position did.
   *
   * @param captured how many stones it took
   * @param blackMoved whether Black played it
   * @param loss the win rate it cost its player, in points; NaN while either position lacks
   *     analysis
   * @param before its player's win rate before it, NaN when unknown
   * @param onlyMove whether it was the AI's first choice by a wide margin
   * @param gameOver whether it is the last move of a game with a result
   * @param blackWon the winner of that game, null for a draw or an unknown result
   */
  record Facts(
      boolean pass,
      int captured,
      boolean blackMoved,
      double loss,
      double before,
      boolean onlyMove,
      boolean gameOver,
      Boolean blackWon) {
    /** Whether both positions were analysed, so a blunder or a great move can be told. */
    boolean judged() {
      return Double.isFinite(loss);
    }
  }

  private PerchWatch() {}

  /**
   * The facts of the move that led to {@code node}, or null when no move led to it (the start, a
   * setup step).
   *
   * @param result the game's result as the record gives it, such as {@code B+R}; empty when none
   * @param playedOn the first move played on past the end of the record after it had its result, or
   *     null: it and the moves after it are not the end of the game, though they end the line
   */
  static Facts facts(BoardHistoryNode node, String result, BoardHistoryNode playedOn) {
    if (node == null || node.previous().isEmpty()) {
      return null;
    }
    BoardData data = node.getData();
    BoardData prior = node.previous().get().getData();
    if (data == null || prior == null || !(data.isMoveNode() || data.isPassNode())) {
      return null;
    }
    boolean blackMoved = prior.blackToPlay;
    int captured =
        blackMoved
            ? data.blackCaptures - prior.blackCaptures
            : data.whiteCaptures - prior.whiteCaptures;
    double before = Double.NaN;
    double loss = Double.NaN;
    if (analysed(prior)) {
      before = prior.winrate;
      if (analysed(data) && deepEnough(data, prior) && deepEnough(prior, data)) {
        loss = before - (100 - data.winrate);
      }
    }
    boolean onlyMove = !data.isPassNode() && onlyMove(prior, data, before);
    boolean last =
        node.next().isEmpty() && result != null && !result.isBlank() && !atOrAfter(node, playedOn);
    return new Facts(
        data.isPassNode(),
        Math.max(0, captured),
        blackMoved,
        loss,
        before,
        onlyMove,
        last && node.isMainTrunk(),
        winner(result));
  }

  /** The reaction to {@code facts}; a blunder or a great move only once {@code facts} is judged. */
  static Event judge(Facts facts) {
    if (facts.gameOver()) {
      return Event.GAME_END;
    }
    if (facts.pass()) {
      return Event.PASS;
    }
    // A move in a game already lost (below 5 %) is no blunder however much it costs.
    if (facts.judged() && facts.loss() >= BLUNDER_LOSS && facts.before() >= 5) {
      return Event.BLUNDER;
    }
    if (facts.captured() >= CAPTURE_STONES) {
      return Event.CAPTURE;
    }
    if (facts.onlyMove()) {
      return Event.GREAT;
    }
    return Event.MOVE;
  }

  /** Black for {@code B+…}, White for {@code W+…}, otherwise null. */
  static Boolean winner(String result) {
    if (result == null) {
      return null;
    }
    String trimmed = result.trim().toUpperCase(java.util.Locale.ROOT);
    if (trimmed.startsWith("B+")) {
      return Boolean.TRUE;
    }
    if (trimmed.startsWith("W+")) {
      return Boolean.FALSE;
    }
    return null;
  }

  /** Whether {@code node} is {@code from} or a move after it. */
  static boolean atOrAfter(BoardHistoryNode node, BoardHistoryNode from) {
    if (from == null) {
      return false;
    }
    for (BoardHistoryNode at = node; at != null; at = at.previous().orElse(null)) {
      if (at == from) {
        return true;
      }
    }
    return false;
  }

  private static boolean analysed(BoardData data) {
    return data.getPlayouts() > 0 && Double.isFinite(data.winrate);
  }

  private static boolean deepEnough(BoardData data, BoardData other) {
    return data.getPlayouts() >= Math.min(JUDGE_VISITS, other.getPlayouts() / 2);
  }

  /**
   * Whether the move played was the AI's first choice while the second was at least {@link
   * #ONLY_MOVE_GAP} worse, in a game not yet decided.
   */
  private static boolean onlyMove(BoardData prior, BoardData data, double before) {
    List<MoveData> choices = prior.bestMoves;
    if (choices == null || choices.size() < 2 || data.lastMove == null) {
      return false;
    }
    if (!(before >= 10 && before <= 90) || data.lastMove.isEmpty()) {
      return false;
    }
    int[] move = data.lastMove.get();
    MoveData first = choices.get(0);
    MoveData second = choices.get(1);
    return first.coordinate != null
        && first.coordinate.equalsIgnoreCase(Board.convertCoordinatesToName(move[0], move[1]))
        && second.playouts > 0
        && first.winrate - second.winrate >= ONLY_MOVE_GAP;
  }
}
