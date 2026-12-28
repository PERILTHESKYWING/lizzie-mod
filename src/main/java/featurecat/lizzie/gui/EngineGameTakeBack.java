package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.Optional;

/**
 * Taking a move back in a game against the engine: back to where it was the player's turn before.
 * While the engine thinks about its move it has to wait, since that move would come onto another
 * position than the one it was asked about.
 */
final class EngineGameTakeBack {
  enum Result {
    ENGINE_THINKS,
    /** The player has not moved yet. */
    NOTHING,
    DONE
  }

  /** The game's board, going back one move at a time. */
  interface Steps {
    BoardHistoryNode shown();

    boolean back();
  }

  private EngineGameTakeBack() {}

  static Result run(Steps board, boolean playerIsBlack, boolean engineThinks) {
    if (engineThinks) return Result.ENGINE_THINKS;
    Optional<BoardHistoryNode> turn = board.shown().previous();
    while (turn.isPresent() && turn.get().getData().blackToPlay != playerIsBlack) {
      turn = turn.get().previous();
    }
    if (turn.isEmpty()) return Result.NOTHING;
    while (board.shown() != turn.get() && board.back())
      ;
    return Result.DONE;
  }
}
