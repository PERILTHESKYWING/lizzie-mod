package featurecat.lizzie.study;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Where on the board the points of a mistake went. */
public final class PointLoss {
  private static final int VISITS = 120;

  /** Ownership that changes less than this is noise. */
  private static final double CHANGE = 0.2;

  /** The share of the points lost an area has to hold to be shown. */
  private static final double SHARE = 0.25;

  private static final int MOST = 3;

  private final StudyEngine engine;

  public PointLoss(StudyEngine engine) {
    this.engine = engine;
  }

  /** The areas {@code move} gave away against the best move, the biggest first. */
  public CompletableFuture<List<Region>> areas(StudyMove move, StudyEngine.Job job) {
    StudyQuery position = move.before();
    CompletableFuture<StudyAnswer> best =
        engine.ask(position.play(move.best()).visits(VISITS).ownership(), job);
    CompletableFuture<StudyAnswer> played =
        engine.ask(position.play(move.played()).visits(VISITS).ownership(), job);
    return best.thenCombine(
        played, (a, b) -> areas(a.ownership(), b.ownership(), position.width(), move.pointsLost()));
  }

  /**
   * @param best who owns the points after the best move, from the opponent's side
   * @param played the same after the move played
   */
  static List<Region> areas(double[] best, double[] played, int width, double pointsLost) {
    double[] lost = new double[best.length];
    for (int i = 0; i < lost.length; i++) lost[i] = played[i] - best[i];
    List<Region> regions = Region.all(lost, width, CHANGE, Math.max(1, SHARE * pointsLost));
    return regions.size() > MOST ? List.copyOf(regions.subList(0, MOST)) : regions;
  }
}
