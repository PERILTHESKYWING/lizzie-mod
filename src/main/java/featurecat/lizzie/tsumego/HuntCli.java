package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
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
 * Problems go to {@code DIR/new} as SGF, the counts to {@code DIR/stats.json} and to the output,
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
    run(o, () -> KataGoJudge.start(engine), System.out);
    System.exit(0);
  }

  /** Hunts until the time is up or the engine fails; returns the number of problems found. */
  static int run(Options o, HuntLibrary.EngineStarter starter, PrintStream out)
      throws IOException, InterruptedException {
    TrapHunt.Settings standard = TrapHunt.Settings.standard();
    TrapHunt.Settings settings =
        new TrapHunt.Settings(
                o.visits,
                standard.candidates,
                standard.editRounds,
                standard.editsPerRound,
                standard.maxOtherAnswers,
                standard.minHumanRank)
            .inParallel(o.parallel);
    HuntLibrary library =
        new HuntLibrary(
            o.out,
            starter,
            f ->
                HuntedSgf.write(
                    f,
                    f.kill ? "Black to kill" : "Black to live",
                    "Instinct rank: "
                        + rankName(f.humanRank)
                        + "; KataGo's raw net sees the answer work after "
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
      library.setSamples(
          ShapeMiner.parseSamples(Files.readAllLines(o.samples, StandardCharsets.UTF_8)));
    }
    CountDownLatch finished = new CountDownLatch(1);
    AtomicInteger found = new AtomicInteger();
    long start = System.nanoTime();
    library.start(
        (stats, count, error) -> {
          found.set(count);
          out.println(line(stats, count, (System.nanoTime() - start) / 60e9, error));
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

  static String line(TrapHunt.Stats s, int found, double minutes, String error) {
    String counts =
        String.format(
            "%.1f min: positions %d, settled %d, instinct fails %d, unsettled %d, hidden answer %d, unique %d"
                + " (+%d by edits; %d with too many answers, %d edits failed), too easy for humans %d, loose %d, unnatural %d,"
                + " confirmed %d, sample's own %d, one-look trap %d, refuted later %d, short line %d,"
                + " one hidden move %d, lines grown by edits %d, open %d, found %d",
            minutes,
            s.positions,
            s.settled,
            s.traps,
            s.unsettled,
            s.hiddenAnswer,
            s.unique,
            s.uniqueAfterEdits,
            s.manyAnswers,
            s.editsFailed,
            s.humanEasy,
            s.loose,
            s.unnatural,
            s.confirmed,
            s.copies,
            s.shallowTrap,
            s.refutedLater,
            s.shortLine,
            s.oneHiddenMove,
            s.deepened,
            s.open,
            found);
    return error == null || error.isEmpty() ? counts : counts + " | stopped: " + error;
  }

  static String rankName(int rank) {
    if (rank == TrapHunt.NOT_RATED) {
      return "not rated";
    }
    return rank >= TrapHunt.RANKS.length
        ? "beyond " + TrapHunt.RANKS[TrapHunt.RANKS.length - 1]
        : TrapHunt.RANKS[rank];
  }
}
