package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.util.katago.tuning.KataGoCommandSpec;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StudyLaunchTest {
  /** What the AI Coach adds on a 19x19 board. */
  private static final String COACH =
      "numAnalysisThreads=1,numSearchThreads=,numSearchThreadsPerAnalysisThread=8,"
          + "maxBoardXSizeForNNBuffer=19,maxBoardYSizeForNNBuffer=19,requireMaxBoardSize=true";

  private static final List<String> ASKED =
      List.of("katago", "analysis", "-config", "a.cfg", "-model", "m");

  private static List<String> with(String overrides) {
    return List.of(
        "katago", "analysis", "-config", "a.cfg", "-model", "m", "-override-config", overrides);
  }

  private static Map<String, String> study(List<String> launch, List<String> asked, String... cfg) {
    return KataGoCommandSpec.parse(StudyLaunch.of(launch, asked, f -> List.of(cfg)))
        .effectiveOverrides();
  }

  @Test
  void everyBoardSizeIsAllowedAndManyPositionsAreSearchedAtOnce() {
    Map<String, String> study =
        study(
            with(COACH + ",nnMaxBatchSize=8"),
            ASKED,
            "numAnalysisThreads = 2",
            "numSearchThreadsPerAnalysisThread = 16");
    assertEquals("false", study.get("requireMaxBoardSize"));
    assertEquals("8", study.get("numAnalysisThreads"));
    assertEquals("16", study.get("numSearchThreadsPerAnalysisThread"));
    assertEquals("64", study.get("nnMaxBatchSize"));
    assertEquals("19", study.get("maxBoardXSizeForNNBuffer"));
  }

  @Test
  void theOtherNameOfTheThreadsIsPutUnderTheOneInUse() {
    Map<String, String> study =
        study(
            with(COACH + ",nnMaxBatchSize=8"),
            ASKED,
            "numAnalysisThreads = 2",
            "numSearchThreads = 4");
    assertEquals("4", study.get("numSearchThreadsPerAnalysisThread"));
    assertEquals("", study.get("numSearchThreads"));
  }

  @Test
  void applesBuildKeepsItsOneSizeOfBatch() {
    Map<String, String> study =
        study(
            with(COACH + ",nnMaxBatchSize=4,metalPadBatch=true"),
            ASKED,
            "numAnalysisThreads = 2",
            "numSearchThreadsPerAnalysisThread = 16");
    assertEquals("4", study.get("nnMaxBatchSize"));
    assertEquals("8", study.get("numAnalysisThreads"));
  }

  @Test
  void theUsersOwnThreadsAreKept() {
    List<String> own = with("numAnalysisThreads=3,numSearchThreadsPerAnalysisThread=5");
    Map<String, String> study =
        study(with(COACH + ",nnMaxBatchSize=8"), own, "numAnalysisThreads = 2");
    assertEquals("3", study.get("numAnalysisThreads"));
    assertEquals("5", study.get("numSearchThreadsPerAnalysisThread"));
  }

  @Test
  void aCommandNobodyCanReadStaysAsItIs() {
    List<String> remote = List.of("ssh", "somewhere", "katago");
    assertSame(remote, StudyLaunch.of(remote, remote, f -> List.of()));
  }
}
