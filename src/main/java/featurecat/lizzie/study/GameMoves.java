package featurecat.lizzie.study;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** The moves of the game on the board with what its analysis says about each. */
public final class GameMoves {
  /** A mistake gives away at least this many points. */
  public static final double MISTAKE = 2.0;

  /** With a win rate over this (or under its opposite) the game is decided and points idle. */
  static final double DECIDED = 0.97;

  /** At most this many mistakes of a game are studied, the biggest ones. */
  public static final int MOST_MISTAKES = 24;

  /** A move searched less than this says little about its worth. */
  private static final int LOOKED = 20;

  /**
   * A move and where it was played.
   *
   * @param before the position it was played in
   */
  public record Played(StudyMove move, BoardHistoryNode before) {}

  /** A candidate move with its score for the side to move. */
  private record Candidate(String move, int visits, double lead, double winrate) {}

  private GameMoves() {}

  /**
   * {@code side}'s analysed moves of the main line, in order; moves whose position was not analysed
   * are left out.
   *
   * @param query the engine question for a position of this game
   */
  public static List<Played> of(
      BoardHistoryNode root, boolean black, Function<BoardHistoryNode, StudyQuery> query) {
    List<Played> moves = new ArrayList<>();
    BoardHistoryNode before = root;
    while (before != null) {
      BoardHistoryNode after = before.next().orElse(null);
      if (after == null) break;
      BoardData data = before.getData();
      if (data.blackToPlay == black && after.getData().lastMove.isPresent()) {
        StudyMove move = move(before, after, query);
        if (move != null) moves.add(new Played(move, before));
      }
      before = after;
    }
    return moves;
  }

  /**
   * Whether {@code analysed}, what {@link #of} found of {@code side}'s moves, is less than half of
   * them: the engine looked at a position here and there, which says nothing about the game.
   */
  public static boolean isPartial(BoardHistoryNode root, boolean black, List<Played> analysed) {
    int played = 0;
    for (BoardHistoryNode at = root; at.next().isPresent(); at = at.next().get()) {
      boolean move = at.next().get().getData().lastMove.isPresent();
      if (move && at.getData().blackToPlay == black) played++;
    }
    return 2 * analysed.size() < played;
  }

  /** The mistakes among {@code moves}, in the order played. */
  public static List<Played> mistakes(List<Played> moves) {
    return moves.stream()
        .filter(p -> isMistake(p.move()))
        .sorted(Comparator.comparingDouble(p -> -p.move().pointsLost()))
        .limit(MOST_MISTAKES)
        .sorted(Comparator.comparingInt(p -> p.move().number()))
        .toList();
  }

  /** Whether the move gave points away while the game was still open. */
  public static boolean isMistake(StudyMove move) {
    double best = move.winrate();
    double after = best - move.winrateLost();
    return move.pointsLost() >= MISTAKE && after < DECIDED && best > 1 - DECIDED;
  }

  /**
   * What a move of an analysed game was worth, or null when the search saw nothing.
   *
   * @param before the answer about the position it was played in
   * @param after the answer about the position it led to
   * @param question the position it was played in
   */
  public static StudyMove judge(
      int number,
      boolean black,
      String played,
      StudyAnswer before,
      StudyAnswer after,
      StudyQuery question) {
    if (before == null || before.moves().isEmpty()) return null;
    List<Candidate> candidates =
        before.moves().stream()
            .map(m -> new Candidate(m.move(), m.visits(), m.lead(), m.winrate()))
            .toList();
    boolean known = after != null && after.visits() > 0;
    return judge(
        number,
        black,
        played,
        candidates,
        known ? -after.lead() : Double.NaN,
        known ? 1 - after.winrate() : Double.NaN,
        question);
  }

  /**
   * How the game stands.
   *
   * @param lead Black's lead in points
   * @param winrate Black's chance to win, from 0 to 1
   */
  public record Outlook(double lead, double winrate) {}

  /** How the game stands at {@code node}, or null when it was not analysed. */
  public static Outlook outlook(BoardHistoryNode node) {
    BoardData data = node.getData();
    if (!analysed(data)) return null;
    double lead = sideToMove(data.scoreMean, data.scoreMeanIsBlackPerspective, data.blackToPlay);
    double winrate = data.winrate / 100;
    return data.blackToPlay ? new Outlook(lead, winrate) : new Outlook(-lead, 1 - winrate);
  }

