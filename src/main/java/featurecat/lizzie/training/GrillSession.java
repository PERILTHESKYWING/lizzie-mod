package featurecat.lizzie.training;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A round of Grill Me: the puzzles, the answers so far and the score. Only the first try at a
 * puzzle scores, as on tsumego sites; later tries are for learning. A hint halves the points, and
 * first-try solves in a row build a streak that earns a bonus.
 */
public final class GrillSession {
  /** Where a puzzle stands. */
  public enum Outcome {
    PENDING,
    /** Solved at the first try. */
    SOLVED,
    SOLVED_ON_RETRY,
    /** The first try was better than the game's move but not good enough. */
    PARTIAL,
    MISSED,
    SKIPPED
  }

  /** Bonus points per streak step after the first solve, up to {@link #MAX_STREAK_STEPS}. */
  static final int STREAK_BONUS = 10;

  static final int MAX_STREAK_STEPS = 5;

  /** Points for each further move of a fight found on the first try; a hint halves them. */
  static final int FIGHT_BONUS = 30;

  /** One puzzle of the round and what happened to it. */
  public static final class Entry {
    private final GrillPuzzle puzzle;
    private Outcome outcome = Outcome.PENDING;
    private GrillGrade first;
    private GrillGrade best;
    private int attempts;
    private boolean hinted;
    private boolean revealed;
    private int points;

    Entry(GrillPuzzle puzzle) {
      this.puzzle = puzzle;
    }

    public GrillPuzzle puzzle() {
      return puzzle;
    }

    public Outcome outcome() {
      return outcome;
    }

    /** The first answer's judgement, or null before any answer. */
    public GrillGrade first() {
      return first;
    }

    /** The best answer so far, or null before any answer. */
    public GrillGrade best() {
      return best;
    }

    public int attempts() {
      return attempts;
    }

    public boolean hinted() {
      return hinted;
    }

    public boolean revealed() {
      return revealed;
    }

    public int points() {
      return points;
    }

    /** Whether the next answer is the scoring first try. */
    public boolean firstTry() {
      return attempts == 0 && !revealed && outcome == Outcome.PENDING;
    }
  }

  /**
   * What one answer earned.
   *
   * @param points the points for the answer itself, hint included
   * @param streakBonus the extra points for the streak
   * @param streak the streak after the answer
   * @param firstTry whether the answer was the scoring first try
   */
  public record Award(GrillGrade grade, int points, int streakBonus, int streak, boolean firstTry) {
    public int total() {
      return points + streakBonus;
    }
  }

  private final GrillPicker.Side side;
  private final List<Entry> entries = new ArrayList<>();
  private int index;
  private int score;
  private int streak;
  private int bestStreak;

  public GrillSession(GrillPicker.Side side, List<GrillPuzzle> puzzles) {
    this.side = side;
    for (GrillPuzzle puzzle : puzzles) {
      entries.add(new Entry(puzzle));
    }
  }

  public GrillPicker.Side side() {
    return side;
  }

  public List<Entry> entries() {
    return Collections.unmodifiableList(entries);
  }

  public int size() {
    return entries.size();
  }

  /** The puzzle on the board, counted from 0; equals {@link #size} once the round is over. */
  public int index() {
    return index;
  }

  public boolean finished() {
    return index >= entries.size();
  }

  /** The puzzle on the board, or null once the round is over. */
  public Entry current() {
    return finished() ? null : entries.get(index);
  }

  public int score() {
    return score;
  }

  public int streak() {
    return streak;
  }

  public int bestStreak() {
    return bestStreak;
  }

  /** Records an answer to the current puzzle. */
  public Award answer(GrillGrade grade) {
    Entry entry = current();
    if (entry == null || grade == null) {
      return new Award(grade, 0, 0, streak, false);
    }
    boolean firstTry = entry.firstTry();
    entry.attempts++;
    if (entry.first == null) {
      entry.first = grade;
    }
    if (entry.best == null || grade.verdict().compareTo(entry.best.verdict()) < 0) {
      entry.best = grade;
    }
    boolean solved = grade.verdict().solved();
    int points = 0;
    int bonus = 0;
    if (firstTry) {
      points = entry.hinted ? grade.verdict().points() / 2 : grade.verdict().points();
      if (solved) {
        streak++;
        bestStreak = Math.max(bestStreak, streak);
        bonus = STREAK_BONUS * Math.min(streak - 1, MAX_STREAK_STEPS);
        entry.outcome = Outcome.SOLVED;
      } else {
        streak = 0;
        entry.outcome = grade.verdict() == GrillVerdict.BETTER ? Outcome.PARTIAL : Outcome.MISSED;
      }
      entry.points = points + bonus;
      score += entry.points;
    } else if (solved && entry.outcome != Outcome.SOLVED) {
      entry.outcome = Outcome.SOLVED_ON_RETRY;
    }
    return new Award(grade, points, bonus, streak, firstTry);
  }

