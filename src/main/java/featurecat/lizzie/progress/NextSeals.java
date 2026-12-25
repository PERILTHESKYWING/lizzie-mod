package featurecat.lizzie.progress;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** The seals a player is closest to, of those that can be counted towards. */
public final class NextSeals {
  /**
   * @param have what is there already, counted in the seal's own measure
   * @param need what the seal asks for
   */
  public record Goal(Seal seal, double have, double need) {
    /** How much of the way is done, from 0 to 1. */
    public double share() {
      return Math.max(0, Math.min(1, have / need));
    }
  }

  private NextSeals() {}

  /**
   * The next grade first, then the roads by how much of them is done.
   *
   * @param level the level now, or NaN when it is too unsure to name the next dan
   * @param began the level at the first game: the way to a first dan is counted from there
   */
  public static List<Goal> of(
      Collection<Seal> earned,
      double level,
      double began,
      List<MyGame> games,
      int daysInARow,
      int most) {
    List<Goal> goals = new ArrayList<>();
    for (Seal s : Seal.values()) {
      if (s.dan() == 0 || Double.isNaN(level) || earned.contains(s)) continue;
      double from = Math.min(began, s.dan() - 1);
      if (s.dan() > 1 && earned.contains(Seal.values()[s.ordinal() - 1])) from = s.dan() - 1;
      goals.add(new Goal(s, Math.max(0, level - from), s.dan() - from));
      break;
    }
    int row = 0;
    for (MyGame g : games) row = g.won() ? row + 1 : g.outcome() < 0 ? 0 : row;
    List<Goal> roads = new ArrayList<>();
    first(roads, earned, row, new Seal[] {Seal.WINS_3, Seal.WINS_5, Seal.WINS_10}, 3, 5, 10);
    first(roads, earned, daysInARow, new Seal[] {Seal.DAYS_7, Seal.DAYS_30}, 7, 30);
    first(roads, earned, games.size(), new Seal[] {Seal.GAMES_100, Seal.GAMES_1000}, 100, 1000);
    roads.sort(Comparator.comparingDouble((Goal g) -> -g.share()));
    goals.addAll(roads);
    return List.copyOf(goals.subList(0, Math.min(most, goals.size())));
  }

  private static void first(
      List<Goal> goals, Collection<Seal> earned, int have, Seal[] seals, int... need) {
    for (int i = 0; i < seals.length; i++) {
      if (earned.contains(seals[i])) continue;
      goals.add(new Goal(seals[i], Math.min(have, need[i]), need[i]));
      return;
    }
  }
}
