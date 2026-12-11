package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import featurecat.lizzie.Config;
import java.lang.reflect.Field;
import org.junit.jupiter.api.Test;

/** Only a change of the rules analysis is sent with stops a running analysis. */
class AnalysisRulesSignatureTest {
  private static final String CHINESE =
      "{\"friendlyPassOk\":true,\"scoring\":\"AREA\",\"ko\":\"SIMPLE\",\"whiteHandicapBonus\":\"N\","
          + "\"suicide\":false,\"tax\":\"NONE\",\"hasButton\":false}";
  private static final String CHINESE_REPORTED =
      "= {\"hasButton\": false, \"ko\": \"SIMPLE\", \"scoring\": \"AREA\", \"suicide\": false,"
          + " \"tax\": \"NONE\", \"whiteHandicapBonus\": \"N\", \"friendlyPassOk\": true}";
  private static final String JAPANESE_REPORTED =
      "= {\"hasButton\": false, \"ko\": \"SIMPLE\", \"scoring\": \"TERRITORY\", \"suicide\": false,"
          + " \"tax\": \"SEKI\", \"whiteHandicapBonus\": \"0\", \"friendlyPassOk\": false}";

  @Test
  void kataGosFirstReportOfTheRulesAlreadyInUseChangesNothing() throws Exception {
    Config config = config();
    config.autoLoadKataRules = true;
    config.kataRules = CHINESE;
    String sent = AnalysisRulesSignature.of(config);

    config.currentKataGoRules = CHINESE_REPORTED;

    assertEquals(sent, AnalysisRulesSignature.of(config));
  }

  @Test
  void makingOtherRulesTheDefaultLeavesTheGamesOwnRulesAlone() throws Exception {
    Config config = config();
    config.currentKataGoRules = JAPANESE_REPORTED;
    config.autoLoadKataRules = true;
    config.kataRules = CHINESE;
    String sent = AnalysisRulesSignature.of(config);

    config.kataRules = "{\"scoring\":\"AREA\",\"ko\":\"POSITIONAL\"}";
    config.autoLoadKataRules = false;

    assertEquals(sent, AnalysisRulesSignature.of(config));
  }

  @Test
  void aRealChangeOfTheRulesInUseStillCounts() throws Exception {
    Config config = config();
    config.currentKataGoRules = CHINESE_REPORTED;
    String chinese = AnalysisRulesSignature.of(config);

    config.currentKataGoRules = JAPANESE_REPORTED;
    assertNotEquals(chinese, AnalysisRulesSignature.of(config));

    config.analysisUseCurrentRules = false;
    config.analysisSpecificRules = "";
    String tromp = AnalysisRulesSignature.of(config);
    config.currentKataGoRules = CHINESE_REPORTED;
    assertEquals(tromp, AnalysisRulesSignature.of(config), "the engine's rules are not used");
    config.analysisSpecificRules = CHINESE;
    assertNotEquals(tromp, AnalysisRulesSignature.of(config));
  }

  @Test
  void withoutStartupRulesKataGosReportOfTrompTaylorChangesNothing() throws Exception {
    Config config = config();
    config.autoLoadKataRules = false;
    String sent = AnalysisRulesSignature.of(config); // the request went out as "tromp-taylor"

    config.currentKataGoRules =
        "= {\"hasButton\": false, \"ko\": \"POSITIONAL\", \"scoring\": \"AREA\","
            + " \"suicide\": true, \"tax\": \"NONE\", \"whiteHandicapBonus\": \"0\","
            + " \"friendlyPassOk\": false}";

    assertEquals(sent, AnalysisRulesSignature.of(config));
  }

  @Test
  void rulesTextIsComparedAsRulesNotAsText() {
    String chinese = AnalysisRulesSignature.canonical(CHINESE);
    assertEquals(chinese, AnalysisRulesSignature.canonical(CHINESE_REPORTED));
    assertEquals(chinese, AnalysisRulesSignature.canonical("Chinese"));
    assertEquals(
        AnalysisRulesSignature.canonical("tromp-taylor"), AnalysisRulesSignature.canonical(null));
    assertEquals(
        AnalysisRulesSignature.canonical("tromp-taylor"), AnalysisRulesSignature.canonical(" = "));
    assertEquals("not rules", AnalysisRulesSignature.canonical("Not Rules"));
  }

  private static Config config() throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    Config config = (Config) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Config.class);
    config.analysisUseCurrentRules = true;
    return config;
  }
}
