package featurecat.lizzie.practice;

/**
 * How far someone gets in a drill that grows harder: two right answers in a row go one step up, a
 * wrong one goes one step down, so the drill stays where about seven of ten are right.
 */
public final class Staircase {
  private final int lowest;
  private final int highest;
  private int level;
  private int right;
  private int reached;

  public Staircase(int lowest, int highest) {
    this.lowest = lowest;
    this.highest = highest;
    this.level = lowest;
  }

  /** The step the next question is on. */
  public int level() {
    return level;
  }

  /** The highest step with two right answers in a row so far, or 0. */
  public int reached() {
    return reached;
  }

  /**
   * @param at the step the question was on
   */
  public void answer(int at, boolean ok) {
    level = Math.max(lowest, Math.min(highest, at));
    if (!ok) {
      right = 0;
      level = Math.max(lowest, level - 1);
      return;
    }
    if (++right < 2) return;
    right = 0;
    reached = Math.max(reached, level);
    level = Math.min(highest, level + 1);
  }
}
