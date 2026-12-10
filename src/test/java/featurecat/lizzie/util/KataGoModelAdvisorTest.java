package featurecat.lizzie.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.util.KataGoAutoSetupHelper.RemoteWeightInfo;
import featurecat.lizzie.util.KataGoAutoSetupHelper.TransformerTier;
import java.util.List;
import org.junit.jupiter.api.Test;

class KataGoModelAdvisorTest {
  private static final String BASE =
      "https://media.katagotraining.org/uploaded/networks/models/kata1/";

  private static RemoteWeightInfo row(
      String file, String elo, long size, String minVersion, TransformerTier tier) {
    return new RemoteWeightInfo(
        "test",
        file,
        BASE + file,
        "2026-01-01",
        elo,
        false,
        false,
        "a".repeat(64),
        size,
        minVersion,
        tier);
  }

  private static final RemoteWeightInfo STRONG =
      row("strong.bin.gz", "14000", 260_000_000L, "1.17.0", TransformerTier.STRONGEST);
  private static final RemoteWeightInfo BALANCED =
      row("balanced.bin.gz", "13500", 94_000_000L, "1.17.0", TransformerTier.BALANCED);
  private static final RemoteWeightInfo LIGHT =
      row("light.bin.gz", "13000", 38_000_000L, "1.17.0", TransformerTier.LIGHTWEIGHT);

  @Test
  void picksTheStrongestSafeNetworkAndOffersALighterOne() {
    KataGoModelAdvisor.Advice a =
        KataGoModelAdvisor.advise(List.of(LIGHT, STRONG, BALANCED), "1.18.2", "1.18.2", "", -1);
    assertEquals(STRONG, a.best());
    assertEquals(BALANCED, a.lighterThan(STRONG));
    assertEquals(LIGHT, a.lighterThan(BALANCED));
    assertNull(a.lighterThan(LIGHT));
  }

  /** Rows as fetched when katagotraining.org named {@code strongest} as its strongest network. */
  private static List<RemoteWeightInfo> online(
      RemoteWeightInfo strongest, RemoteWeightInfo... rows) {
    return KataGoAutoSetupHelper.withOfficialStrongest(List.of(rows), strongest);
  }

  private static KataGoModelAdvisor.Outcome outcome(List<RemoteWeightInfo> rows, String current) {
    return KataGoModelAdvisor.outcome(
        rows, KataGoModelAdvisor.advise(rows, "1.18.2", "1.18.2", current, -1), current);
  }

  @Test
  void neverRecommendsTheCurrentNetworkAndKnowsWhenItIsBest() {
    List<RemoteWeightInfo> rows = online(STRONG, STRONG, BALANCED);
    assertEquals(KataGoModelAdvisor.Outcome.UP_TO_DATE, outcome(rows, "strong.bin.gz"));
    assertEquals(KataGoModelAdvisor.Outcome.OFFER, outcome(rows, "balanced.bin.gz"));
    assertEquals(
        BALANCED, KataGoModelAdvisor.advise(rows, "1.18.2", "1.18.2", "strong.bin.gz", -1).best());
    assertEquals(KataGoModelAdvisor.Outcome.OFFER, outcome(rows, "custom.bin.gz"));
    assertEquals(KataGoModelAdvisor.Outcome.OFFER, outcome(rows, ""));
  }

  @Test
  void withoutKatagoTrainingTheCheckSaysSoInsteadOfUpToDate() {
    // Only the built-in rows: the current one ranks first among them, but a newer official
    // network may exist, so "up to date" would be a guess.
    List<RemoteWeightInfo> builtIn = List.of(STRONG, BALANCED, LIGHT);
    assertEquals(KataGoModelAdvisor.Outcome.UNREACHABLE, outcome(builtIn, "strong.bin.gz"));
    // Nor is an older built-in network offered to someone on a newer one.
    assertEquals(KataGoModelAdvisor.Outcome.UNREACHABLE, outcome(builtIn, "newer.bin.gz"));
  }

