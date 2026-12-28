package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.AnalysedGame;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.PuzzleFinder;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntFunction;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds the rivals: the opponents of games the player lost, each on the board as it stood shortly
 * before the game slipped away for good. As long as there is none, somebody else's famous game is
 * played again.
 */
public final class RivalFinder {
  /** A game is open while the player's lead and their odds to win are in these bounds. */
  private static final double LEAST_LEAD = -8;

  private static final double LEAST_ODDS = 0.15;

  /** ... and still a fight for the player to win while they are not above these. */
  private static final double MOST_LEAD = 15;

  private static final double MOST_ODDS = 0.95;

  /**
   * The fight starts so many moves before the one that lost the game, or it would give that away.
   */
  private static final int BEFORE = 4;

  private static final int EARLIEST = 16;

  /** After so many moves nothing is left to fight for. */
  private static final int LATEST = 200;

  /** What a move must give away for a close game to have been lost there. */
  private static final double SLIP = 1.5;

  /** How long KataGo looks at each position of a game nobody has analysed yet. */
  private static final int GLANCE = 20;

  /** So many such games are looked at for one fight. */
  private static final int TRIES = 3;

  private static final Logger LOG = LoggerFactory.getLogger(RivalFinder.class);

  /**
   * Somebody the player lost to.
   *
   * @param rank as the record has it, or ""
   * @param date the day of the game, or null
   * @param lostAt the number of the move that lost it
   * @param beaten whether the player has won the fight since
   */
  public record Rival(
      Challenge challenge,
      String opponent,
      String rank,
      LocalDate date,
      int lostAt,
      boolean beaten) {}

  /**
   * Where a game was lost.
   *
   * @param start the moves that were played when the fight starts
   * @param lostAt the number of the move that lost it
   */
  record Turning(int start, int lostAt) {}

  private final MyGames games;
  private final StudyEngine engine;

  /** Each game is only read once. */
  private final Map<String, Optional<Turning>> known = new HashMap<>();

  /**
   * @param engine looks at lost games that were not analysed; null where that takes too long
   */
  public RivalFinder(MyGames games, StudyEngine engine) {
    this.games = games;
    this.engine = engine;
  }

  /**
   * Everybody the player lost to in a game that is analysed, the last one first.
   *
   * @param level the rank of the mountain: rivals play like everybody there
   * @param answers all of the player's answers
   */
  public CompletableFuture<List<Rival>> all(int level, List<AnswerLog.Answer> answers) {
    Set<String> beaten = beaten(answers);
    return CompletableFuture.supplyAsync(
        () -> {
          List<Rival> rivals = new ArrayList<>();
          for (MyGame game : games.games()) {
            if (game.state() != MyGame.State.READY || game.result() != MyGame.Result.LOST) continue;
            Rival rival = rival(game, level, beaten);
            if (rival != null) rivals.add(rival);
          }
          return rivals;
        });
  }

  /**
   * The next rival: of the player's own lost games the newest that is not settled yet, or one of a
   * famous game.
   *
   * @return empty only when all of them are settled
   */
  public CompletableFuture<Optional<Rival>> next(
      int level, List<AnswerLog.Answer> answers, StudyEngine.Job job) {
    Set<String> beaten = beaten(answers);
    return all(level, answers)
        .thenCompose(
            all -> {
              Optional<Rival> open = all.stream().filter(r -> !r.beaten()).findFirst();
              if (open.isPresent()) return CompletableFuture.completedFuture(open);
              List<MyGame> older =
                  games.all().stream()
                      .filter(g -> g.state() == MyGame.State.OLDER)
                      .filter(g -> g.result() == MyGame.Result.LOST && !beaten.contains(g.id()))
                      .toList();
              return look(older, 0, level, beaten, job)
                  .exceptionally(failure -> Optional.empty())
                  .thenApply(found -> found.or(() -> famous(level, beaten)));
            });
  }

  /** The games the player has settled, by their ids. */
  private static Set<String> beaten(List<AnswerLog.Answer> answers) {
    Set<String> beaten = new HashSet<>();
    String begins = Boss.RIVAL.id() + ":";
    for (AnswerLog.Answer answer : answers) {
      if (!answer.kind().equals(Fight.KIND) || !answer.ok()) continue;
      if (!answer.game().startsWith(begins)) continue;
      // The number of moves is left out: phone and computer may see the turning point elsewhere.
      beaten.add(answer.game().substring(begins.length(), answer.game().lastIndexOf(':')));
    }
    return beaten;
  }

  private Rival rival(MyGame game, int level, Set<String> beaten) {
    try {
      Optional<Turning> turning;
      synchronized (known) {
        turning = known.get(game.id());
      }
      PlayedGame played = null;
      if (turning == null) {
        AnalysedGame analysed = games.analysed(game);
        if (analysed == null) return null;
        played = analysed.game();
        turning = turning(played, game.black(), analysed::at);
        keep(game, turning);
      }
      if (turning.isEmpty()) return null;
      if (played == null) played = games.played(game);
      return rival(game, played, turning.get(), level, beaten.contains(game.id()));
    } catch (IOException e) {
      LOG.warn("The game {} is left out of the rivals", game.id(), e);
      return null;
    }
  }

  private void keep(MyGame game, Optional<Turning> turning) {
    synchronized (known) {
      known.put(game.id(), turning);
    }
  }

