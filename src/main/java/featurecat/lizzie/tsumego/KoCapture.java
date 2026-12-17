package featurecat.lizzie.tsumego;

/**
 * Finds ko captures in a line of moves: a move that takes exactly one stone and leaves the stone it
 * played alone, with the point it took as its only liberty, so that the other side could take
 * straight back but for the ko ban. A problem whose main line needs one is a ko, not a clean
 * result, whatever an engine makes of it on a board without ko threats: the side with more threats
 * wins a ko, and in some kos (XIAO's problem 2 of the third GPU run) the attacker can always start
 * it again, so even ko threats in the frame do not make it fail.
 */
final class KoCapture {
  private KoCapture() {}

  /**
   * Whether a move of {@code line}, played alternately from {@code first} on a copy of {@code
   * stones} ({@link KataGoJudge#PASS} for a pass), is a ko capture.
   */
  static boolean inLine(byte[] stones, byte first, int[] line) {
    byte[] board = stones.clone();
    byte colour = first;
    for (int move : line) {
      if (move >= 0 && board[move] == TsumegoPosition.EMPTY && play(board, move, colour)) {
        return true;
      }
      colour = (byte) (3 - colour);
    }
    return false;
  }

  /** Plays {@code colour} at the empty point {@code p}; true when the move is a ko capture. */
  static boolean play(byte[] board, int p, byte colour) {
    byte other = (byte) (3 - colour);
    int before = count(board, other);
    ShapeMiner.place(board, p, colour);
    if (board[p] != colour || before - count(board, other) != 1) {
      return false;
    }
    int liberties = 0;
    for (int n : ShapeMiner.neighbours(p)) {
      if (board[n] == colour) {
        return false;
      }
      if (board[n] == TsumegoPosition.EMPTY) {
        liberties++;
      }
    }
    return liberties == 1;
  }

  private static int count(byte[] board, byte colour) {
    int n = 0;
    for (byte c : board) {
      if (c == colour) {
        n++;
      }
    }
    return n;
  }
}
