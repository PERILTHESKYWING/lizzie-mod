package featurecat.lizzie.tsumego;

import java.util.Collections;
import java.util.List;

/**
 * A solved problem: the best outcome for the side to move, the first moves that reach it (the
 * correct answers), the ones proven worse, the ones the budget did not settle, and a main line.
 * Points are {x, y}. Main-line entries are {x, y, threat} where threat is 1 when the move retakes a
 * ko right after a ko threat was played and answered elsewhere; null entries are passes.
 */
public final class TsumegoSolution {
  private final TsumegoOutcome best;
  private final List<int[]> correct;
  private final List<int[]> wrong;
  private final List<int[]> unknown;
  private final List<int[]> mainLine;
  private final long nodes;

  TsumegoSolution(
      TsumegoOutcome best,
      List<int[]> correct,
      List<int[]> wrong,
      List<int[]> unknown,
      List<int[]> mainLine,
      long nodes) {
    this.best = best;
    this.correct = Collections.unmodifiableList(correct);
    this.wrong = Collections.unmodifiableList(wrong);
    this.unknown = Collections.unmodifiableList(unknown);
    this.mainLine = Collections.unmodifiableList(mainLine);
    this.nodes = nodes;
  }

  public TsumegoOutcome best() {
    return best;
  }

  public List<int[]> correctMoves() {
    return correct;
  }

  public List<int[]> wrongMoves() {
    return wrong;
  }

  public List<int[]> unsettledMoves() {
    return unknown;
  }

  public List<int[]> mainLine() {
    return mainLine;
  }

  public long nodes() {
    return nodes;
  }

  /** True when the best outcome is proven and every first move was settled. */
  public boolean complete() {
    return best.complete() && unknown.isEmpty();
  }

  /** True when exactly one first move is correct. */
  public boolean unique() {
    return complete() && correct.size() == 1;
  }
}
