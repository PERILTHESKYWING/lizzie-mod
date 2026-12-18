package featurecat.lizzie.rating;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The order to analyse games in: one game of each player in turn, so every player has a first grade
 * early and a player with hundreds of games does not hold up the rest. A player's own games keep
 * the given order (newest first).
 */
public final class GradingOrder {
  private GradingOrder() {}

  /**
   * @param players each game's players (any key that is the same for the same player)
   */
  public static List<Integer> byPlayer(
      List<Integer> games, Function<Integer, List<String>> players) {
    Map<String, Deque<Integer>> queues = new LinkedHashMap<>();
    for (int id : games) {
      for (String p : players.apply(id)) {
        queues.computeIfAbsent(p, k -> new ArrayDeque<>()).add(id);
      }
    }
    List<Integer> out = new ArrayList<>(games.size());
    Set<Integer> taken = new HashSet<>();
    while (!queues.isEmpty()) {
      var it = queues.values().iterator();
      while (it.hasNext()) {
        Deque<Integer> q = it.next();
        while (!q.isEmpty() && taken.contains(q.peekFirst())) q.pollFirst();
        if (q.isEmpty()) {
          it.remove();
          continue;
        }
        int id = q.pollFirst();
        taken.add(id);
        out.add(id);
      }
    }
    // games without players come last, as given
    for (int id : games) if (taken.add(id)) out.add(id);
    return out;
  }
}
