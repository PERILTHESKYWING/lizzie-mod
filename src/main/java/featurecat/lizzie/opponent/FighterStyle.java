package featurecat.lizzie.opponent;

/** Goes for the player's stones: contact, cuts and games whose score stays wide open. */
final class FighterStyle extends PointStyle {
  FighterStyle() {
    super("fighter");
  }

  @Override
  double strength(double progress) {
    return fading(progress, 180.0, 240.0);
  }

  @Override
  double likesOpenGames() {
    return 0.6;
  }

  @Override
  double liking(OpponentBoard board, int[] point) {
    double liking = 0.0;
    int near = board.stepsToPlayer(point);
    if (board.touchesPlayer(point) > 0) {
      liking += 0.8;
    } else if (near == 2) {
      liking += 0.5;
    } else if (near > 4) {
      liking -= 0.7;
    }
    if (board.splitsPlayer(point)) {
      liking += 0.6;
    }
    return liking;
  }
}