  @Test
  void neverOffersANetworkRankedBelowTheCurrentOne() {
    RemoteWeightInfo current =
        row("current.bin.gz", "14600", 260_000_000L, "1.17.0", TransformerTier.UNTIERED);
    // Rated higher but without a published SHA-256, so it cannot be installed safely.
    RemoteWeightInfo unverified =
        new RemoteWeightInfo(
            "test", "newer.bin.gz", BASE + "newer.bin.gz", "2026-12-03", "14700", false, true);
    List<RemoteWeightInfo> rows = online(current, current, unverified, STRONG, BALANCED);
    assertEquals(KataGoModelAdvisor.Outcome.UP_TO_DATE, outcome(rows, "current.bin.gz"));
  }

  @Test
  void upToDateOnlyWhenNothingRanksAboveTheCurrentNetwork() {
    List<RemoteWeightInfo> rows = online(STRONG, STRONG, BALANCED);
    // Not enough disk for anything: the strongest network exists but cannot be offered.
    KataGoModelAdvisor.Advice full = KataGoModelAdvisor.advise(rows, "1.18.2", "1.18.2", "", 0);
    assertEquals(
        KataGoModelAdvisor.Outcome.NO_CANDIDATE,
        KataGoModelAdvisor.outcome(rows, full, "balanced.bin.gz"));
    assertEquals(
        KataGoModelAdvisor.Outcome.NO_CANDIDATE,
        KataGoModelAdvisor.outcome(rows, full, "default.bin.gz"));
    assertEquals(
        KataGoModelAdvisor.Outcome.UP_TO_DATE,
        KataGoModelAdvisor.outcome(rows, full, "strong.bin.gz"));
  }

  @Test
  void rejectsUnsafeIncompatibleOrTooLargeNetworks() {
    RemoteWeightInfo http =
        new RemoteWeightInfo(
            "t",
            "x.bin.gz",
            "http://media.katagotraining.org/x.bin.gz",
            "",
            "15000",
            false,
            false,
            "a".repeat(64),
            10,
            "",
            TransformerTier.NONE);
    RemoteWeightInfo foreign =
        new RemoteWeightInfo(
            "t",
            "y.bin.gz",
            "https://example.com/y.bin.gz",
            "",
            "15000",
            false,
            false,
            "a".repeat(64),
            10,
            "",
            TransformerTier.NONE);
    RemoteWeightInfo noDigest =
        new RemoteWeightInfo(
            "t",
            "z.bin.gz",
            BASE + "z.bin.gz",
            "",
            "15000",
            false,
            false,
            "",
            10,
            "",
            TransformerTier.NONE);
    RemoteWeightInfo future = row("future.bin.gz", "16000", 10, "9.0.0", TransformerTier.UNTIERED);
    KataGoModelAdvisor.Advice a =
        KataGoModelAdvisor.advise(
            List.of(http, foreign, noDigest, future, LIGHT), "1.18.2", "1.18.2", "", -1);
    assertEquals(List.of(LIGHT), a.candidates());
    assertEquals(4, a.rejected().size());
    long disk = 100_000_000L + KataGoModelAdvisor.DISK_RESERVE_BYTES;
    assertEquals(
        BALANCED,
        KataGoModelAdvisor.advise(List.of(STRONG, BALANCED), "1.18.2", "1.18.2", "", disk).best());
  }

  @Test
  void unknownEngineVersionFallsBackToTheBundledVersion() {
    assertEquals(
        0, KataGoModelAdvisor.advise(List.of(STRONG), "", "1.16.0", "", -1).candidates().size());
    assertEquals(STRONG, KataGoModelAdvisor.advise(List.of(STRONG), "", "1.18.2", "", -1).best());
    assertTrue(KataGoModelAdvisor.compareVersions("v1.18.2", "1.17.0") > 0);
  }

  @Test
  void rowsWithoutEloRankByTier() {
    RemoteWeightInfo a = row("a.bin.gz", "", 10, "", TransformerTier.BALANCED);
    RemoteWeightInfo b = row("b.bin.gz", "", 10, "", TransformerTier.STRONGEST);
    assertEquals(b, KataGoModelAdvisor.advise(List.of(a, b), "1.18.2", "1.18.2", "", -1).best());
    assertEquals(14000.0, KataGoModelAdvisor.elo(STRONG), 1e-9);
    assertEquals(13500.0, KataGoModelAdvisor.elo(row("c", "13500 ± 20", 1, "", null)), 1e-9);
  }
}
