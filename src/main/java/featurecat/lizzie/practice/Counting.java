package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyAnswer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * The end of a real game to count: which stones are dead, who owns each point, and the score.
 * Points are counted as area, so stones taken off during the game need no counting.
 *
 * @param dead the stones that are dead as they stand
 * @param unsure stones KataGo itself is not certain about; what is done with them is never wrong
 * @param black the points that are Black's at the end, its living stones among them
 * @param white the same for White
 * @param score Black's points less White's, with komi
 */
public record Counting(
    PlayedGame game,
    Set<Integer> dead,
    Set<Integer> unsure,
    Set<Integer> black,
    Set<Integer> white,
    double komi,
    double score) {
  /** KataGo has to be this sure of a group to call it dead or alive. */
  static final double SURE = 0.75;

  /** A finished game has at most this many points that could go either way. */
  private static final int OPEN = 12;

  public Counting {
    dead = Set.copyOf(dead);
    unsure = Set.copyOf(unsure);
    black = Set.copyOf(black);
    white = Set.copyOf(white);
  }

  /**
   * @param answer KataGo's, with ownership, for the final position
   * @return empty when the game is not finished enough to count
   */
  public static Optional<Counting> of(PlayedGame game, double komi, StudyAnswer answer) {
    GoPosition end = game.after(game.length());
    int size = end.width() * end.height();
    if (answer.ownership().length != size) return Optional.empty();
    double[] black = new double[size];
    for (int p = 0; p < size; p++) {
      black[p] = end.isBlackToMove() ? answer.ownership()[p] : -answer.ownership()[p];
    }
    Set<Integer> dead = new HashSet<>();
    Set<Integer> unsure = new HashSet<>();
    Set<Integer> neutral = new HashSet<>();
    for (Chain chain : Chain.all(end)) {
      double owned = 0;
      for (int stone : chain.stones()) owned += black[stone] / chain.stones().size();
      if (chain.colour() == GoPosition.WHITE) owned = -owned;
      if (owned < -SURE) dead.addAll(chain.stones());
      else if (owned < SURE) unsure.addAll(chain.stones());
    }
    Set<Integer> blacks = new HashSet<>();
    Set<Integer> whites = new HashSet<>();
    int open = 0;
    for (int p = 0; p < size; p++) {
      if (Math.abs(black[p]) < 0.5) {
        neutral.add(p);
        if (!isDame(end, p)) open++;
      } else if (black[p] > 0) {
        blacks.add(p);
      } else {
        whites.add(p);
      }
    }
    if (open > OPEN || neutral.size() > 2 * OPEN || unsure.size() > OPEN) return Optional.empty();
    double score = blacks.size() - whites.size() - komi;
    double lead = end.isBlackToMove() ? answer.lead() : -answer.lead();
    // The points in between go to whoever moves next, so the count may be off by a little.
    if (Math.abs(score - lead) > 2.5) return Optional.empty();
    return Optional.of(new Counting(game, dead, unsure, blacks, whites, komi, score));
  }

  /** An empty point that touches living stones of both colours is nobody's. */
  private static boolean isDame(GoPosition position, int point) {
    if (position.get(point) != GoPosition.EMPTY) return false;
    boolean black = false;
    boolean white = false;
    for (int next : Chain.neighbours(point, position.width(), position.height())) {
      black |= position.get(next) == GoPosition.BLACK;
      white |= position.get(next) == GoPosition.WHITE;
    }
    return black && white;
  }

  public GoPosition end() {
    return game.after(game.length());
  }

  /** The stones taken off that are alive. */
  public Set<Integer> wronglyLifted(Set<Integer> lifted) {
    Set<Integer> wrong = new HashSet<>(lifted);
    wrong.removeAll(dead);
    wrong.removeAll(unsure);
    return wrong;
  }

  /** The dead stones still on the board. */
  public Set<Integer> missed(Set<Integer> lifted) {
    Set<Integer> missed = new HashSet<>(dead);
    missed.removeAll(lifted);
    return missed;
  }

  /**
   * The stones that come off with the one at {@code point}: its chain and, when it is dead, the
   * other dead chains of its colour in the same open space, the parts of a dead group. A living
   * chain comes off alone, or a slip would take half the board.
   */
  public Set<Integer> together(int point) {
    GoPosition end = end();
    Chain first = Chain.at(end, point);
    if (first == null) return Set.of();
    Set<Integer> stones = new HashSet<>(first.stones());
    if (!dead.contains(point)) return stones;
    Set<Integer> room = new HashSet<>(first.liberties());
    Deque<Integer> open = new ArrayDeque<>(room);
    while (!open.isEmpty()) {
      for (int next : Chain.neighbours(open.pop(), end.width(), end.height())) {
        byte there = end.get(next);
        if (there == GoPosition.EMPTY) {
          if (room.add(next)) open.add(next);
        } else if (there == first.colour() && dead.contains(next) && !stones.contains(next)) {
          Chain other = Chain.at(end, next);
          stones.addAll(other.stones());
          for (int liberty : other.liberties()) if (room.add(liberty)) open.add(liberty);
        }
      }
    }
    return stones;
  }
}
