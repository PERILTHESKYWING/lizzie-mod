package featurecat.lizzie.opponent;

/** Builds outside: the fourth line and above, big frames, and the centre before the edge. */
final class InfluenceStyle extends PointStyle {
  InfluenceStyle() {
    super("influence");
  }

  @Override
  double strength(double progress) {
    return fading(progress, 90.0, 180.0);
  }

  @Override
  double liking(OpponentBoard board, int[] point) {
    int line = board.line(point);
    return line == 4 ? 0.8 : line >= 5 ? 1.0 : line == 3 ? -0.5 : -1.2;
  }
}
