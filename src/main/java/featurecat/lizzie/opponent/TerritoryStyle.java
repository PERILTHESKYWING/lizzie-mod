package featurecat.lizzie.opponent;

/** Takes the corners and sides first and lives under the player's outside stones. */
final class TerritoryStyle extends PointStyle {
  TerritoryStyle() {
    super("territory");
  }

  @Override
  double strength(double progress) {
    return fading(progress, 90.0, 180.0);
  }

  @Override
  double liking(OpponentBoard board, int[] point) {
    int line = board.line(point);
    double liking = line == 3 ? 0.9 : line <= 2 ? 0.5 : line == 4 ? -0.5 : -1.2;
    // The corner is worth the most: a 3-3 invasion, an enclosure, a slide under a star point.
    return line <= 3 && board.cornerLine(point) <= 6 ? liking + 0.4 : liking;
  }
}
