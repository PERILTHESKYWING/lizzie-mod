package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The moves that belong to a fight for a group: those close to it. Asked about the whole board,
 * KataGo leaves the group alone as soon as another place is bigger, and then says that it lives.
 */
final class Near {
  /** This far from the nearest stone of the group, in lines. */
  static final int LINES = 3;

  private Near() {}

  /**
   * The question what happens when the side to move plays at the group. While a ko is on, the
   * threats for it may be anywhere.
   *
   * @param position the board the query asks about
   * @param group the group as it is there; empty for a fight about points
   */
  static StudyQuery ask(StudyQuery query, GoPosition position, Set<Integer> group) {
    if (group.isEmpty() || position.koPoint() >= 0) return query;
    List<String> moves = new ArrayList<>();
    byte colour = position.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    for (int p = 0; p < position.width() * position.height(); p++) {
      if (position.get(p) != GoPosition.EMPTY || !position.isLegal(p, colour)) continue;
      if (lines(position.width(), p, group) <= LINES) {
        moves.add(StudyQuery.name(p, position.width(), position.height()));
      }
    }
    // With a single move there is nothing to compare it with.
    return moves.size() < 2 ? query : query.only(moves);
  }

  /** How many lines a point is away from the nearest stone of a group. */
  static int lines(int width, int point, Set<Integer> group) {
    int near = Integer.MAX_VALUE;
    for (int stone : group) {
      int across = Math.abs(stone % width - point % width);
      int down = Math.abs(stone / width - point / width);
      near = Math.min(near, Math.max(across, down));
    }
    return near;
  }
}
