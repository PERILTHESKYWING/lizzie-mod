package featurecat.lizzie.practice;

import featurecat.lizzie.study.StudyEngine;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Puzzles found ahead of time, kept between runs so that the next one is there at once. While
 * someone wants puzzles it looks for more, one game after the other, until enough are waiting.
 */
public final class PuzzlePool {
  /** So many wait at most; the search stops there. */
  static final int FULL = 60;

  private static final Logger LOG = LoggerFactory.getLogger(PuzzlePool.class);

  private final Path file;
  private final Supplier<StudyEngine.Job> jobs;
  private final java.util.function.Function<StudyEngine.Job, CompletableFuture<List<Puzzle>>>
      search;

  // guarded by this
  private final List<Puzzle> waiting = new ArrayList<>();
  private StudyEngine.Job job;
  private Consumer<Throwable> listener = failure -> {};

  public PuzzlePool(Path file, PuzzleFinder finder) {
    this(file, PuzzlePool::shipped, finder::search, StudyEngine.Job::new);
  }

  /**
   * @param first the puzzles that come with the app, one JSON object per line
   */
  PuzzlePool(
      Path file,
      Supplier<List<String>> first,
      java.util.function.Function<StudyEngine.Job, CompletableFuture<List<Puzzle>>> search,
      Supplier<StudyEngine.Job> jobs) {
    this.file = file;
    this.search = search;
    this.jobs = jobs;
    load(first);
  }

  /** The puzzles that come with the app, found in the games that come with it. */
  static List<String> shipped() {
    try (InputStream in = PuzzlePool.class.getResourceAsStream("/practice/puzzles.jsonl")) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The puzzles kept from the last run, then those of the app that are not among them. */
  private void load(Supplier<List<String>> first) {
    try {
      if (Files.exists(file)) add(Files.readAllLines(file, StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("The puzzles in {} could not be read", file, e);
    }
    add(first.get());
  }

  private void add(List<String> lines) {
    for (String line : lines) {
      if (line.isBlank()) continue;
      try {
        add(Puzzle.read(new JSONObject(line)));
      } catch (JSONException | IndexOutOfBoundsException | ClassCastException e) {
        LOG.warn("Skipped a puzzle that cannot be read", e);
      }
    }
  }

  private void add(Puzzle puzzle) {
    if (waiting.stream().noneMatch(p -> p.id().equals(puzzle.id()))) waiting.add(puzzle);
  }

  /**
   * Starts looking for more.
   *
   * @param listener hears null after each game looked at, or what went wrong, which ends the
   *     search; on the engine's threads
   */
  public synchronized void open(Consumer<Throwable> listener) {
    this.listener = listener;
    if (job != null) return;
    job = jobs.get();
    look(job);
  }

  /** Stops looking and writes down what waits. */
  public synchronized void close() {
    if (job != null) job.cancel();
    job = null;
    save();
  }

  private void look(StudyEngine.Job own) {
    search
        .apply(own)
        .whenComplete(
            (found, failure) -> {
              Consumer<Throwable> told;
              boolean more;
              synchronized (this) {
                if (own != job) return;
                if (found != null) {
                  found.forEach(this::add);
                  if (!found.isEmpty()) save();
                }
                more = failure == null && waiting.size() < FULL;
                if (!more) job = null;
                told = listener;
              }
              if (!(cause(failure) instanceof CancellationException)) told.accept(failure);
              if (more) look(own);
            });
  }

  private static Throwable cause(Throwable failure) {
    return failure instanceof java.util.concurrent.CompletionException && failure.getCause() != null
        ? failure.getCause()
        : failure;
  }

  /** All that wait; they go on waiting. */
  public synchronized List<Puzzle> all() {
    return List.copyOf(waiting);
  }

  public synchronized int waiting(Predicate<Puzzle> wanted) {
    return (int) waiting.stream().filter(wanted).count();
  }

  /** Takes the puzzle closest to {@code rating}. */
  public synchronized Optional<Puzzle> take(
      double rating, Predicate<Puzzle> wanted, Set<String> seen) {
    waiting.removeIf(p -> seen.contains(p.id()));
    Puzzle best = null;
    for (Puzzle puzzle : waiting) {
      if (!wanted.test(puzzle)) continue;
      if (best == null || Math.abs(puzzle.rating() - rating) < Math.abs(best.rating() - rating)) {
        best = puzzle;
      }
    }
    if (best == null) return Optional.empty();
    waiting.remove(best);
    save();
    return Optional.of(best);
  }

  private void save() {
    StringBuilder text = new StringBuilder();
    for (Puzzle puzzle : waiting) text.append(puzzle.json()).append('\n');
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Path next = file.resolveSibling(file.getFileName() + ".new");
      Files.writeString(next, text, StandardCharsets.UTF_8);
      Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("The puzzles could not be saved", e);
    }
  }
}
