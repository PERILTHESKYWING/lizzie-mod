package featurecat.lizzie.rating;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pools rated games by player. A player's strength is the level their games were played at, as 涨棋网
 * grades each game ("played at about 5 dan this game"), averaged over their games with the best and
 * worst tenth set aside once there are ten or more, so one collapse or one easy win does not move
 * it.
 */
public final class PlayerRatings {
  /** A side counts as AI-like at the strength dialog's own mark. */
  public static final double AI_LIKE = 0.70;

  /** Games behind the "recent" figure, and the games a player needs before it is shown. */
  public static final int RECENT_GAMES = 10;

  public static final int RECENT_MIN_GAMES = 15;

  /**
   * A rated game and who played it.
   *
   * @param blackRank Black's rank as the record gives it (BR), "" when it has none
   * @param partial only the start of the game was kept (Fox imports of the first 100 moves)
   */
  public record Game(
      int id,
      String date,
      String black,
      String white,
      String blackRank,
      String whiteRank,
      String result,
      boolean partial,
      GameRating rating) {}

  /** One game from one player's side. */
  public record Performance(
      Game game, boolean black, String opponent, GameRating.Side side, int outcome) {
    public double rank() {
      return side.rank();
    }

    public boolean aiLike() {
      return side.aiLikeness() >= AI_LIKE;
    }

    /** The player's rank as the record gives it, "" when it has none. */
    public String declared() {
      String rank = black ? game.blackRank() : game.whiteRank();
      return rank == null ? "" : rank.trim();
    }
  }

  /**
   * One player's pooled games, newest last.
   *
   * @param strength trimmed mean level, NaN without games
   * @param margin standard error of the mean, NaN under three games
   * @param low lower quartile of the levels
   * @param high upper quartile
   * @param recent mean level of the last {@link #RECENT_GAMES} games, NaN under {@link
   *     #RECENT_MIN_GAMES}
   * @param declared the rank the records gave the player last, "" when none gave one
   */
  public record Player(
      String id,
      String name,
      List<String> names,
      List<Performance> games,
      double strength,
      double margin,
      double low,
      double high,
      double recent,
      String declared,
      double firstChoice,
      int wins,
      int losses,
      int aiLike,
      int partial) {}

  /**
   * The players, most games first, and the games left out because both sides are one player (a name
   * list that joins two different people).
   */
  public record Table(List<Player> players, List<Game> samePlayerGames) {}

  private PlayerRatings() {}

  public static Table of(List<Game> games, PlayerDirectory directory) {
    Map<String, List<Performance>> byPlayer = new LinkedHashMap<>();
    Map<String, Map<String, Integer>> spellings = new HashMap<>();
    List<Game> samePlayer = new ArrayList<>();
    for (Game g : games) {
      String b = directory.id(g.black());
      String w = directory.id(g.white());
      if (!b.isEmpty() && b.equals(w)) {
        samePlayer.add(g);
        continue;
      }
      int blackOutcome = outcome(g.result());
      add(
          byPlayer,
          spellings,
          b,
          g.black(),
          new Performance(g, true, g.white(), g.rating().black(), blackOutcome));
      add(
          byPlayer,
          spellings,
          w,
          g.white(),
          new Performance(g, false, g.black(), g.rating().white(), -blackOutcome));
    }
    List<Player> players = new ArrayList<>();
    for (Map.Entry<String, List<Performance>> e : byPlayer.entrySet()) {
      players.add(player(e.getKey(), e.getValue(), spellings.get(e.getKey()), directory));
    }
    players.sort(
        Comparator.comparingInt((Player p) -> -p.games().size())
            .thenComparing(p -> -(Double.isNaN(p.strength()) ? -99 : p.strength()))
            .thenComparing(Player::name));
    return new Table(players, samePlayer);
  }

  private static void add(
      Map<String, List<Performance>> byPlayer,
      Map<String, Map<String, Integer>> spellings,
      String id,
      String name,
      Performance p) {
    if (id.isEmpty() || !p.side().counts()) return;
    byPlayer.computeIfAbsent(id, k -> new ArrayList<>()).add(p);
    spellings.computeIfAbsent(id, k -> new LinkedHashMap<>()).merge(name.trim(), 1, Integer::sum);
  }

