package featurecat.lizzie.rating;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Pools rated games by player. 涨棋网 grades each game ("played at about 5 dan this game"); a player's
 * strength is their level now as {@link SkillModel} works it out from those grades, the same as in
 * the Progress window.
 */
public final class PlayerRatings {
  /** A side counts as AI-like at the strength dialog's own mark. */
  public static final double AI_LIKE = 0.70;

  /** Games the "ten games ago" figure looks back, and how many a player needs to have it. */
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

  /**
   * One game from one player's side.
   *
   * @param shown the level they played it at
   * @param level the player's level around that day, from all their games
   */
  public record Performance(
      Game game,
      boolean black,
      String opponent,
      GameRating.Side side,
      int outcome,
      double shown,
      double level) {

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
   * @param strength their level now
   * @param margin how far it can be off (one standard deviation)
   * @param low lower quartile of the levels they played at
   * @param high upper quartile
   * @param earlier their level before the last {@link #RECENT_GAMES} games, NaN under {@link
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
      double earlier,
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
    UnaryOperator<String> who = remembered(directory);
    return of(games, directory, LibraryLevels.of(games, who), who);
  }

  /**
   * @param tracks the levels of the same games, when they are known already
   */
  public static Table of(
      List<Game> games, PlayerDirectory directory, Map<String, SkillTrack> tracks) {
    return of(games, directory, tracks, remembered(directory));
  }

  /** The same names come up again and again, and reading one takes a while. */
  private static UnaryOperator<String> remembered(PlayerDirectory directory) {
    Map<String, String> ids = new HashMap<>();
    return name -> ids.computeIfAbsent(name, directory::id);
  }

  private static Table of(
      List<Game> games,
      PlayerDirectory directory,
      Map<String, SkillTrack> tracks,
      UnaryOperator<String> who) {
    Map<Integer, Game> byId = new HashMap<>();
    Map<String, Map<String, Integer>> spellings = new HashMap<>();
    List<Game> samePlayer = new ArrayList<>();
    for (Game g : games) {
      String b = who.apply(g.black());
      String w = who.apply(g.white());
      if (!b.isEmpty() && b.equals(w)) {
        samePlayer.add(g);
        continue;
      }
      byId.put(g.id(), g);
      if (g.rating().black().counts()) spelling(spellings, b, g.black());
      if (g.rating().white().counts()) spelling(spellings, w, g.white());
    }
    List<Player> players = new ArrayList<>();
    tracks.forEach(
        (id, track) -> {
          List<Performance> played = new ArrayList<>();
          for (SkillTrack.Point p : track.points()) {
            played.add(performance(byId.get(p.gameId()), p, id, who));
          }
          players.add(player(id, track, played, spellings.get(id), directory));
        });
    players.sort(
        Comparator.comparingInt((Player p) -> -p.games().size())
            .thenComparing(p -> -p.strength())
            .thenComparing(Player::name));
    return new Table(players, samePlayer);
  }

  private static void spelling(Map<String, Map<String, Integer>> all, String id, String name) {
    all.computeIfAbsent(id, k -> new LinkedHashMap<>()).merge(name.trim(), 1, Integer::sum);
  }

  private static Performance performance(
      Game g, SkillTrack.Point p, String id, UnaryOperator<String> who) {
    boolean black = who.apply(g.black()).equals(id);
    int outcome = outcome(g.result());
    return new Performance(
        g,
        black,
        black ? g.white() : g.black(),
        black ? g.rating().black() : g.rating().white(),
        black ? outcome : -outcome,
        p.shown(),
        p.hindsight());
  }

  private static Player player(
      String id,
      SkillTrack track,
      List<Performance> games,
      Map<String, Integer> spellings,
      PlayerDirectory directory) {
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
      levels.add(p.shown());
      if (!p.declared().isEmpty()) declared = p.declared();
      firstChoice += p.side().firstChoice();
      if (p.outcome() > 0) wins++;
      if (p.outcome() < 0) losses++;
      if (p.aiLike()) aiLike++;
      if (p.game().partial()) partial++;
    }
    int n = games.size();
    return new Player(
        id,
        name,
        names,
        List.copyOf(games),
        track.level(),
        track.unsure(),
        quantile(levels, 0.25),
        quantile(levels, 0.75),
        n >= RECENT_MIN_GAMES ? games.get(n - 1 - RECENT_GAMES).level() : Double.NaN,
        declared,
        firstChoice / n,
        wins,
        losses,
        aiLike,
        partial);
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
