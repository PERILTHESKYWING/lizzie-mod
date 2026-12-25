package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameStory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Finds the first time each {@link Seal} was earned in a player's games. */
final class SealRules {
  /** Games before the level is settled, and games in a row it stays at a dan to be called one. */
  static final int SETTLED_GAMES = 5;

  static final double SETTLED_SD = 1.0;

  /** Games before a best level means anything. */
  static final int PEAK_GAMES = 30;

  static final double COMEBACK = 0.10;

  /** Points a clean game never loses with one move, over at least this many own moves. */
  static final double CLEAN_LOSS = 4;

  static final int CLEAN_MOVES = 60;

  /**
   * @param day when, or null when the record has no date
   * @param gameId the game it was earned in, or -1
   */
  record Earned(Seal seal, LocalDate day, int gameId) {}

  private SealRules() {}

  /**
   * @param doubt how far the engine may read this player too high, for games without any rank
   */
  static Map<Seal, Earned> of(List<MyGame> games, Collection<LocalDate> trained, double doubt) {
    Map<Seal, Earned> found = new EnumMap<>(Seal.class);
    int row = 0;
    double best = Double.NEGATIVE_INFINITY;
    int n = 0;
    for (MyGame g : games) {
      n++;
      if (n >= SETTLED_GAMES && g.sd() <= SETTLED_SD) {
        // one lucky evening does not make a dan: the level has to stay there
        double held = Double.POSITIVE_INFINITY;
        for (MyGame m : games.subList(n - SETTLED_GAMES, n)) held = Math.min(held, m.after());
        for (Seal s : Seal.values()) if (s.dan() > 0 && held - doubt >= s.dan()) earn(found, s, g);
      }
      if (n > PEAK_GAMES && g.after() > best + 0.05) earn(found, Seal.PEAK, g);
      if (n >= SETTLED_GAMES) best = Math.max(best, g.after());
      if (g.shown() >= 9 && g.side().rank() >= 9) earn(found, Seal.NINE, g);
      if (g.won()) {
        row++;
        if (row >= 3) earn(found, Seal.WINS_3, g);
        if (row >= 5) earn(found, Seal.WINS_5, g);
        if (row >= 10) earn(found, Seal.WINS_10, g);
        double above = g.opponentGames() >= 3 ? g.opponentLevel() - g.before() : Double.NaN;
        if (above >= 1) earn(found, Seal.STRONGER, g);
        if (above >= 2.5) earn(found, Seal.DRAGON, g);
        if (half(g.result())) earn(found, Seal.HALF_POINT, g);
        story(found, g);
      } else if (g.outcome() < 0) {
        row = 0;
      }
      if (n >= 100) earn(found, Seal.GAMES_100, g);
      if (n >= 1000) earn(found, Seal.GAMES_1000, g);
    }
    TreeSet<LocalDate> days = new TreeSet<>(trained);
    for (MyGame g : games) if (g.day() != null) days.add(g.day());
    row(found, days, 7, Seal.DAYS_7);
    row(found, days, 30, Seal.DAYS_30);
    return found;
  }

  private static void story(Map<Seal, Earned> found, MyGame g) {
    GameStory story = g.rating().story();
    if (story == null) return;
    // the whole game was judged, so its end is known too
    boolean whole = story.moves() == g.rating().totalMoves();
    if (story.lowest(g.black()) <= COMEBACK) earn(found, Seal.COMEBACK, g);
    double worst = 0;
    int own = 0;
    for (int i = 1; i <= story.moves(); i++) {
      double loss = story.loss(i);
      if (Double.isNaN(loss) || !mine(g, i)) continue;
      own++;
      worst = Math.max(worst, loss);
    }
    if (whole && own >= CLEAN_MOVES && worst < CLEAN_LOSS) earn(found, Seal.CLEAN, g);
    if (whole && ledAllTheWay(story, g.black())) earn(found, Seal.WIRE, g);
  }

  private static boolean mine(MyGame g, int move) {
    // records without handicap start with Black
    return (move % 2 == 1) == g.black();
  }

  /** From move 30 on the player was never behind, in a game of at least 120 moves. */
  private static boolean ledAllTheWay(GameStory story, boolean black) {
    if (story.moves() < 120) return false;
    for (int i = 30; i <= story.moves(); i++) {
      double w = story.winrate(black, i);
      if (!Double.isNaN(w) && w < 0.5) return false;
    }
    return true;
  }

  /** Won by half a point, or by a quarter of a stone in Chinese counting. */
  static boolean half(String result) {
    if (result == null) return false;
    String r = result.trim().toUpperCase(java.util.Locale.ROOT);
    return r.matches("[BW]\\+0?\\.(5|50|25)") || r.contains("半目") || r.contains("1/4子");
  }

  private static void row(Map<Seal, Earned> found, TreeSet<LocalDate> days, int length, Seal seal) {
    List<LocalDate> seen = new ArrayList<>();
    for (LocalDate d : days) {
      seen.add(d);
      if (seen.size() < length) continue;
      if (Streak.of(seen.subList(Math.max(0, seen.size() - 2 * length), seen.size()), d).days()
          >= length) {
        found.putIfAbsent(seal, new Earned(seal, d, -1));
        return;
      }
    }
  }

  private static void earn(Map<Seal, Earned> found, Seal seal, MyGame g) {
    found.putIfAbsent(seal, new Earned(seal, g.day(), g.id()));
  }
}
