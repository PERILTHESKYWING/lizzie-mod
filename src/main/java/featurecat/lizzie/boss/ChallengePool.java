package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.study.StudyEngine;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The starts of the fights: those that come with the app, and those found in the player's games
 * while someone wants fights. They are kept between runs and never used up; whoever takes one says
 * which were played.
 */
public final class ChallengePool {
  /** The bosses whose starts come from games. */
  static final List<Boss> FOUND = List.of(Boss.DRAGON, Boss.TIGER, Boss.TORTOISE, Boss.MONKEY);

  /** With so many of each boss at the player's rank waiting the search stops. */
  static final int ENOUGH = 4;

  /** Ranks a start may be away from the player's and still count as one for them. */
  private static final int NEAR = 1;

  /** So many of the newest are kept. */
  private static final int KEPT = 300;

  private static final int SHORTEST_GAME = 100;
  private static final Logger LOG = LoggerFactory.getLogger(ChallengePool.class);

  /** Looks through the next game nobody has looked through for this rank. */
  interface Search {
    CompletableFuture<Found> next(int level, Set<String> searched, StudyEngine.Job job);
  }

  /** What a game had; null for the game when none is left. */
  record Found(String game, List<Challenge> starts) {}

  private final Path file;
  private final List<Challenge> shipped;
  private final Search search;

  // guarded by this
  private final List<Challenge> found = new ArrayList<>();
  private final Set<String> searched = new LinkedHashSet<>();
  private StudyEngine.Job job;
  private Consumer<Throwable> listener = failure -> {};

  /**
   * @param file where the found ones are kept
   * @param own the player's own games, the newest first; called on the shelf's thread
   */
  public ChallengePool(
      Path file, ChallengeFinder finder, GameShelf shelf, Supplier<List<PlayedGame>> own) {
    this(file, ChallengePool::shipped, search(finder, shelf, own));
  }

  /**
   * @param first the starts that come with the app, one JSON object per line
   */
  ChallengePool(Path file, Supplier<List<String>> first, Search search) {
    this.file = file;
    this.search = search;
    List<Challenge> read = new ArrayList<>();
    first.get().forEach(line -> read(line, read));
    this.shipped = List.copyOf(read);
    load();
  }

  private static Search search(
      ChallengeFinder finder, GameShelf shelf, Supplier<List<PlayedGame>> own) {
    return (level, searched, job) ->
        CompletableFuture.supplyAsync(
                () ->
                    own.get().stream()
                        .filter(game -> !searched.contains(key(game.id(), level)))
                        .filter(game -> game.length() >= SHORTEST_GAME)
                        .findFirst(),
                shelf.thread())
            .thenCompose(
                mine ->
                    mine.isPresent()
                        ? look(finder, mine.get(), level, true, job)
                        : shelf
                            .next(info -> true, SHORTEST_GAME)
                            .thenCompose(game -> look(finder, game, level, false, job)));
  }

  private static CompletableFuture<Found> look(
      ChallengeFinder finder, PlayedGame game, int level, boolean own, StudyEngine.Job job) {
    return finder
        .search(game, level, own, job)
        .thenApply(starts -> new Found(key(game.id(), level), starts));
  }

  private static String key(String game, int level) {
    return game + "@" + level;
  }

  static List<String> shipped() {
    try (InputStream in = ChallengePool.class.getResourceAsStream("/boss/challenges.jsonl")) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void load() {
    try {
      if (!Files.exists(file)) return;
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) read(line, found);
    } catch (IOException e) {
      LOG.warn("The starts in {} could not be read", file, e);
    }
  }

  private void read(String line, List<Challenge> into) {
    if (line.isBlank()) return;
    try {
      JSONObject json = new JSONObject(line);
      JSONArray games = json.optJSONArray("searched");
      if (games != null) {
        for (int i = 0; i < games.length(); i++) searched.add(games.getString(i));
        return;
      }
      Challenge start = Challenge.read(json);
      if (start != null) into.add(start);
    } catch (JSONException | IndexOutOfBoundsException | ClassCastException e) {
      LOG.warn("Skipped a start that cannot be read", e);
    }
  }

