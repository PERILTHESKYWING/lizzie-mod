package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs the big-problem hunt without the window, to measure it on a machine with a strong engine:
 *
 * <pre>
 * java -cp lizzie-shaded.jar featurecat.lizzie.tsumego.HuntCli --out DIR [--samples FILE]
 *     [--visits 400] [--parallel 6] [--minutes 60] -- katago analysis -config CFG -model NET
 *     [-human-model NET]
 * </pre>
 *
 * With {@code --calibrate SAMPLES} it measures the hunt's rules on those problems instead ({@link
 * SampleCalibration}): {@code DIR/calibration.csv} and {@code DIR/calibration.txt}.
 *
 * <p>Problems go to {@code DIR/new} as SGF, the counts to {@code DIR/stats.json} and to the output,
 * one line per batch. Exits after {@code --minutes} (the batch under way is finished first).
 */
public final class HuntCli {
  private HuntCli() {}

  static final class Options {
    Path out;
    Path samples;
    int visits = TrapHunt.Settings.standard().visits;
    int parallel = TrapHunt.Settings.standard().parallel;
    double minutes = 60;
    int loops = HuntLibrary.LOOPS;
    HuntLibrary.Source source = HuntLibrary.Source.BOTH;

    /** Samples to measure the hunt's rules on instead of hunting ({@link SampleCalibration}). */
    Path calibrate;

    /** KataGo's searches x threads per search; null: {@link HuntEngineCommand#tuned}. */
    int[] threads;

    /** Leave the engine's threads as its config sets them. */
    boolean keepThreads;

    List<String> engine = new ArrayList<>();

    /** The engine command to start. */
    List<String> command(HuntEngineCommand.Reader reader) {
      if (keepThreads) {
        return engine;
      }
      return threads == null
          ? HuntEngineCommand.tuned(engine, reader)
          : HuntEngineCommand.withThreads(engine, threads[0], threads[1], reader);
    }
  }

  static Options parse(String[] args) {
    Options o = new Options();
    int i = 0;
    for (; i < args.length && !args[i].equals("--"); i++) {
      if (i + 1 >= args.length) {
        throw new IllegalArgumentException("No value after " + args[i]);
      }
      String value = args[++i];
      switch (args[i - 1]) {
        case "--out":
          o.out = Paths.get(value);
          break;
        case "--samples":
          o.samples = Paths.get(value);
          break;
        case "--calibrate":
          o.calibrate = Paths.get(value);
          break;
        case "--visits":
          o.visits = Integer.parseInt(value);
          break;
        case "--parallel":
          o.parallel = Integer.parseInt(value);
          break;
        case "--minutes":
          o.minutes = Double.parseDouble(value);
          break;
        case "--loops":
          o.loops = Integer.parseInt(value);
          break;
        case "--source":
          o.source = HuntLibrary.Source.valueOf(value.toUpperCase(java.util.Locale.ROOT));
          break;
        case "--threads":
          if (value.equals("keep")) {
            o.keepThreads = true;
          } else {
            String[] ab = value.toLowerCase(java.util.Locale.ROOT).split("x");
            if (ab.length != 2) {
              throw new IllegalArgumentException("--threads takes SEARCHESxTHREADS or keep");
            }
            o.threads = new int[] {Integer.parseInt(ab[0]), Integer.parseInt(ab[1])};
          }
          break;
        default:
          throw new IllegalArgumentException("Unknown option " + args[i - 1]);
      }
    }
    if (i < args.length) {
      o.engine.addAll(Arrays.asList(args).subList(i + 1, args.length));
    }
    if (o.out == null || o.engine.isEmpty()) {
      throw new IllegalArgumentException(
          "Usage: HuntCli --out DIR [--samples FILE] [--visits N] [--parallel N] [--minutes M]"
              + " [--loops N] [--threads SEARCHESxTHREADS|keep] [--source mine|remix|both]"
              + " [--calibrate SAMPLES]"
              + " -- katago"
              + " analysis ...");
    }
    return o;
  }

  public static void main(String[] args) throws Exception {
    Options o;
    try {
      o = parse(args);
    } catch (IllegalArgumentException e) {
      System.err.println(e.getMessage());
      System.exit(2);
      return;
    }
    List<String> engine = o.command(HuntEngineCommand.FILES);
    System.out.println("engine: " + String.join(" ", engine));
    if (o.calibrate != null) {
      calibrate(o, () -> KataGoJudge.start(engine), System.out);
    } else {
      run(o, () -> KataGoJudge.start(engine), System.out);
    }
    System.exit(0);
  }

  /** The hunt's settings with the command line's visits and parallel checks. */
  private static TrapHunt.Settings settings(Options o) {
    TrapHunt.Settings standard = TrapHunt.Settings.standard();
    return new TrapHunt.Settings(
            o.visits,
            standard.candidates,
            standard.editRounds,
            standard.editsPerRound,
            standard.maxOtherAnswers,
            standard.minHumanRank)
        .inParallel(o.parallel);
  }

