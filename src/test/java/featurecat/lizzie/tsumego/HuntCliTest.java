package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HuntCliTest {
  @Test
  void optionsComeBeforeTheEngineCommand() {
    HuntCli.Options o =
        HuntCli.parse(
            new String[] {
              "--out",
              "hunt",
              "--samples",
              "s.txt",
              "--visits",
              "800",
              "--parallel",
              "3",
              "--minutes",
              "1.5",
              "--",
              "katago",
              "analysis",
              "-model",
              "net.bin.gz"
            });
    assertEquals(Path.of("hunt"), o.out);
    assertEquals(Path.of("s.txt"), o.samples);
    assertEquals(800, o.visits);
    assertEquals(3, o.parallel);
    assertEquals(1.5, o.minutes);
    assertEquals(List.of("katago", "analysis", "-model", "net.bin.gz"), o.engine);
  }

  @Test
  void defaultsAreTheStandardSettings() {
    HuntCli.Options o = HuntCli.parse(new String[] {"--out", "hunt", "--", "katago", "analysis"});
    assertEquals(TrapHunt.Settings.standard().visits, o.visits);
    assertEquals(TrapHunt.Settings.standard().parallel, o.parallel);
    assertEquals(null, o.samples);
  }

  @Test
  void anOutputFolderAndAnEngineAreNeeded() {
    assertThrows(
        IllegalArgumentException.class, () -> HuntCli.parse(new String[] {"--out", "hunt"}));
    assertThrows(
        IllegalArgumentException.class, () -> HuntCli.parse(new String[] {"--", "katago"}));
    assertThrows(
        IllegalArgumentException.class,
        () -> HuntCli.parse(new String[] {"--speed", "1", "--", "katago"}));
  }

  @Test
  void anEngineThatCannotStartEndsTheRunWithItsReason(@TempDir Path dir) throws Exception {
    HuntCli.Options o = HuntCli.parse(new String[] {"--out", dir.toString(), "--", "katago"});
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int found =
        HuntCli.run(
            o,
            () -> {
              throw new IOException("no katago here");
            },
            new PrintStream(bytes, true, StandardCharsets.UTF_8));
    assertEquals(0, found);
    String text = bytes.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains("stopped: no katago here"), text);
  }

  @Test
  void loopsAndThreadsCanBeSetForMeasuring() {
    HuntCli.Options o =
        HuntCli.parse(
            new String[] {
              "--out", "x", "--loops", "2", "--threads", "4x16", "--", "katago", "-config", "a.cfg"
            });
    assertEquals(2, o.loops);
    assertEquals(HuntLibrary.Source.BOTH, o.source);
    assertEquals(
        HuntLibrary.Source.REMIX,
        HuntCli.parse(new String[] {"--out", "x", "--source", "remix", "--", "katago"}).source);
    assertEquals(
        List.of(
            "katago",
            "-config",
            "a.cfg",
            "-override-config",
            "numAnalysisThreads=4,numSearchThreads=16"),
        o.command(f -> List.of("numAnalysisThreads = 2", "numSearchThreads = 16")));
    HuntCli.Options keep =
        HuntCli.parse(
            new String[] {"--out", "x", "--threads", "keep", "--", "katago", "-config", "a.cfg"});
    assertEquals(
        List.of("katago", "-config", "a.cfg"),
        keep.command(f -> List.of("numAnalysisThreads = 2", "numSearchThreads = 16")));
    assertEquals(HuntLibrary.LOOPS, HuntCli.parse(new String[] {"--out", "x", "--", "k"}).loops);
  }

  @Test
  void ranksAreNamedAsTheHumanProfiles() {
    assertEquals("rank_7d", HuntCli.rankName(TrapHunt.rankIndex("rank_7d")));
    assertEquals("beyond rank_9d", HuntCli.rankName(TrapHunt.RANKS.length));
    assertEquals("not rated", HuntCli.rankName(TrapHunt.NOT_RATED));
  }
}