  /**
   * A further move of a fight on the current puzzle, after a good first answer. On the scoring
   * first try a found move adds {@link #FIGHT_BONUS}; a missed one loses the fight: the puzzle then
   * counts as only partly solved and the streak ends. Later tries score nothing.
   */
  public Award fightMove(GrillGrade grade, boolean hinted) {
    Entry entry = current();
    if (entry == null || grade == null) {
      return new Award(grade, 0, 0, streak, false);
    }
    boolean scoring = fightScores(entry);
    if (!scoring) {
      return new Award(grade, 0, 0, streak, false);
    }
    if (!grade.verdict().solved()) {
      loseFight();
      return new Award(grade, 0, 0, streak, true);
    }
    int points = hinted ? FIGHT_BONUS / 2 : FIGHT_BONUS;
    entry.points += points;
    score += points;
    return new Award(grade, points, 0, streak, true);
  }

  /** The fight on the current puzzle was given up or lost on the scoring try. */
  public void loseFight() {
    Entry entry = current();
    if (entry != null && fightScores(entry)) {
      entry.outcome = Outcome.PARTIAL;
      streak = 0;
    }
  }

  private static boolean fightScores(Entry entry) {
    return entry.outcome == Outcome.SOLVED && entry.attempts == 1 && !entry.revealed;
  }

  /** The player asked for a hint: the first try now earns half the points. */
  public void hint() {
    Entry entry = current();
    if (entry != null && entry.firstTry()) {
      entry.hinted = true;
    }
  }

  /** The player asked for the engine's move. Before any answer, that gives the puzzle up. */
  public void reveal() {
    Entry entry = current();
    if (entry == null) {
      return;
    }
    if (entry.outcome == Outcome.PENDING) {
      entry.outcome = Outcome.MISSED;
      streak = 0;
    }
    entry.revealed = true;
  }

  /** Moves on without answering; an unanswered puzzle counts as skipped. */
  public void skip() {
    Entry entry = current();
    if (entry != null && entry.outcome == Outcome.PENDING) {
      entry.outcome = Outcome.SKIPPED;
      streak = 0;
    }
    next();
  }

  /** Moves to the next puzzle; returns false once the round is over. */
  public boolean next() {
    if (!finished()) {
      index++;
    }
    return !finished();
  }

  /** Ends the round early; the puzzles not reached count as skipped. */
  public void finish() {
    for (int i = index; i < entries.size(); i++) {
      if (entries.get(i).outcome == Outcome.PENDING) {
        entries.get(i).outcome = Outcome.SKIPPED;
      }
    }
    index = entries.size();
  }

  public int count(Outcome outcome) {
    int count = 0;
    for (Entry entry : entries) {
      if (entry.outcome == outcome) {
        count++;
      }
    }
    return count;
  }

  /** Puzzles solved at the first try. */
  public int solvedFirstTry() {
    return count(Outcome.SOLVED);
  }

  /** The highest score the round allows: every puzzle perfect at the first try, with streaks. */
  public int maxScore() {
    int max = 0;
    for (int i = 0; i < entries.size(); i++) {
      max += GrillVerdict.PERFECT.points() + STREAK_BONUS * Math.min(i, MAX_STREAK_STEPS);
    }
    return max;
  }

  /** Stars for the summary: 3 for 80% solved at the first try, 2 for half, 1 for any. */
  public int stars() {
    if (entries.isEmpty()) {
      return 0;
    }
    double share = solvedFirstTry() / (double) entries.size();
    return share >= 0.8 ? 3 : share >= 0.5 ? 2 : solvedFirstTry() > 0 ? 1 : 0;
  }

  /** The puzzles not solved at the first try, for another round. */
  public List<GrillPuzzle> notSolvedFirstTry() {
    List<GrillPuzzle> puzzles = new ArrayList<>();
    for (Entry entry : entries) {
      if (entry.outcome != Outcome.SOLVED) {
        puzzles.add(entry.puzzle);
      }
    }
    return puzzles;
  }
}