  /**
   * Measures the hunt's rules on the samples in {@code --calibrate} (text boards, SGF files or
   * folders), {@code --parallel} at a time: one row each in {@code DIR/calibration.csv}, the counts
   * at the end. Returns the rows.
   */
  static List<SampleCalibration.Row> calibrate(
      Options o, HuntLibrary.EngineStarter starter, PrintStream out)
      throws IOException, InterruptedException {
    List<byte[]> boards = ShapeMiner.parseSamples(SampleFiles.read(List.of(o.calibrate)));
    Files.createDirectories(o.out);
    // Rows are written as they come, so a stopped run keeps what it measured.
    Path csv = o.out.resolve("calibration.csv");
    Files.write(csv, List.of(SampleCalibration.Row.HEADER), StandardCharsets.UTF_8);
    List<SampleCalibration.Row> rows = new ArrayList<>();
    try (KataGoJudge engine = starter.start()) {
      SampleCalibration c =
          new SampleCalibration(
              new TrapHunt(engine, settings(o), new Random(1)), o.visits * TrapHunt.CONFIRM_FACTOR);
      ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, o.parallel));
      try {
        List<Future<SampleCalibration.Row>> rowsToCome = new ArrayList<>();
        for (int i = 0; i < boards.size(); i++) {
          int index = i;
          rowsToCome.add(pool.submit(() -> c.measure(index, boards.get(index))));
        }
        long start = System.nanoTime();
        for (Future<SampleCalibration.Row> f : rowsToCome) {
          SampleCalibration.Row row = f.get();
          rows.add(row);
          Files.write(csv, List.of(row.csv()), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
          if (rows.size() % 25 == 0 || rows.size() == boards.size()) {
            out.printf(
                Locale.ROOT,
                "%.1f min: %d of %d samples%n",
                (System.nanoTime() - start) / 60e9,
                rows.size(),
                boards.size());
          }
        }
      } catch (ExecutionException e) {
        throw e.getCause() instanceof IOException
            ? (IOException) e.getCause()
            : new IOException(e.getCause());
      } finally {
        pool.shutdownNow();
      }
    }
    List<String> summary = SampleCalibration.summary(rows);
    Files.write(o.out.resolve("calibration.txt"), summary, StandardCharsets.UTF_8);
    summary.forEach(out::println);
    return rows;
  }

  /** Hunts until the time is up or the engine fails; returns the number of problems found. */
  static int run(Options o, HuntLibrary.EngineStarter starter, PrintStream out)
      throws IOException, InterruptedException {
    TrapHunt.Settings settings = settings(o);
    HuntLibrary library =
        new HuntLibrary(
            o.out,
            starter,
            f ->
                HuntedSgf.write(
                    f,
                    (f.kill ? "Black to kill" : "Black to live") + koName(f.koLevel),
                    "KataGo's raw net sees the answer work after "
                        + f.readingDepth
                        + " moves"
                        + (f.fromSample ? "; made from a sample" : ""),
                    "Correct",
                    "Wrong",
                    "LizzieYzy Next"),
            settings);
    library.keepNearMisses(true);
    library.setLoops(o.loops);
    library.setSource(o.source);
    if (o.samples != null) {
      library.setSamples(ShapeMiner.parseSamples(SampleFiles.read(List.of(o.samples))));
    }
    CountDownLatch finished = new CountDownLatch(1);
    AtomicInteger found = new AtomicInteger();
    long start = System.nanoTime();
    library.start(
        (stats, count, error) -> {
          found.set(count);
          out.println(line(stats, count, (System.nanoTime() - start) / 60e9, error));
          out.println("  " + library.describeSeeds());
          if (error != null) {
            finished.countDown();
          }
        });
    if (!finished.await((long) (o.minutes * 60), TimeUnit.SECONDS)) {
      library.stop();
      finished.await();
    }
    return found.get();
  }

  /** How the answer works, for the root comment: nothing for a clean answer. */
  static String koName(int koLevel) {
    switch (koLevel) {
      case 0:
        return "";
      case 1:
        return ". Best result: ko (劫)";
      case 2:
        return ". Best result: approach ko, one move short (缓一气劫)";
      default:
        return ". Best result: approach ko, two moves short (缓两气劫)";
    }
  }

  static String line(TrapHunt.Stats s, int found, double minutes, String error) {
    String counts =
        String.format(
            "%.1f min: positions %d (%d seen before), settled %d (%d undecided only by %d deeper searches), instinct fails %d (works %d), unsettled %d, hidden answer %d, unique %d"
                + " (+%d by edits; %d with too many answers, %d edits failed), too easy for humans %d, loose %d, unnatural %d,"
                + " natural first move %d (%d shallow), confirmed %d (%d where the instinct worked, %d natural; %d more failed as drawn), sample's own %d, one-look trap %d,"
                + " refuted later %d, by ko %d, short line %d, one hidden move %d, lines grown by edits %d,"
                + " open %d, found %d; minutes judging who moves first decides %.1f, on instincts %.1f,"
                + " in trap checks %.1f (added up over checks side by side)",
            minutes,
            s.positions,
            s.repeats,
            s.settled,
            s.undecidedDeeper,
            s.searchedDeeper,
            s.traps,
            s.obvious,
            s.unsettled,
            s.hiddenAnswer,
            s.unique,
            s.uniqueAfterEdits,
            s.manyAnswers,
            s.editsFailed,
            s.humanEasy,
            s.loose,
            s.unnatural,
            s.natural,
            s.naturalShallow,
            s.confirmed,
            s.obviousConfirmed,
            s.naturalConfirmed,
            s.notAsDrawn,
            s.copies,
            s.shallowTrap,
            s.refutedLater,
            s.ko,
            s.shortLine,
            s.oneHiddenMove,
            s.deepened,
            s.open,
            found,
            s.undecidedMillis / 60e3,
            s.instinctMillis / 60e3,
            s.checkMillis / 60e3);
    return error == null || error.isEmpty() ? counts : counts + " | stopped: " + error;
  }
}
