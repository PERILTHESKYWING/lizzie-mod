package featurecat.lizzie.ghost;

import featurecat.lizzie.analysis.OpponentOdds;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.training.HumanSlPlaySettings;
import featurecat.lizzie.training.Reading;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;

/**
 * One position of a player's game played again by their ghost: how many points the player's move
 * cost, and how many the ghost's would cost on average, at every lambda it could read with.
 *
 * <p>The ghost thinks with one search and is judged by another, longer one. If it were judged by
 * its own search, every move it picks would look good, and it would come out stronger than it is.
 */
final class GhostTrial {
  private static final double[] LAMBDAS = GhostMatch.LAMBDAS;

  static final int JUDGE_VISITS = 300;

  /** With fewer visits a move's lead is little more than a first impression, so it is asked for. */
  private static final int LOOKED_AT = 12;

  private static final int LOOK_VISITS = 40;

  /** Moves the ghost plays less often than this are not worth a question of their own. */
  private static final double RARE = 0.03;

  /** A game is open while the winning chance is between this and its opposite. */
  private static final double OPEN = 0.03;

  /** A move that costs more than this says nothing more about strength. */
  private static final double MOST_LOST = 10;

  private final StudyEngine engine;
  private final StudyEngine.Job job;
  private final Ghost ghost;

  GhostTrial(StudyEngine engine, StudyEngine.Job job, Ghost ghost) {
    this.engine = engine;
    this.job = job;
    this.ghost = ghost;
  }

  /**
   * Tries one move.
   *
   * @param whole all moves of {@code game} as a question
   * @param move the number of the move, from 1
   * @return null when the position says nothing: the game is decided, or there is only one move
   */
  CompletableFuture<GhostSample> run(PlayedGame game, StudyQuery whole, int move) {
    StudyQuery position = whole.upTo(move - 1);
    HumanSlPlaySettings play = ghost.plays().play();
    CompletableFuture<JSONObject> thought =
        engine.askRaw(with(position.visits(play.maxVisits()), play), job);
    // The same search, longer, with KataGo's own favourite first and not the likeliest move.
    CompletableFuture<StudyAnswer> judged =
        engine.ask(
            with(position.visits(JUDGE_VISITS), play)
                .setting("maxVisits", JUDGE_VISITS)
                .setting("humanSLChosenMoveProp", 0.0),
            job);
    return judged
        .thenCombine(thought, (judge, answer) -> judge(game, position, move, judge, answer))
        .thenCompose(found -> found);
  }

  private static StudyQuery with(StudyQuery position, HumanSlPlaySettings play) {
    StudyQuery query = position.policy();
    for (Map.Entry<String, Object> each : play.searchOverrides().entrySet()) {
      query = query.setting(each.getKey(), each.getValue());
    }
    return query;
  }

  private CompletableFuture<GhostSample> judge(
      PlayedGame game, StudyQuery position, int move, StudyAnswer judge, JSONObject answer) {
    if (judge.moves().size() < 2 || judge.winrate() < OPEN || judge.winrate() > 1 - OPEN) {
      return CompletableFuture.completedFuture(null);
    }
    String played = name(game, move);
    Odds odds = odds(position, answer, game.moves()[move - 1]);
    Map<String, Double> costs = new HashMap<>();
    double best = judge.moves().get(0).lead();
    double worst = 0;
    for (StudyAnswer.Move each : judge.moves()) {
      if (each.visits() <= 0) continue;
      worst = Math.max(worst, best - each.lead());
      if (each.visits() >= LOOKED_AT || each == judge.moves().get(0)) {
        costs.put(key(each.move()), best - each.lead());
      }
    }
    List<CompletableFuture<Void>> looks = new ArrayList<>();
    for (String unsure : unsure(played, odds.ghost(), costs)) {
      looks.add(
          engine
              .ask(position.play(unsure).visits(LOOK_VISITS), job)
              .thenAccept(
                  after -> {
                    synchronized (costs) {
                      costs.put(unsure, best + after.lead());
                    }
                  }));
    }
    double rest = Math.max(0, worst);
    return CompletableFuture.allOf(looks.toArray(new CompletableFuture<?>[0]))
        .thenApply(
            looked -> {
              synchronized (costs) {
                return sample(game.id(), move, key(played), odds, costs, rest);
              }
            });
  }

  /** The moves whose cost matters and is not known yet. */
  private static List<String> unsure(
      String played, List<Map<String, Double>> ghost, Map<String, Double> costs) {
    Map<String, Double> most = new HashMap<>();
    most.put(key(played), 1.0);
    for (Map<String, Double> odds : ghost) odds.forEach((m, p) -> most.merge(m, p, Math::max));
    return most.entrySet().stream()
        .filter(e -> e.getValue() >= RARE && !costs.containsKey(e.getKey()))
        .map(Map.Entry::getKey)
        .toList();
  }

  private static GhostSample sample(
      String game, int move, String played, Odds odds, Map<String, Double> costs, double rest) {
    double[] lost = new double[LAMBDAS.length];
    boolean[] guessed = new boolean[LAMBDAS.length];
    for (int i = 0; i < lost.length; i++) {
      guessed[i] = played.equals(favourite(odds.ghost().get(i)));
      for (Map.Entry<String, Double> each : odds.ghost().get(i).entrySet()) {
        lost[i] += each.getValue() * Math.min(MOST_LOST, costs.getOrDefault(each.getKey(), rest));
      }
    }
    return new GhostSample(
        game,
        move,
        Math.min(MOST_LOST, costs.get(played)),
        lost,
        guessed,
        played.equals(favourite(odds.usual())));
  }

  private static String favourite(Map<String, Double> odds) {
    return odds.entrySet().stream()
        .max(Map.Entry.comparingByValue())
        .map(Map.Entry::getKey)
        .orElse("");
  }

  /**
   * How likely each move is.
   *
   * @param ghost at each of {@link #LAMBDAS}
   * @param usual for anyone of the ghost's rank, who plays without reading
   */
  private record Odds(List<Map<String, Double>> ghost, Map<String, Double> usual) {}

  /**
   * @param played the player's move, which the ghost must not know from having learnt the game
   */
  private Odds odds(StudyQuery position, JSONObject answer, int played) {
    GoPosition board = position.position();
    OpponentOdds odds =
        new OpponentOdds(
            answer,
            board.width(),
            board.height(),
            stones(board),
            position.blackToMove(),
            position.moveCount());
    HumanSlPlaySettings play = ghost.plays().play();
    HumanSlPlaySettings own = play.inStyle(new GhostStyle(ghost).forgetting(played));
    List<Map<String, Double>> each = new ArrayList<>();
    for (double lambda : LAMBDAS) each.add(odds.of(own.pikl(lambda)));
    return new Odds(each, odds.of(play.pikl(Reading.MOST)));
  }

  private static String name(PlayedGame game, int move) {
    return StudyQuery.name(game.moves()[move - 1], game.start().width(), game.start().height());
  }

  private static String key(String move) {
    return move.toUpperCase(Locale.ROOT);
  }

  /** The position as the coach's opponent reads it, column by column. */
  private static Stone[] stones(GoPosition board) {
    Stone[] stones = new Stone[board.width() * board.height()];
    for (int y = 0; y < board.height(); y++) {
      for (int x = 0; x < board.width(); x++) {
        byte colour = board.get(y * board.width() + x);
        stones[x * board.height() + y] =
            colour == GoPosition.BLACK
                ? Stone.BLACK
                : colour == GoPosition.WHITE ? Stone.WHITE : Stone.EMPTY;
      }
    }
    return stones;
  }
}