  private static Player player(
      String id,
      List<Performance> games,
      Map<String, Integer> spellings,
      PlayerDirectory directory) {
    games.sort(Comparator.comparing((Performance p) -> dateKey(p.game().date())));
    List<String> names = new ArrayList<>(spellings.keySet());
    names.sort(Comparator.comparingInt((String n) -> -spellings.get(n)));
    String preferred = directory.preferredName(id);
    String name = preferred.isEmpty() ? names.get(0) : preferred;
    List<Double> levels = new ArrayList<>();
    double firstChoice = 0;
    int wins = 0;
    int losses = 0;
    int aiLike = 0;
    int partial = 0;
    String declared = "";
    for (Performance p : games) {
      levels.add(p.rank());
      if (!p.declared().isEmpty()) declared = p.declared();
      firstChoice += p.side().firstChoice();
      if (p.outcome() > 0) wins++;
      if (p.outcome() < 0) losses++;
      if (p.aiLike()) aiLike++;
      if (p.game().partial()) partial++;
    }
    List<Double> recent = new ArrayList<>();
    for (int i = Math.max(0, games.size() - RECENT_GAMES); i < games.size(); i++) {
      recent.add(games.get(i).rank());
    }
    return new Player(
        id,
        name,
        names,
        List.copyOf(games),
        trimmedMean(levels),
        margin(levels),
        quantile(levels, 0.25),
        quantile(levels, 0.75),
        games.size() >= RECENT_MIN_GAMES ? mean(recent) : Double.NaN,
        declared,
        firstChoice / games.size(),
        wins,
        losses,
        aiLike,
        partial);
  }

  /** The mean without the highest and lowest tenth (none under ten values). */
  static double trimmedMean(List<Double> values) {
    if (values.isEmpty()) return Double.NaN;
    List<Double> sorted = new ArrayList<>(values);
    Collections.sort(sorted);
    int cut = sorted.size() / 10;
    return mean(sorted.subList(cut, sorted.size() - cut));
  }

  static double margin(List<Double> values) {
    int n = values.size();
    if (n < 3) return Double.NaN;
    double mean = mean(values);
    double sum = 0;
    for (double v : values) sum += (v - mean) * (v - mean);
    return Math.sqrt(sum / (n - 1)) / Math.sqrt(n);
  }

  static double quantile(List<Double> values, double q) {
    if (values.isEmpty()) return Double.NaN;
    List<Double> sorted = new ArrayList<>(values);
    Collections.sort(sorted);
    double at = q * (sorted.size() - 1);
    int lo = (int) Math.floor(at);
    int hi = (int) Math.ceil(at);
    return sorted.get(lo) + (sorted.get(hi) - sorted.get(lo)) * (at - lo);
  }

  private static double mean(List<Double> values) {
    if (values.isEmpty()) return Double.NaN;
    double sum = 0;
    for (double v : values) sum += v;
    return sum / values.size();
  }

  /** 1 when Black won, -1 when White won, 0 for a draw or an unknown result. */
  public static int outcome(String result) {
    String r = result == null ? "" : result.trim().toUpperCase(Locale.ROOT);
    if (r.startsWith("B+") || r.startsWith("黑") && r.contains("胜")) return 1;
    if (r.startsWith("W+") || r.startsWith("白") && r.contains("胜")) return -1;
    return 0;
  }

  /** A sortable form of an SGF date ("2025-03-04", "2025/3/4 20:15", "2025-03-04,05"). */
  public static String dateKey(String date) {
    if (date == null) return "";
    StringBuilder key = new StringBuilder();
    int field = 0;
    for (String part : date.split("[^0-9]+")) {
      if (part.isEmpty()) continue;
      if (field == 0 && part.length() == 8) return part; // 20250304
      if (field == 0 && part.length() != 4) return "";
      String two = part.length() > 2 ? part.substring(part.length() - 2) : part;
      key.append(field == 0 ? part : two.length() == 1 ? "0" + two : two);
      if (++field == 3) break;
    }
    return key.toString();
  }
}
