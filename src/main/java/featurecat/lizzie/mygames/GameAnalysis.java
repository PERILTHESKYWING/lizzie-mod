package featurecat.lizzie.mygames;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/**
 * A whole game searched a little at every position, with nobody waiting for it: only a few
 * positions at a time, so that a question of the study tools still gets its turn, and none while
 * the engine is wanted elsewhere.
 */
final class GameAnalysis {
  static final int VISITS = 120;

  /** So many positions are asked about at once; the study engine takes twice as many. */
  static final int AT_ONCE = 6;

  private static final long HELD_MILLIS = 3000;

  private final PlayedGame game;
  private final StudyQuery whole;
  private final StudyAnswer[] answers;

  GameAnalysis(PlayedGame game) {
    this.game = game;
    this.whole = whole(game);
    this.answers = new StudyAnswer[game.length() + 1];
  }

  /** All moves of the game as a question; {@link StudyQuery#upTo} gives each position. */
  private static StudyQuery whole(PlayedGame game) {
    GameMetadata info = game.info();
    boolean japanese = info.rules().toLowerCase(Locale.ROOT).startsWith("j");
    org.json.JSONObject request =
        StudyQuery.of(game.start(), japanese ? "japanese" : "chinese", game.komi(7.5)).json();
    org.json.JSONArray moves = new org.json.JSONArray();
    int width = game.start().width();
    int height = game.start().height();
    for (int i = 0; i < game.length(); i++) {
      moves.put(
          new org.json.JSONArray()
              .put(game.black()[i] ? "B" : "W")
              .put(StudyQuery.name(game.moves()[i], width, height)));
    }
    return StudyQuery.of(request.put("moves", moves));
  }

  /**
   * Searches every position.
   *
   * @param held whether the engine is wanted elsewhere for now
   * @param progress hears the share that is done, on the engine's threads
   */
  CompletableFuture<Void> run(
      StudyEngine engine, StudyEngine.Job job, BooleanSupplier held, DoubleConsumer progress) {
    AtomicInteger next = new AtomicInteger();
    AtomicInteger done = new AtomicInteger();
    List<CompletableFuture<Void>> lanes = new ArrayList<>();
    for (int i = 0; i < AT_ONCE; i++) {
      lanes.add(
          lane(
              engine,
              job,
              held,
              next,
              () -> progress.accept(done.incrementAndGet() / (double) answers.length)));
    }
    return CompletableFuture.allOf(lanes.toArray(new CompletableFuture<?>[0]));
  }

  private CompletableFuture<Void> lane(
      StudyEngine engine,
      StudyEngine.Job job,
      BooleanSupplier held,
      AtomicInteger next,
      Runnable answered) {
    if (held.getAsBoolean() && !job.isCancelled()) {
      Executor later = CompletableFuture.delayedExecutor(HELD_MILLIS, TimeUnit.MILLISECONDS);
      return CompletableFuture.runAsync(() -> {}, later)
          .thenCompose(waited -> lane(engine, job, held, next, answered));
    }
    int moves = next.getAndIncrement();
    if (moves >= answers.length) return CompletableFuture.completedFuture(null);
    return engine
        .ask(whole.upTo(moves).visits(VISITS), job)
        .thenCompose(
            answer -> {
              answers[moves] = answer;
              answered.run();
              return lane(engine, job, held, next, answered);
            });
  }

  /** What {@code black}'s moves were worth; the same measure as for a game on the board. */
  List<StudyMove> moves(boolean black) {
    List<StudyMove> moves = new ArrayList<>();
    for (int i = 0; i < game.length(); i++) {
      if (game.black()[i] != black || game.moves()[i] == GoPosition.PASS) continue;
      String played = StudyQuery.name(game.moves()[i], game.start().width(), game.start().height());
      StudyMove move =
          GameMoves.judge(i + 1, black, played, answers[i], answers[i + 1], whole.upTo(i));
      if (move != null) moves.add(move);
    }
    return moves;
  }

  /** The record with every position's analysis in it, the way the board saves its own. */
  String record(String sgf) {
    SgfReader.Node root = SgfReader.parse(sgf).get(0);
    SgfReader.Node node = root;
    SgfReader.Node start = root;
    int moves = 0;
    while (node != null && moves <= game.length()) {
      if (node.has("B") || node.has("W")) write(node, answers[++moves]);
      else if (moves == 0) start = node;
      if (moves == game.length()) break;
      node = node.children().isEmpty() ? null : node.children().get(0);
    }
    write(start, answers[0]);
    return root.toMainLineSgf();
  }

  private static void write(SgfReader.Node node, StudyAnswer answer) {
    if (answer == null || answer.moves().isEmpty() || node.has("LZ")) return;
    StringBuilder text = new StringBuilder();
    text.append(
        String.format(
            Locale.ROOT,
            "KataGo %.2f %d %.2f 0.0 0.0\n",
            100 - 100 * answer.winrate(),
            answer.visits(),
            answer.lead()));
    int order = 0;
    for (StudyAnswer.Move move : answer.moves()) {
      if (order > 0) text.append(" info ");
      text.append(
          String.format(
              Locale.ROOT,
              "move %s visits %d winrate %d scoreMean %.2f prior %d order %d pv %s",
              move.move(),
              move.visits(),
              Math.round(10000 * move.winrate()),
              move.lead(),
              Math.round(10000 * move.prior()),
              order++,
              String.join(" ", move.line())));
    }
    node.add("LZ", text.toString());
  }
}
