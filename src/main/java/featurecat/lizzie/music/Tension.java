package featurecat.lizzie.music;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.CriticalMoments;
import featurecat.lizzie.study.GameMoves;

/** How tense the game is at a position, from 0 (nothing to fear) to 1. */
public final class Tension {
  /** A position nobody analysed. */
  static final double UNKNOWN = 0.2;

  /** The opening is calm until about here. */
  private static final double OPENING = 60;

  /** So many points on one move are as much as the music can tell. */
  private static final double MUCH = 12;

  private Tension() {}

  public static double of(BoardHistoryNode node) {
    GameMoves.Outlook now = GameMoves.outlook(node);
    if (now == null) return UNKNOWN;
    GameMoves.Outlook before = node.previous().map(GameMoves::outlook).orElse(null);
    double swing = before == null ? 0 : Math.abs(now.winrate() - before.winrate());
    double gap = CriticalMoments.points(node);
    return of(now.winrate(), gap, swing, node.getData().moveNumber);
  }

  /**
   * @param winrate Black's chance to win, from 0 to 1
   * @param gap the points the one right move is worth over the next best, or 0
   * @param swing how much the last move changed the chances
   * @param moves how many moves were played
   */
  static double of(double winrate, double gap, double swing, int moves) {
    double open = Math.sqrt(Math.max(0, 1 - Math.abs(2 * winrate - 1)));
    double grown = Math.min(1, moves / OPENING);
    double stake = Math.min(1, gap / MUCH);
    return Math.max(0, Math.min(1, open * (0.45 * grown + 0.45 * stake) + 0.7 * swing));
  }
}
