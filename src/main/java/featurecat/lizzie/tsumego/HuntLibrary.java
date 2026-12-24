package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps hunting for big problems in the background while the app runs: mines shapes or changes the
 * user's samples a little, checks them with KataGo, and saves every problem found (once) as an SGF
 * file in its folder. Low-priority threads share the engine ({@link #LOOPS} loops); {@link #start}
 * and {@link #stop} may be called from any thread.
 *
 * <p>The folder holds {@code new/} (not opened yet), {@code seen/} (handed out), {@code stats.json}
 * (counts so far, for tuning on the user's machine), {@code saved.txt} (what was saved, so it is
 * not saved again) and {@code running} while the user wants the hunt to come back when the app
 * starts again.
 */
public final class HuntLibrary {
  private static final Logger LOG = LoggerFactory.getLogger(HuntLibrary.class);

  /**
   * Hunting loops sharing one engine. A batch waits for its slowest trap check, which asks one
   * search after another, so a single loop left the GPU idle half the time on XIAO's PC (44% busy
   * on GPU run 2); while one loop checks, the others mine and screen.
   */
  static final int LOOPS = 3;

  /** How long the hunt waits for each other loop when stopping, before closing the engine. */
  static final long JOIN_MS = 30_000;

  /** Games played per batch of mining, and variants made per batch of remixing. */
  static final int GAMES_PER_BATCH = 128;

  /** Where a batch's positions come from. */
  public enum Source {
    /** New insides played by KataGo in the samples' walls ({@link ShapeMiner}). */
    MINE,
    /** The samples themselves with a few stones changed ({@link ShapeRemix}). */
    REMIX,
    /** Each loop takes turns (remixing first); without usable samples only mining. */
    BOTH
  }

  /**
   * Smallest room (empty points inside the wall) a sample must offer: of XIAO's 627 101weiqi 5d+
   * boards, 530 have one colour shut in, 193 of them with 15 or more empty points inside, 41 with
   * 20 or more; 18 keeps about the biggest sixth.
   */
  static final int MIN_ROOM = 18;

  /** File in the folder that says the hunt should resume when the app starts. */
  public static final String RESUME_MARK = "running";

  private static final String STATS = "stats.json";

  /** The {@link #key} and {@link #variantKey} of every problem saved, one per line. */
  private static final String SAVED = "saved.txt";

  /** What the background thread reports. */
  public interface Listener {
    void progress(TrapHunt.Stats stats, int found, String error);
  }

  /** Starts the engine (a {@code katago analysis} process). */
  public interface EngineStarter {
    KataGoJudge start() throws IOException;
  }

  private final Path folder;
  private final EngineStarter starter;
  private final Function<TrapHunt.Found, String> writer;
  private final TrapHunt.Settings settings;
  private volatile Thread worker;
  private volatile boolean stopping;
  private volatile boolean halted;
  private volatile int loops = LOOPS;
  private final List<Thread> loopThreads = new CopyOnWriteArrayList<>();
  private volatile List<byte[]> samples = new ArrayList<>();
  private volatile boolean keepNearMisses;
  private List<byte[]> wallsFrom;
  private List<ShapeMiner.Start> walls;
  private SeedPool seeds = new SeedPool(List.of());
  private volatile Source source = Source.BOTH;
  private Set<String> saved;
  private final TrapHunt.Stats stats = new TrapHunt.Stats();
  private final AtomicInteger found = new AtomicInteger();

  public HuntLibrary(
      Path folder,
      EngineStarter starter,
      Function<TrapHunt.Found, String> writer,
      TrapHunt.Settings settings) {
    this.folder = folder;
    this.starter = starter;
    this.writer = writer;
    this.settings = settings;
  }

  /**
   * Sample problems whose walls the miner reuses and that remixing starts from; without any it
   * plays in the creator's own sketches. A running hunt switches to them at its next batch.
   */
  public void setSamples(List<byte[]> samples) {
    this.samples = new ArrayList<>(samples);
  }

  /**
   * Also saves the problems dropped only for a short main line, in {@code near/}, for checking that
   * rule (headless runs).
   */
  public void keepNearMisses(boolean keep) {
    keepNearMisses = keep;
  }

  /** Whether the hunt should start again by itself when the app starts. */
  public boolean resumeWanted() {
    return Files.exists(folder.resolve(RESUME_MARK));
  }

  /** Remembers whether the hunt should start again by itself when the app starts. */
  public void setResumeWanted(boolean wanted) {
    Path mark = folder.resolve(RESUME_MARK);
    try {
      if (wanted) {
        Files.createDirectories(folder);
        if (!Files.exists(mark)) {
          Files.createFile(mark);
        }
      } else {
        Files.deleteIfExists(mark);
      }
    } catch (IOException e) {
      LOG.warn("Could not update {}", mark, e);
    }
  }

  /** The walls of the samples set last. */
  synchronized List<ShapeMiner.Start> currentWalls(Random random) {
    refresh(random);
    return walls;
  }

  /**
   * The samples set last that remixing starts from (none without samples), with the shapes kept
   * from their variants.
   */
  synchronized SeedPool currentSeeds(Random random) {
    refresh(random);
    return seeds;
  }

  private void refresh(Random random) {
    List<byte[]> now = samples;
    if (now != wallsFrom) {
      wallsFrom = now;
      walls = ShapeMiner.walls(now, MIN_ROOM);
      seeds = new SeedPool(ShapeRemix.seeds(now, MIN_ROOM));
      if (walls.isEmpty()) {
        walls = sketchedWalls(random);
      }
    }
  }

  /** How far variants of the samples and of the shapes kept from them got ({@link SeedPool}). */
  public synchronized String describeSeeds() {
    return seeds.describe();
  }

  /** Where batches come from: mining, remixing the samples, or both by turns. */
  public void setSource(Source source) {
    this.source = source;
  }

  public boolean running() {
    return worker != null;
  }

  /** Whether the user pressed Stop and the engine still finishes what it is on. */
  public boolean stopping() {
    return stopping && worker != null;
  }

  /** Whether a hunt in this folder ever got through a batch. */
  public boolean usedBefore() {
    return Files.exists(folder.resolve(STATS));
  }

  /** Hunting loops to run side by side on the one engine (at least 1). */
  public void setLoops(int loops) {
    this.loops = Math.max(1, loops);
  }

  /** Starts hunting unless already running. */
  public synchronized void start(Listener listener) {
    if (worker != null) {
      return;
    }
    stopping = false;
    halted = false;
    Thread t = new Thread(() -> run(listener), "tsumego-hunt");
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    worker = t;
    t.start();
  }

  /** Asks the thread to stop after the current batch step; the engine is closed then. */
  public synchronized void stop() {
    stopping = true;
    for (Thread loop : loopThreads) {
      loop.interrupt();
    }
    Thread t = worker;
    if (t != null) {
      t.interrupt();
    }
  }

  /** Problems not opened yet, oldest first. */
  public List<Path> fresh() {
    Path dir = folder.resolve("new");
    if (!Files.isDirectory(dir)) {
      return new ArrayList<>();
    }
    try (Stream<Path> files = Files.list(dir)) {
      return files
          .filter(p -> p.getFileName().toString().endsWith(".sgf"))
          .sorted()
          .collect(Collectors.toList());
    } catch (IOException e) {
      LOG.warn("Could not list {}", dir, e);
      return new ArrayList<>();
    }
  }

  /** Moves the oldest new problem to {@code seen/} and returns its new path, or null. */
  public Path takeNext() throws IOException {
    List<Path> fresh = fresh();
    if (fresh.isEmpty()) {
      return null;
    }
    Path seen = folder.resolve("seen");
    Files.createDirectories(seen);
    Path target = seen.resolve(fresh.get(0).getFileName());
    return Files.move(fresh.get(0), target);
  }

  /** Walls of the creator's own corner sketches, for when no samples are loaded. */
  static List<ShapeMiner.Start> sketchedWalls(Random random) {
    List<byte[]> sketches = new ArrayList<>();
    for (int i = 0; i < 5000 && sketches.size() < 300; i++) {
      byte[] s =
          CornerSeed.next(
              random, random.nextBoolean() ? TsumegoPosition.BLACK : TsumegoPosition.WHITE);
      if (s != null) {
        sketches.add(s);
      }
    }
    return ShapeMiner.walls(sketches, 8);
  }

  private void run(Listener listener) {
    String error = null;
    try (KataGoJudge engine = starter.start()) {
      listener.progress(stats.copy(), found.get(), null);
      AtomicReference<Exception> failure = new AtomicReference<>();
      List<Thread> extra = new ArrayList<>();
      for (int i = 1; i < loops; i++) {
        Thread t =
            new Thread(
                () -> {
                  try {
                    loop(engine, listener);
                  } catch (IOException | RuntimeException e) {
                    if (!stopping) {
                      failure.compareAndSet(null, e);
                    }
                  } finally {
                    halt();
                  }
                },
                "tsumego-hunt-" + i);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        extra.add(t);
        loopThreads.add(t);
        t.start();
      }
      try {
        loop(engine, listener);
      } catch (IOException | RuntimeException e) {
        if (!stopping) {
          failure.compareAndSet(null, e);
        }
      } finally {
        halt();
        joinAll(extra);
        loopThreads.removeAll(extra);
      }
      Exception e = failure.get();
      if (e instanceof IOException) {
        throw (IOException) e;
      }
      if (e instanceof RuntimeException) {
        throw (RuntimeException) e;
      }
    } catch (IOException e) {
      if (!stopping) {
        LOG.warn("Tsumego hunt stopped", e);
        error = e.getLocalizedMessage();
      }
    } catch (RuntimeException e) {
      LOG.warn("Tsumego hunt failed", e);
      error = e.toString();
    } finally {
      synchronized (this) {
        worker = null;
      }
      Thread.interrupted();
      listener.progress(stats.copy(), found.get(), error == null ? "" : error);
    }
  }

  /** One hunting loop: mine a batch, check its traps, save what is found, again. */
  private void loop(KataGoJudge engine, Listener listener) throws IOException {
    Random random = new Random();
    ShapeMiner miner = new ShapeMiner(engine, random);
    TrapHunt hunt = new TrapHunt(engine, settings, random);
    if (keepNearMisses) {
      hunt.onNearMiss(
          f -> {
            try {
              save(f, "near");
            } catch (IOException e) {
              LOG.warn("Could not save a near miss", e);
            }
          });
    }
    ShapeRemix remix = new ShapeRemix(random);
    // How far each position got goes to the current pool, which ignores positions made from
    // samples set before.
    hunt.onReached((m, shape, level) -> currentSeeds(random).reached(m, shape, level));
    for (int batch = 0; !stopping && !halted; batch++) {
      SeedPool from = currentSeeds(random);
      Source s = source;
      boolean remixing =
          !from.isEmpty() && (s == Source.REMIX || s == Source.BOTH && batch % 2 == 0);
      List<ShapeMiner.Position> positions =
          remixing
              ? remix.remix(from, GAMES_PER_BATCH)
              : miner.mine(currentWalls(random), GAMES_PER_BATCH);
      if (stopping || halted) {
        break;
      }
      for (TrapHunt.Found f : hunt.hunt(positions, stats)) {
        if (save(f, "new")) {
          found.incrementAndGet();
        }
      }
      saveStats();
      listener.progress(stats.copy(), found.get(), null);
    }
  }

  /** Ends every loop: one failed (the others would only fail the same way) or the hunt stops. */
  private void halt() {
    halted = true;
    for (Thread t : loopThreads) {
      if (t != Thread.currentThread()) {
        t.interrupt();
      }
    }
    Thread w = worker;
    if (w != null && w != Thread.currentThread()) {
      w.interrupt();
    }
  }

  /**
   * Waits for the other loops before the engine closes. A loop reading the engine's next answer
   * cannot be interrupted, so each gets {@link #JOIN_MS} and closing the engine ends the rest.
   */
  private static void joinAll(List<Thread> threads) {
    for (Thread t : threads) {
      long end = System.currentTimeMillis() + JOIN_MS;
      while (t.isAlive() && System.currentTimeMillis() < end) {
        try {
          t.join(Math.max(1, end - System.currentTimeMillis()));
        } catch (InterruptedException e) {
          // Stopping interrupts this thread too; keep waiting for the loops.
        }
      }
    }
  }

  /**
   * Saves a problem as a file, unless it or one just like it was saved before (by an earlier run of
   * the app too).
   *
   * @return whether it was new
   */
  synchronized boolean save(TrapHunt.Found f, String where) throws IOException {
    // Different batches can reach the same problem (two near misses of the second GPU run were
    // one position): keep the first.
    String exact = where + key(f);
    String variant = variantKey(f) == null ? null : where + variantKey(f);
    if (saved == null) {
      saved = readSaved();
    }
    if (saved.contains(exact) || variant != null && saved.contains(variant)) {
      return false;
    }
    Path dir = folder.resolve(where);
    Files.createDirectories(dir);
    String name = "hunt-" + System.currentTimeMillis();
    Path file = dir.resolve(name + ".sgf");
    for (int i = 2; Files.exists(file); i++) {
      file = dir.resolve(name + "-" + i + ".sgf");
    }
    Files.write(file, writer.apply(f).getBytes(StandardCharsets.UTF_8));
    List<String> keys = variant == null ? List.of(exact) : List.of(exact, variant);
    saved.addAll(keys);
    Files.write(
        folder.resolve(SAVED),
        keys,
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
    return true;
  }

  private Set<String> readSaved() {
    Path file = folder.resolve(SAVED);
    try {
      return Files.exists(file)
          ? new HashSet<>(Files.readAllLines(file, StandardCharsets.UTF_8))
          : new HashSet<>();
    } catch (IOException e) {
      LOG.warn("Could not read {}: problems saved before may be saved again", file, e);
      return new HashSet<>();
    }
  }

  /**
   * The same for a problem and its mirror image along the corner's diagonal (the board is a corner
   * at the top left, so that is the only symmetry), with its goal and attacker.
   */
  static String key(TrapHunt.Found f) {
    int size = ShapeMiner.SIZE;
    byte[] mirror = new byte[f.stones.length];
    for (int p = 0; p < mirror.length; p++) {
      mirror[(p % size) * size + p / size] = f.stones[p];
    }
    String a = Arrays.toString(f.stones);
    String b = Arrays.toString(mirror);
    return (a.compareTo(b) <= 0 ? a : b) + f.attacker + f.kill;
  }

  /**
   * The same tesuji from the same sample: a problem made from a sample with the same answer and the
   * same first {@link #SAME_START} main-line moves as one saved before is that problem with a stone
   * or two changed (the hunt keeps changing shapes that did well, {@link SeedPool}), so only the
   * first is kept. Null for a problem played anew.
   */
  static String variantKey(TrapHunt.Found f) {
    if (f.origin == null) {
      return null;
    }
    int[] start = Arrays.copyOf(f.mainLine, Math.min(SAME_START, f.mainLine.length));
    return Arrays.hashCode(f.origin) + "/" + f.attacker + f.kill + Arrays.toString(start);
  }

  /** Main-line moves two problems from one sample share when they are the same problem. */
  static final int SAME_START = 3;

  private synchronized void saveStats() {
    JSONObject o =
        new JSONObject()
            .put("positions", stats.positions)
            .put("traps", stats.traps)
            .put("unsettled", stats.unsettled)
            .put("hiddenAnswer", stats.hiddenAnswer)
            .put("unique", stats.unique)
            .put("uniqueAfterEdits", stats.uniqueAfterEdits)
            .put("confirmed", stats.confirmed)
            .put("visits", settings.visits);
    try {
      Files.createDirectories(folder);
      Files.write(folder.resolve(STATS), o.toString(2).getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("Could not save the hunt's counts in {}", folder, e);
    }
  }
}
