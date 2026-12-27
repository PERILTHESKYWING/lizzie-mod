package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
  void twoWideSearchesBecomeSixteenThatKeepHalfTheirThreadsUnderTheConfigsOwnKey() {
    List<String> tuned = HuntEngineCommand.tuned(command(), f -> EXAMPLE_CONFIG);
    assertEquals(
        command("-override-config", "numAnalysisThreads=16,numSearchThreadsPerAnalysisThread=8"),
        tuned);
  }

  @Test
  void manyPositionsGetOneThreadEachAsManyAsTheHuntsThreadsInAll() {
    assertEquals(
        command("-override-config", "numAnalysisThreads=128,numSearchThreadsPerAnalysisThread=1"),
        HuntEngineCommand.oneThreadPerSearch(command(), f -> EXAMPLE_CONFIG));
    // A small CPU config: 1 search of 4 threads may grow to 16 threads, 16 searches of 1.
    assertEquals(
        command("-override-config", "numAnalysisThreads=16,numSearchThreads=1"),
        HuntEngineCommand.oneThreadPerSearch(
            command(), f -> List.of("numAnalysisThreads = 1", "numSearchThreads = 4")));
    List<String> wide = command();
    assertSame(
        wide,
        HuntEngineCommand.oneThreadPerSearch(
            wide, f -> List.of("numAnalysisThreads = 128", "numSearchThreads = 1")));
    List<String> own = command("-override-config", "numSearchThreads=2");
    assertSame(own, HuntEngineCommand.oneThreadPerSearch(own, f -> EXAMPLE_CONFIG));
  }

  @Test
  void aFewWideSearchesAtOnceKeepTheConfigsThreadsEach() {
    assertEquals(
        command("-override-config", "numAnalysisThreads=8,numSearchThreadsPerAnalysisThread=16"),
        HuntEngineCommand.atOnce(command(), 12, f -> EXAMPLE_CONFIG));
    assertEquals(
        command("-override-config", "numAnalysisThreads=4,numSearchThreads=4"),
        HuntEngineCommand.atOnce(
            command(), 12, f -> List.of("numAnalysisThreads = 1", "numSearchThreads = 4")));
    assertEquals(
        command("-override-config", "numAnalysisThreads=32,numSearchThreads=1"),
        HuntEngineCommand.atOnce(
            command(), 12, f -> List.of("numAnalysisThreads = 32", "numSearchThreads = 1")));
    List<String> own = command("-override-config", "numSearchThreads=2");
    assertSame(own, HuntEngineCommand.atOnce(own, 12, f -> EXAMPLE_CONFIG));
  }

  @Test
  void anOverrideOfTheUsersOwnIsKept() {
    List<String> tuned =
        HuntEngineCommand.tuned(
            command("-override-config", "maxVisits=500"),
            f -> List.of("numAnalysisThreads = 1", "numSearchThreads = 6"));
    assertEquals(
        // 6 threads may grow to 24: 16 searches of 1.
        command("-override-config", "maxVisits=500,numAnalysisThreads=16,numSearchThreads=1"),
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
            wide, f -> List.of("numAnalysisThreads = 16", "numSearchThreads = 2")));
    List<String> noConfig = List.of("katago", "analysis", "-model", "m.bin.gz");
    assertSame(noConfig, HuntEngineCommand.tuned(noConfig, f -> EXAMPLE_CONFIG));
  }

  @Test
  void explicitThreadsForMeasuringUseTheConfigsKeyToo() {
    assertEquals(
        command("-override-config", "numAnalysisThreads=4,numSearchThreadsPerAnalysisThread=16"),
        HuntEngineCommand.withThreads(command(), 4, 16, f -> EXAMPLE_CONFIG));
  }

  @Test
  void aConfigInAnotherEncodingIsStillRead(@TempDir Path dir) throws IOException {
    Path cfg = dir.resolve("a.cfg");
    // A GBK comment is not valid UTF-8; the keys are plain ASCII.
    byte[] comment = {'#', ' ', (byte) 0xC4, (byte) 0xE3, '\n'};
    byte[] keys =
        "numAnalysisThreads = 2\nnumSearchThreads = 16\n".getBytes(StandardCharsets.US_ASCII);
    byte[] all = new byte[comment.length + keys.length];
    System.arraycopy(comment, 0, all, 0, comment.length);
    System.arraycopy(keys, 0, all, comment.length, keys.length);
    Files.write(cfg, all);
    List<String> c = List.of("katago", "analysis", "-config", cfg.toString());
    assertEquals(
        List.of(
            "katago",
            "analysis",
            "-config",
            cfg.toString(),
            "-override-config",
            "numAnalysisThreads=16,numSearchThreads=8"),
        HuntEngineCommand.tuned(c, HuntEngineCommand.FILES));
  }

  @Test
  void readsCommentsAndSpacesTheWayKataGoDoes() throws IOException {
    assertEquals(
        "2",
        HuntEngineCommand.keys(List.of("  numAnalysisThreads=2#two", "# numAnalysisThreads = 9"))
            .get("numAnalysisThreads"));
  }
}
