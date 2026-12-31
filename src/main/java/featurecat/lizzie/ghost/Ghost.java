package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.HumanView;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.PlayStrength;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A player's ghost: it plays what players of their rank play, leaning to what this one does, and
 * reads as far as it takes to lose as many points as they do.
 *
 * @param name whose it is, or "" for the user's own
 * @param rank what the records call them
 * @param professional whether they are stronger than any amateur rank
 * @param games what it learnt from, newest first
 * @param plays whose moves it thinks of; a rank lower than {@code rank} when the player is weaker
 *     than that
 * @param match how strong the player was found to be
 */
public record Ghost(
    String name,
    StudyRank rank,
    boolean professional,
    PlayerHabits habits,
    List<Learnt> games,
    PlayStrength plays,
    GhostMatch match) {
  /** With fewer games than this there is nothing to know. */
  public static final int ENOUGH = 5;

  /** A game of the player's, who had Black or White. */
  public record Learnt(PlayedGame game, boolean black) {}

  public Ghost(String name, StudyRank rank, boolean professional, PlayerHabits habits) {
    this(name, rank, professional, habits, List.of());
  }

  Ghost(
      String name, StudyRank rank, boolean professional, PlayerHabits habits, List<Learnt> games) {
    this(
        name,
        rank,
        professional,
        habits,
        List.copyOf(games),
        professional
            ? PlayStrength.ofProfessional()
            : PlayStrength.ofRank(rank.isDan() ? rank.number() : 1 - rank.number()),
        new GhostMatch(List.of()));
  }

  /** The same ghost after more of its player's moves were looked at. */
  Ghost measured(GhostMatch value) {
    return new Ghost(name, rank, professional, habits, games, plays, value);
  }

  /** The ghost that thinks of the moves of the next lower rank, or null when there is none. */
  Ghost weaker() {
    PlayStrength lower = plays.lower();
    if (lower.profile().equals(plays.profile())) return null;
    return new Ghost(name, rank, professional, habits, games, lower, new GhostMatch(List.of()));
  }

  /** The rank whose moves it thinks of; for a professional the highest there is. */
  public StudyRank level() {
    int dan = plays.rank();
    return dan > 0 ? StudyRank.dan(dan) : StudyRank.kyu(1 - dan);
  }

  /** The human network's profile whose moves it thinks of. */
  public String profile() {
    return plays.profile();
  }

  /** As strong as the player, or as their rank while that is not known. */
  public PlayStrength strength() {
    return strength(0);
  }

  /** So many ranks stronger than the player. */
  public PlayStrength strength(int above) {
    return plays.reading(match.reading(above));
  }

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
