package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.HumanView;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A player's ghost: it plays what players of their rank play, leaning to what this one does.
 *
 * @param name whose it is, or "" for the user's own
 * @param rank how strong they are
 * @param professional whether they are stronger than any amateur rank
 */
public record Ghost(String name, StudyRank rank, boolean professional, PlayerHabits habits) {
  /** With fewer games than this there is nothing to know. */
  public static final int ENOUGH = 5;

  public boolean own() {
    return name.isEmpty();
  }

  /**
   * What the ghost expected where the player moved.
   *
   * @param favourite the move it would have played
   * @param usual how often players of the rank play the move that was played, from 0 to 1
   * @param known how often the player made the move before, where it looked the same
   */
  public record Guess(String favourite, double usual, PlayerHabits.Known known) {
    /** Whether the player did what their ghost would have done. */
    public boolean right(String played) {
      return favourite.equalsIgnoreCase(played);
    }
  }

  /**
   * Guesses the move in a 19x19 position.
   *
   * @param view what players of {@link #rank} play there
   * @param played the move that was played
   * @return null when nothing is known about the position
   */
  public Guess guess(GoPosition board, boolean black, HumanView view, String played) {
    List<String> moves = new ArrayList<>();
    for (String move : view.shares().keySet()) {
      if (!"pass".equalsIgnoreCase(move)) moves.add(move);
    }
    int width = board.width();
    int height = board.height();
    int point = StudyQuery.point(played, width, height);
    if (moves.isEmpty() || point < 0) return null;
    int[] points = moves.stream().mapToInt(m -> StudyQuery.point(m, width, height)).toArray();
    Map<String, Double> shares = view.shares();
    double[] odds =
        habits.odds(board, black, points, moves.stream().mapToDouble(shares::get).toArray());
    int best = 0;
    for (int i = 1; i < odds.length; i++) if (odds[i] > odds[best]) best = i;
    return new Guess(moves.get(best), view.share(played), habits.known(board, black, point));
  }
}
