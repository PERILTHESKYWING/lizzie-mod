package featurecat.lizzie.opponent;

/** Keeps its stones connected, stays out of fights and settles the score early. */
final class SolidStyle extends PointStyle {
  SolidStyle() {
    super("solid");
  }

  @Override
  double strength(double progress) {
    return fading(progress, 200.0, 260.0);
  }

  @Override
  double likesOpenGames() {
    return -0.8;
  }

  @Override
  double liking(OpponentBoard board, int[] point) {
    double liking = 0.0;
    int own = board.stepsToOwn(point);
    if (own <= 2) {
      liking += 0.6;
    } else if (own <= 4) {
      liking += 0.3;
    }
    if (board.splitsPlayer(point)) {
      liking -= 0.6;
    }
    if (board.touchesPlayer(point) > 0 && board.touchesOwn(point) == 0) {
      liking -= 0.7;
    }
    return liking;
  }
}
