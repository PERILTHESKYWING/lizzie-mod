package featurecat.lizzie.analysis;

import java.util.List;

/**
 * The desktop's second strength model needs a long analysis of its own; the phone has only the
 * first.
 */
final class HumanSlStrength40 {
  static final String RESOURCE = "";

  /** A move as that model sees it. */
  static final class Move {
    String color;
    int number;
    int rank;
    double loss;
    double complexity;
    double[][] human;
  }

  private HumanSlStrength40() {}

  static double predict(List<Move> moves) {
    return Double.NaN;
  }
}
