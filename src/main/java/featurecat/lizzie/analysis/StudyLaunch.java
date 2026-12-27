package featurecat.lizzie.analysis;

import featurecat.lizzie.tsumego.HuntEngineCommand;
import featurecat.lizzie.util.katago.tuning.KataGoCommandSpec;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * How the engine of the study tools and of the phone is started. The AI Coach asks about one
 * position of one game at a time, so its engine looks at one position at once and may be tied to
 * 19x19, where a question about any other board ends it without a word. These ask about many
 * positions at once, and about boards of every size.
 */
final class StudyLaunch {
  private static final String SEARCHES = "numAnalysisThreads";
  private static final String THREADS = "numSearchThreadsPerAnalysisThread";
  private static final String THREADS_ALIAS = "numSearchThreads";
  private static final String BATCH = "nnMaxBatchSize";
  private static final String ONE_SIZE = "requireMaxBoardSize";
  private static final int LARGEST_BATCH = 64;

  /** Positions looked at together, at the most; the study tools ask about 12 at once. */
  private static final int AT_ONCE = 12;

  private StudyLaunch() {}

  /**
   * @param launch the command as the AI Coach starts it
   * @param asked the command it was made from
   */
  static List<String> of(List<String> launch, List<String> asked, HuntEngineCommand.Reader files) {
    Map<String, String> coach = KataGoCommandSpec.parse(launch).effectiveOverrides();
    Map<String, String> tuned =
        KataGoCommandSpec.parse(HuntEngineCommand.atOnce(asked, AT_ONCE, files))
            .effectiveOverrides();
    Map<String, String> ours = new TreeMap<>();
    if (coach.containsKey(ONE_SIZE)) ours.put(ONE_SIZE, "false");
    String key = tuned.containsKey(THREADS) ? THREADS : THREADS_ALIAS;
    int searches = number(tuned.get(SEARCHES));
    int threads = number(tuned.get(key));
    if (searches > 0) ours.put(SEARCHES, String.valueOf(searches));
    // KataGo takes one of the two names only, and the coach's command may have settled on one
    if (threads > 0) ours.put(coach.containsKey(THREADS) ? THREADS : key, String.valueOf(threads));
    // Apple's build is prepared for batches of one size
    if (searches > 0
        && threads > 0
        && coach.containsKey(BATCH)
        && !coach.containsKey("metalPadBatch")) {
      int batch = Math.min(LARGEST_BATCH, searches * threads / 2);
      ours.put(BATCH, String.valueOf(Math.max(number(coach.get(BATCH)), batch)));
    }
    return ours.isEmpty() ? launch : KataGoCommandSpec.parse(launch).withForcedOverrides(ours);
  }

  private static int number(String text) {
    try {
      return text == null ? 0 : Integer.parseInt(text.trim());
    } catch (NumberFormatException e) {
      return 0;
    }
  }
}