  /** The engine's move in the position of {@code node}, or null when it was not analysed. */
  public static String best(BoardHistoryNode node) {
    List<Candidate> candidates = candidates(node.getData());
    return candidates.isEmpty() ? null : candidates.get(0).move();
  }

  /** What the engine expects from the position of {@code node} on; empty when it is unknown. */
  public static List<String> line(BoardHistoryNode node) {
    List<MoveData> moves = node.getData().bestMoves;
    if (moves == null || !analysed(node.getData())) return List.of();
    return moves.stream()
        .filter(m -> m != null && m.variation != null)
        .min(Comparator.comparingInt(m -> m.order))
        .map(m -> List.copyOf(m.variation))
        .orElse(List.of());
  }

  private static StudyMove move(
      BoardHistoryNode before,
      BoardHistoryNode after,
      Function<BoardHistoryNode, StudyQuery> query) {
    BoardData data = before.getData();
    List<Candidate> candidates = candidates(data);
    if (candidates.isEmpty()) return null;
    int[] point = after.getData().lastMove.get();
    BoardData next = after.getData();
    boolean known = analysed(next);
    return judge(
        next.moveNumber,
        data.blackToPlay,
        Board.convertCoordinatesToName(point[0], point[1]),
        candidates,
        known
            ? -sideToMove(next.scoreMean, next.scoreMeanIsBlackPerspective, next.blackToPlay)
            : Double.NaN,
        known ? 1 - next.winrate / 100 : Double.NaN,
        query.apply(before));
  }

  /**
   * @param leadAfter the player's lead by the search of the next position, or NaN; it counts when
   *     the search before the move looked at the move too little
   */
  private static StudyMove judge(
      int number,
      boolean black,
      String played,
      List<Candidate> candidates,
      double leadAfter,
      double winrateAfter,
      StudyQuery question) {
    Candidate best = candidates.get(0);
    double lead = leadAfter;
    double winrate = winrateAfter;
    int enough = Math.max(LOOKED, best.visits() / 20);
    for (Candidate candidate : candidates) {
      if (candidate.move().equalsIgnoreCase(played) && candidate.visits() >= enough) {
        lead = candidate.lead();
        winrate = candidate.winrate();
      }
    }
    if (Double.isNaN(lead)) return null;
    List<StudyMove.Choice> choices = new ArrayList<>();
    for (Candidate candidate : candidates) {
      if (candidate != best && candidate.visits() < enough) continue;
      choices.add(
          new StudyMove.Choice(candidate.move(), Math.max(0, best.lead() - candidate.lead())));
    }
    return new StudyMove(
        number,
        black,
        played,
        best.move().equalsIgnoreCase(played) ? 0 : Math.max(0, best.lead() - lead),
        best.lead(),
        best.winrate(),
        Math.max(0, best.winrate() - winrate),
        choices,
        question);
  }

  private static boolean analysed(BoardData data) {
    return data.isKataData
        && data.getPlayouts() > 0
        && Double.isFinite(data.scoreMean)
        && Double.isFinite(data.winrate);
  }

  private static double sideToMove(double score, boolean blackPerspective, boolean blackToPlay) {
    return blackPerspective && !blackToPlay ? -score : score;
  }

  /** The searched moves of a position, best first. */
  private static List<Candidate> candidates(BoardData data) {
    if (!analysed(data)) return List.of();
    List<MoveData> searched = new ArrayList<>();
    if (data.bestMoves != null) searched.addAll(data.bestMoves);
    if (data.bestMovesOutOfRange != null) searched.addAll(data.bestMovesOutOfRange);
    Map<String, MoveData> unique = new LinkedHashMap<>();
    for (MoveData move : searched) {
      if (move == null || move.coordinate == null || !Double.isFinite(move.scoreMean)) continue;
      unique.putIfAbsent(move.coordinate.toUpperCase(Locale.ROOT), move);
    }
    return unique.values().stream()
        .sorted(Comparator.comparingInt(m -> m.order))
        .map(
            m ->
                new Candidate(
                    m.coordinate.toUpperCase(Locale.ROOT).replace("PASS", "pass"),
                    m.playouts,
                    sideToMove(m.scoreMean, m.scoreMeanIsBlackPerspective, data.blackToPlay),
                    m.winrate / 100))
        .toList();
  }
}
