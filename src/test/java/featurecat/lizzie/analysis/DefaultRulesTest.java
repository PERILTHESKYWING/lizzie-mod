package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import java.nio.file.Files;
import java.util.Optional;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class DefaultRulesTest {
  private static final KataGoRules CHINESE = KataGoRules.parse("chinese").orElseThrow();
  private static final KataGoRules JAPANESE = KataGoRules.parse("japanese").orElseThrow();

  @Test
  void aConfigWithoutDefaultRulesGetsChineseOnce() {
    JSONObject ui = new JSONObject().put("auto-load-kata-rules", false);

    assertTrue(DefaultRules.adoptOutOfTheBoxDefault(ui));

    assertTrue(ui.getBoolean("auto-load-kata-rules"));
    assertTrue(
        KataGoRules.parse(ui.getString("kata-rules")).orElseThrow().semanticallyEquals(CHINESE));
    assertEquals("CHINESE", ui.getString(RulePreset.CHOSEN_KEY));

    // A config edited by hand to have no default afterwards keeps none.
    ui.put("auto-load-kata-rules", false);
    assertFalse(DefaultRules.adoptOutOfTheBoxDefault(ui));
    assertFalse(ui.getBoolean("auto-load-kata-rules"));
  }

  @Test
  void aDefaultAlreadyChosenIsKept() {
    JSONObject ui =
        new JSONObject()
            .put("auto-load-kata-rules", true)
            .put("kata-rules", "japanese")
            .put(RulePreset.CHOSEN_KEY, "JAPANESE");

    assertTrue(DefaultRules.adoptOutOfTheBoxDefault(ui), "only the marker is added");

    assertEquals("japanese", ui.getString("kata-rules"));
    assertEquals("JAPANESE", ui.getString(RulePreset.CHOSEN_KEY));
  }

  @Test
  void anUnreadableDefaultIsReplaced() {
    JSONObject ui =
        new JSONObject().put("auto-load-kata-rules", true).put("kata-rules", "not-rules");

    DefaultRules.adoptOutOfTheBoxDefault(ui);

    assertTrue(
        KataGoRules.parse(ui.getString("kata-rules")).orElseThrow().semanticallyEquals(CHINESE));
  }

  @Test
  void theDefaultIsTheStartupRulesWhileTheyAreSwitchedOn() throws Exception {
    Config config = ConfigTestHelper.createForTests(Files.createTempDirectory("default-rules"));
    config.kataRules = "japanese";
    config.autoLoadKataRules = false;
    assertEquals(Optional.empty(), DefaultRules.of(config));
    config.autoLoadKataRules = true;
    assertTrue(DefaultRules.of(config).orElseThrow().semanticallyEquals(JAPANESE));
    assertEquals(Optional.empty(), DefaultRules.of(null));
  }

  @Test
  void anEngineNeedsTheDefaultUnlessItHasThemOrRulesAreOnTheirWay() {
    EngineRulesResult idle = EngineRulesResult.idle();
    assertTrue(DefaultRules.engineNeeds(idle, CHINESE));
    assertTrue(DefaultRules.engineNeeds(null, CHINESE));
    assertFalse(DefaultRules.engineNeeds(idle, null), "no default, nothing to do");

    EngineRulesResult settingChinese = EngineRulesResult.pending(1, CHINESE, null, true, true);
    assertFalse(DefaultRules.engineNeeds(settingChinese, CHINESE));
    EngineRulesResult settingJapanese = EngineRulesResult.pending(1, JAPANESE, null, true, true);
    assertFalse(
        DefaultRules.engineNeeds(settingJapanese, CHINESE),
        "rules just picked for the game are not replaced on their way");

    assertFalse(DefaultRules.engineNeeds(settingChinese.confirmed(CHINESE), CHINESE));
    assertTrue(DefaultRules.engineNeeds(settingChinese.confirmed(JAPANESE), CHINESE));
    assertTrue(
        DefaultRules.engineNeeds(
            settingChinese.failed(
                EngineRulesResult.Status.SET_FAILED, EngineRulesResult.Reason.SET_TIMEOUT),
            CHINESE));
    assertFalse(
        DefaultRules.engineNeeds(
            settingChinese.unconfirmed(EngineRulesResult.Reason.QUERY_UNSUPPORTED), CHINESE),
        "set, only not read back");
    assertTrue(
        DefaultRules.engineNeeds(
            settingJapanese.unconfirmed(EngineRulesResult.Reason.QUERY_UNSUPPORTED), CHINESE));
  }

  @Test
  void anEngineThatTurnedTheDefaultDownIsNotAskedForEveryNewGame() {
    EngineRulesResult settingChinese = EngineRulesResult.pending(1, CHINESE, null, true, true);
    EngineRulesResult settingJapanese = EngineRulesResult.pending(1, JAPANESE, null, true, true);
    assertFalse(
        DefaultRules.engineNeeds(
            settingChinese.failed(
                EngineRulesResult.Status.SET_FAILED, EngineRulesResult.Reason.SET_REJECTED),
            CHINESE));
    assertTrue(
        DefaultRules.engineNeeds(
            settingJapanese.failed(
                EngineRulesResult.Status.SET_FAILED, EngineRulesResult.Reason.SET_REJECTED),
            CHINESE),
        "other rules turned down say nothing about the default");
    assertFalse(
        DefaultRules.engineNeeds(
            settingJapanese.failed(
                EngineRulesResult.Status.SET_FAILED, EngineRulesResult.Reason.SET_UNSUPPORTED),
            CHINESE));
  }
}