  /**
   * The start for the next fight with {@code boss}, as one for a player of rank {@code level}: of
   * the ones not played yet the one made for the nearest rank, their own games first. Once all were
   * played, the one that was played longest ago. Empty for the bosses that need no start from here
   * (the Fox, the Rival and the Mirror).
   *
   * @param played the ids of the starts played so far, the oldest first
   */
  public synchronized Optional<Challenge> take(
      Boss boss, int level, Collection<String> played) {
    if (boss == Boss.IMMORTAL) {
      Challenge start = Summit.start(level);
      return shipped.stream()
          .filter(s -> s.level() == level && s.id().equals(start.id()))
          .findFirst()
          .or(() -> Optional.of(start));
    }
    List<Challenge> all = new ArrayList<>(found);
    all.addAll(shipped);
    all.removeIf(start -> start.boss() != boss);
    List<String> last = List.copyOf(played);
    return all.stream()
        .min(
            Comparator.<Challenge>comparingInt(start -> last.lastIndexOf(start.id()))
                .thenComparingInt(start -> Math.abs(start.level() - level))
                .thenComparing(start -> !start.own())
                .thenComparingInt(start -> Math.abs(start.chance() - 50)))
        .map(start -> start.at(level));
  }

  /**
   * Looks for more, one game after the other, until enough are waiting for a player of this rank.
   *
   * @param listener hears null after each game looked at, or what went wrong, which ends the
   *     search; on the engine's threads
   */
  public synchronized void open(int level, Consumer<Throwable> listener) {
    this.listener = listener;
    if (job != null || isEnough(level)) return;
    job = new StudyEngine.Job();
    look(level, job);
  }

  /** Stops looking. */
  public synchronized void close() {
    if (job != null) job.cancel();
    job = null;
  }

  private boolean isEnough(int level) {
    return FOUND.stream()
        .allMatch(
            boss ->
                found.stream()
                        .filter(start -> start.boss() == boss)
                        .filter(start -> Math.abs(start.level() - level) <= NEAR)
                        .count()
                    >= ENOUGH);
  }

  private void look(int level, StudyEngine.Job own) {
    search
        .next(level, Set.copyOf(searched), own)
        .whenComplete(
            (looked, failure) -> {
              boolean more;
              Consumer<Throwable> told;
              synchronized (this) {
                if (own != job) return;
                more = failure == null && looked.game() != null && add(looked) && !isEnough(level);
                if (!more) job = null;
                told = listener;
              }
              if (!(cause(failure) instanceof CancellationException)) told.accept(failure);
              if (more) again(level, own);
            });
  }

  private synchronized void again(int level, StudyEngine.Job own) {
    if (own == job) look(level, own);
  }

  /** Whether the game was a new one: when the shelf only gives old ones back it is time to stop. */
  private boolean add(Found looked) {
    boolean fresh = searched.add(looked.game());
    for (Challenge start : looked.starts()) {
      if (found.stream().noneMatch(f -> f.id().equals(start.id()))) found.add(start);
    }
    save();
    return fresh;
  }

  private static Throwable cause(Throwable failure) {
    return failure instanceof CompletionException && failure.getCause() != null
        ? failure.getCause()
        : failure;
  }

  private void save() {
    while (found.size() > KEPT) found.remove(0);
    StringBuilder text = new StringBuilder();
    text.append(new JSONObject().put("searched", new JSONArray(searched))).append('\n');
    for (Challenge start : found) text.append(start.json()).append('\n');
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Path next = file.resolveSibling(file.getFileName() + ".new");
      Files.writeString(next, text, StandardCharsets.UTF_8);
      Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("The starts could not be saved", e);
    }
  }
}
