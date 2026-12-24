package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import java.util.List;
import java.util.Set;

/**
 * Moves of a game to read ahead without seeing them on the board, and what to say about the
 * position they lead to.
 *
 * @param from how many moves were played before the first one to read
 * @param length how many moves to read
 * @param mark the stone the question is about, or -1
 * @param points the points that are right when the answer is a point
 * @param number what is right when the answer is a number: liberties up to {@link #MANY}, or 1 for
 *     alive and 0 for dead
 */
public record Reading(
    Kind kind, PlayedGame game, int from, int length, int mark, Set<Integer> points, int number) {
  /** What is asked at the end. */
  public enum Kind {
    /** Which stones are gone? Any one of them is right. */
    CAPTURED,
    /** How many liberties has the marked group? */
    LIBERTIES,
    /** Is the marked group alive? KataGo knows. */
    ALIVE,
    /** Where is the next move? KataGo knows. */
    NEXT
  }

  /** This many liberties or more are one answer. */
  public static final int MANY = 6;

  public Reading {
    points = Set.copyOf(points);
  }

  public GoPosition before() {
    return game.after(from);
  }

  public GoPosition after() {
    return game.after(from + length);
  }

  /** The points to read, in order. */
  public List<Integer> moves() {
    return java.util.Arrays.stream(game.moves(), from, from + length).boxed().toList();
  }

  public boolean blackFirst() {
    return game.black()[from];
  }

  public boolean isRight(int answer) {
    return switch (kind) {
      case CAPTURED, NEXT -> points.contains(answer);
      case LIBERTIES, ALIVE -> number == answer;
    };
  }
}
