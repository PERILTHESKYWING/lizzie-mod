package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.List;
import org.junit.jupiter.api.Test;

class HuntEngineCommandTest {
  private static final List<String> EXAMPLE_CONFIG =
      List.of(
          "# Analysis config",
          "numAnalysisThreads = 2   # positions at once",
          "numSearchThreadsPerAnalysisThread = 16",
          "nnMaxBatchSize = 64");

  private static List<String> command(String... extra) {
    List<String> c =
        new java.util.ArrayList<>(
            List.of("katago", "analysis", "-config", "a.cfg", "-model", "b28.bin.gz"));
    c.addAll(List.of(extra));
    return c;
  }

  @Test
  void twoWideSearchesBecomeEightThinOnesWithTheSameThreadsUnderTheConfigsOwnKey() {
    List<String> tuned = HuntEngineCommand.tuned(command(), f -> EXAMPLE_CONFIG);
    assertEquals(
        command("-override-config", "numAnalysisThreads=8,numSearchThreadsPerAnalysisThread=4"),
        tuned);
  }

  @Test
  void anOverrideOfTheUsersOwnIsKept() {
    List<String> tuned =
        HuntEngineCommand.tuned(
            command("-override-config", "maxVisits=500"),
            f -> List.of("numAnalysisThreads = 1", "numSearchThreads = 6"));
    assertEquals(
        command("-override-config", "maxVisits=500,numAnalysisThreads=6,numSearchThreads=1"),
        tuned);
  }

  @Test
  void aCommandThatAlreadyChoosesItsThreadsOrCannotBeReadStaysAsItIs() {
    List<String> own = command("-override-config", "numSearchThreads=2");
    assertSame(own, HuntEngineCommand.tuned(own, f -> EXAMPLE_CONFIG));
    List<String> flag = command("-analysis-threads", "4");
    assertSame(flag, HuntEngineCommand.tuned(flag, f -> List.of("numSearchThreads = 8")));
    List<String> missing = command();
    assertSame(
        missing,
        HuntEngineCommand.tuned(
            missing,
            f -> {
              throw new NoSuchFileException(f.toString());
            }));
    List<String> wide = command();
    assertSame(
        wide,
        HuntEngineCommand.tuned(
            wide, f -> List.of("numAnalysisThreads = 8", "numSearchThreads = 2")));
    List<String> noConfig = List.of("katago", "analysis", "-model", "m.bin.gz");
    assertSame(noConfig, HuntEngineCommand.tuned(noConfig, f -> EXAMPLE_CONFIG));
  }

  @Test
  void readsCommentsAndSpacesTheWayKataGoDoes() throws IOException {
    assertEquals(
        "2",
        HuntEngineCommand.keys(List.of("  numAnalysisThreads=2#two", "# numAnalysisThreads = 9"))
            .get("numAnalysisThreads"));
  }
}