  private static Rival rival(
      MyGame game, PlayedGame played, Turning turning, int level, boolean beaten) {
    return new Rival(
        challenge(played, game.black(), turning, level, true),
        game.opponent(),
        game.rank(),
        game.date(),
        turning.lostAt(),
        beaten);
  }

  /** Lets KataGo look at the older games one after the other until one of them was a fight. */
  private CompletableFuture<Optional<Rival>> look(
      List<MyGame> older, int tried, int level, Set<String> beaten, StudyEngine.Job job) {
    if (engine == null || tried >= Math.min(TRIES, older.size())) {
      return CompletableFuture.completedFuture(Optional.empty());
    }
    MyGame game = older.get(tried);
    PlayedGame played;
    try {
      played = games.played(game);
    } catch (IOException e) {
      LOG.warn("The game {} is left out of the rivals", game.id(), e);
      return look(older, tried + 1, level, beaten, job);
    }
    CompletableFuture<Optional<Turning>> asked;
    synchronized (known) {
      Optional<Turning> before = known.get(game.id());
      asked =
          before != null
              ? CompletableFuture.completedFuture(before)
              : turning(engine, played, game.black(), GLANCE, job);
    }
    return asked.thenCompose(
        turning -> {
          keep(game, turning);
          if (turning.isEmpty()) return look(older, tried + 1, level, beaten, job);
          return CompletableFuture.completedFuture(
              Optional.of(rival(game, played, turning.get(), level, false)));
        });
  }

  /** Asks KataGo where the game was lost. */
  static CompletableFuture<Optional<Turning>> turning(
      StudyEngine engine, PlayedGame game, boolean black, int visits, StudyEngine.Job job) {
    Map<Integer, CompletableFuture<StudyAnswer>> asked = new HashMap<>();
    for (int moves = 0; moves < game.length(); moves++) {
      if (game.black()[moves] != black || moves < EARLIEST - BEFORE) continue;
      asked.put(moves, engine.ask(PuzzleFinder.open(game, moves).query().visits(visits), job));
    }
    return CompletableFuture.allOf(asked.values().toArray(new CompletableFuture<?>[0]))
        .thenApply(
            all ->
                turning(
                    game,
                    black,
                    moves -> asked.containsKey(moves) ? asked.get(moves).join() : null));
  }

  /**
   * Finds the last of the player's turns where the game was still open; after it, it never was
   * again. A close game that was only decided when it was nearly over was lost by the last real
   * mistake before.
   *
   * @param said what KataGo said after so many moves, for the side to move; null when nobody asked
   * @return empty when the game was thrown away from far ahead, or was never open
   */
  static Optional<Turning> turning(PlayedGame game, boolean black, IntFunction<StudyAnswer> said) {
    int last = -1;
    int slip = -1;
    double before = Double.NaN;
    int turn = -1;
    for (int moves = EARLIEST; moves < game.length(); moves++) {
      if (game.black()[moves] != black) continue;
      StudyAnswer answer = said.apply(moves);
      if (answer == null) continue;
      if (turn >= 0 && turn <= LATEST && isFight(said.apply(turn))) {
        if (before - answer.bestLead() >= SLIP) slip = turn;
      }
      if (answer.bestLead() >= LEAST_LEAD && answer.bestWinrate() >= LEAST_ODDS) last = moves;
      before = answer.bestLead();
      turn = moves;
    }
    if (last > LATEST) last = slip;
    if (last < 0 || !isFight(said.apply(last))) return Optional.empty();
    int start = last;
    for (int moves = last - 1; moves >= Math.max(EARLIEST, last - BEFORE); moves--) {
      if (game.black()[moves] == black && isFight(said.apply(moves))) start = moves;
    }
    return Optional.of(new Turning(start, last + 1));
  }

  private static boolean isFight(StudyAnswer answer) {
    if (answer == null) return false;
    double lead = answer.bestLead();
    double odds = answer.bestWinrate();
    return lead >= LEAST_LEAD && lead <= MOST_LEAD && odds >= LEAST_ODDS && odds <= MOST_ODDS;
  }

  static Challenge challenge(
      PlayedGame game, boolean black, Turning turning, int level, boolean own) {
    PlayedGame start = PuzzleFinder.open(game, turning.start()).game();
    boolean japanese = game.info().rules().toLowerCase(java.util.Locale.ROOT).startsWith("j");
    return new Challenge(
        Boss.RIVAL, start, black, black, Set.of(), game.komi(7.5), japanese, level, 0, own);
  }

  /** A game of Shusaku's time, for players who have not lost one of their own yet. */
  private static Optional<Rival> famous(int level, Set<String> beaten) {
    List<Rival> all = famous(level);
    return all.stream()
        .filter(r -> !beaten.contains(r.challenge().game().id()))
        .findFirst()
        .or(() -> all.stream().findFirst());
  }

  /** One JSON object per line: a {@link Challenge} and "lostAt". */
  static List<Rival> famous(int level) {
    List<Rival> rivals = new ArrayList<>();
    try (InputStream in = RivalFinder.class.getResourceAsStream("/boss/rematches.jsonl")) {
      for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
        if (line.isBlank()) continue;
        JSONObject json = new JSONObject(line).put("level", level);
        Challenge challenge = Challenge.read(json);
        String opponent =
            challenge.black()
                ? challenge.game().info().whitePlayer()
                : challenge.game().info().blackPlayer();
        LocalDate day = LocalDate.parse(challenge.game().info().date());
        rivals.add(new Rival(challenge, opponent, "", day, json.getInt("lostAt"), false));
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return rivals;
  }
}
