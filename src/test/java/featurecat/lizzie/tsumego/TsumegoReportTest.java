package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class TsumegoReportTest {
  private static final byte B = TsumegoPosition.BLACK;

  private static ResourceBundle english() throws IOException {
    try (InputStream in =
        TsumegoReportTest.class.getResourceAsStream("/l10n/DisplayStrings.properties")) {
      return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
    }
  }

  private static TsumegoSolution solve(TsumegoPosition p) {
    return new TsumegoSolver(2_000_000, 16).solve(p, B);
  }

  @Test
  void cleanKillNamesTheUniqueAnswer() throws IOException {
    TsumegoReport report = new TsumegoReport(english()::getString);
    TsumegoSolution s = solve(TsumegoPosition.parse(B, "...OX#", "OOOOX#", "XXXXX#", "######"));
    assertEquals("Clean kill", report.headline(s, true, "Black"));
    List<String> lines = report.details(s, 19, 0.5);
    // The diagram's top row is row 19 of the board.
    assertEquals("First moves that work: B19", lines.get(0));
    assertEquals("The answer is unique.", lines.get(1));
    assertTrue(lines.get(2).startsWith("Main line: B19"), lines.get(2));
  }

  @Test
  void stoppedSolveSaysWhyItIsNotProven() throws IOException {
    TsumegoReport report = new TsumegoReport(english()::getString);
    TsumegoSolver solver = new TsumegoSolver(2_000_000, 12);
    solver.setCancelled(() -> true);
    TsumegoSolution s =
        solver.solve(TsumegoPosition.parse(B, "...OX#", "OOOOX#", "XXXXX#", "######"), B);
    assertFalse(s.complete());
    assertEquals("Not proven", report.headline(s, true, "Black"));
    assertEquals("Stopped before a proof was found.", report.details(s, 19, 0.1, true).get(0));
    String timeUp = report.details(s, 19, 30, false).get(0);
    assertTrue(timeUp.startsWith("Not proven within the time limit"), timeUp);
  }

  @Test
  void koSaysWhoNeedsHowManyThreats() throws IOException {
    TsumegoReport report = new TsumegoReport(english()::getString);
    TsumegoSolution s = solve(TsumegoPosition.parse(B, ".O.OX#", "OOOXX#", "XXXXX#", "######"));
    assertEquals("Ko", report.headline(s, true, "Black"));
    assertEquals(
        "The attacker takes the ko first and wins it with as many ko threats as the defender.",
        report.details(s, 19, 0).get(0));
  }

  @Test
  void defenderToMoveThatCannotLiveIsDead() throws IOException {
    TsumegoReport report = new TsumegoReport(english()::getString);
    // Black surrounds two white stones with no room for eyes; White to play.
    TsumegoPosition p = TsumegoPosition.parse(B, "OO.X#", "XXXX#", "#####");
    TsumegoSolution s = new TsumegoSolver(2_000_000, 16).solve(p, TsumegoPosition.WHITE);
    assertEquals("Dead whatever White plays", report.headline(s, false, "White"));
  }

  @Test
  void coordinatesSkipTheLetterI() {
    assertEquals("A19", TsumegoReport.coordinate(0, 0, 19));
    assertEquals("J1", TsumegoReport.coordinate(8, 18, 19));
    assertEquals("T10", TsumegoReport.coordinate(18, 9, 19));
  }

  @Test
  void columnsPastZAreNumberedAsOnLizziesBoard() {
    assertEquals("J10", TsumegoReport.coordinate(8, 9, 19));
    assertEquals("Z1", TsumegoReport.coordinate(24, 28, 29));
    assertEquals("29-1", TsumegoReport.coordinate(28, 28, 29));
  }
}
