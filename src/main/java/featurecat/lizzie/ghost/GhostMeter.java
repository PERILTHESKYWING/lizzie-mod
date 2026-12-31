package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Finds out how strong a player is and how far their ghost has to read to be exactly as strong. It
 * takes moves out of the player's newest games one after another, asks {@link GhostTrial} about
 * each, and keeps every answer in a file, so it goes on where it stopped.
 */
public final class GhostMeter {
  /** Strength is that of today: the games before the newest ones say nothing about it. */
  public static final int GAMES = 100;

  /** So many moves are looked at together; the study engine takes three times as many. */
  private static final int AT_ONCE = 3;

  private static final int FIRST_MOVE = 5;
  private static final int LAST_MOVE = 230;
  private static final long HELD_MILLIS = 3000;

  /** Players get stronger: whether one is weaker than their rank is asked again after this. */
  private static final int WEAKER_DAYS = 180;

  private static final Logger LOG = LoggerFactory.getLogger(GhostMeter.class);

  /** In the file: a move that said nothing, as the game was decided there. */
  private static final String NOTHING = "nothing";

  /** In the file: the day a ghost with this profile was found to be stronger than its player. */
  private static final String TOO_STRONG = "tooStrong";

  private final Path folder;
  private final StudyEngine engine;

  public GhostMeter(Path folder, StudyEngine engine) {
    this.folder = folder;
    this.engine = engine;
  }

  /** {@code ghost} with everything found out about it so far; reads a file. */
  Ghost known(Ghost ghost) {
    Ghost known = ghost;
    while (true) {
      Page page = read(known);
      known = known.measured(new GhostMatch(page.samples()));
      boolean lower = page.tooStrong() || known.match().isTooStrong();
      if (!lower || known.weaker() == null) return known;
      known = known.weaker();
    }
  }

  /**
   * What the file says about a ghost with one profile.
   *
   * @param asked the moves that were looked at, also those that said nothing, as "game move"
   * @param tooStrong whether it lost fewer points than its player when it was tried
   */
  private record Page(List<GhostSample> samples, Set<String> asked, boolean tooStrong) {}

  /**
   * Looks at more moves until {@link GhostMatch#PLENTY} are known.
   *
   * @param held whether the engine is wanted elsewhere for now
   * @param found hears the ghost anew after every move, on one of the engine's threads
   */
  public CompletableFuture<Void> measure(
      Ghost ghost, StudyEngine.Job job, BooleanSupplier held, Consumer<Ghost> found) {
    Run run = new Run(ghost, job, held, found);
    List<CompletableFuture<Void>> lanes = new ArrayList<>();
    for (int i = 0; i < AT_ONCE; i++) lanes.add(run.next());
    return CompletableFuture.allOf(lanes.toArray(new CompletableFuture<?>[0]));
  }

  /** One player's games, and the moves in them that were not looked at yet. */
  private final class Run {
    private final StudyEngine.Job job;
    private final BooleanSupplier held;
    private final Consumer<Ghost> found;
    private final Map<PlayedGame, StudyQuery> questions = new HashMap<>();
    private final Random random;

    // guarded by this
    private Ghost ghost;
    private List<GhostSample> samples;
    private final Set<String> asked = new HashSet<>();
    private int misses;

    private Run(Ghost ghost, StudyEngine.Job job, BooleanSupplier held, Consumer<Ghost> found) {
      this.job = job;
      this.held = held;
      this.found = found;
      this.random = new Random(ghost.name().hashCode());
      begin(known(ghost));
    }

    private void begin(Ghost value) {
      Page page = read(value);
      ghost = value.measured(new GhostMatch(page.samples()));
      samples = page.samples();
      asked.clear();
      asked.addAll(page.asked());
    }

    private CompletableFuture<Void> next() {
      if (job.isCancelled()) return CompletableFuture.completedFuture(null);
      if (held.getAsBoolean()) {
        Executor later = CompletableFuture.delayedExecutor(HELD_MILLIS, TimeUnit.MILLISECONDS);
        return CompletableFuture.runAsync(() -> {}, later).thenCompose(waited -> next());
      }
      Ghost own;
      PlayedGame game;
      int move;
      StudyQuery whole;
      synchronized (this) {
        if (samples.size() >= GhostMatch.PLENTY) return CompletableFuture.completedFuture(null);
        own = ghost;
        Ghost.Learnt learnt;
        do {
          learnt = pick();
          if (learnt == null) return CompletableFuture.completedFuture(null);
          move = move(learnt);
        } while (move < 0);
        game = learnt.game();
        whole = questions.computeIfAbsent(game, StudyQuery::of);
      }
      JSONObject nothing =
          new JSONObject().put("game", game.id()).put("move", move).put(NOTHING, true);
      return new GhostTrial(engine, job, own)
          .run(game, whole, move)
          .exceptionally(this::refused)
          .thenCompose(
              sample -> {
                if (sample == null) write(own, nothing);
                else add(own, sample);
                return next();
              });
    }

    /** A record that KataGo makes no sense of is left out; anything else ends the counting. */
    private GhostSample refused(Throwable failure) {
      Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
      if (!(cause instanceof StudyEngine.Refused)) throw new CompletionException(cause);
      synchronized (this) {
        misses++;
      }
      return null;
    }

    private Ghost.Learnt pick() {
      List<Ghost.Learnt> games = ghost.games();
      int count = Math.min(GAMES, games.size());
      // A player with a few short games runs out of moves.
      if (count == 0 || misses > 200) return null;
      return games.get(random.nextInt(count));
    }

    /** One of the player's moves in {@code game} that was not taken before, or -1. */
    private int move(Ghost.Learnt learnt) {
      PlayedGame game = learnt.game();
      int last = Math.min(LAST_MOVE, game.length());
      if (last < FIRST_MOVE) {
        misses++;
        return -1;
      }
      int move = FIRST_MOVE + random.nextInt(last - FIRST_MOVE + 1);
      boolean good =
          game.black()[move - 1] == learnt.black()
              && game.moves()[move - 1] >= 0
              && asked.add(game.id() + " " + move);
      misses = good ? 0 : misses + 1;
      return good ? move : -1;
    }

    private void add(Ghost asked, GhostSample sample) {
      Ghost now;
      synchronized (this) {
        if (!asked.profile().equals(ghost.profile())) return; // it turned out too strong meanwhile
        samples.add(sample);
        write(ghost, sample.json());
        now = ghost.measured(new GhostMatch(samples));
        if (now.match().isTooStrong() && now.weaker() != null) {
          write(now, new JSONObject().put(TOO_STRONG, LocalDate.now().toEpochDay()));
          begin(now.weaker());
          now = ghost;
        }
        ghost = now;
      }
      found.accept(now);
    }
  }

  // The file: a line for each move that was looked at, with the profile of the ghost it was asked
  // about

  private Path file(Ghost ghost) {
    String name = ghost.name().strip().toLowerCase(Locale.ROOT);
    StringBuilder safe = new StringBuilder();
    name.codePoints().filter(Character::isLetterOrDigit).limit(24).forEach(safe::appendCodePoint);
    return folder.resolve(
        name.isEmpty()
            ? "own.jsonl"
            : safe + "-" + Integer.toHexString(name.hashCode()) + ".jsonl");
  }

  /** What was found out about the moves of {@code ghost} in its newest games. */
  private Page read(Ghost ghost) {
    List<GhostSample> samples = new ArrayList<>();
    Set<String> asked = new HashSet<>();
    boolean tooStrong = false;
    Path file = file(ghost);
    if (!Files.exists(file)) return new Page(samples, asked, false);
    Set<String> games = new HashSet<>();
    ghost.games().stream().limit(GAMES).forEach(each -> games.add(each.game().id()));
    long today = LocalDate.now().toEpochDay();
    try {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.isBlank()) continue;
        try {
          JSONObject json = new JSONObject(line);
          if (!ghost.profile().equals(json.optString("profile"))) continue;
          if (json.has(TOO_STRONG)) {
            tooStrong |= today - json.getLong(TOO_STRONG) < WEAKER_DAYS;
            continue;
          }
          String game = json.getString("game");
          if (!games.contains(game)) continue;
          if (!json.has(NOTHING)) samples.add(GhostSample.read(json));
          asked.add(game + " " + json.getInt("move"));
        } catch (JSONException e) {
          LOG.warn("Skipped a line about a ghost's strength that cannot be read", e);
        }
      }
    } catch (IOException e) {
      LOG.warn("The strength of a ghost in {} could not be read", file, e);
    }
    return new Page(samples, asked, tooStrong);
  }

  private synchronized void write(Ghost ghost, JSONObject line) {
    try {
      Files.createDirectories(folder);
      Files.writeString(
          file(ghost),
          line.put("profile", ghost.profile()) + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (IOException e) {
      LOG.warn("The strength of a ghost could not be saved", e);
    }
  }
}
