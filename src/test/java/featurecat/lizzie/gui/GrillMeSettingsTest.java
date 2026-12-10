package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrillMeSettingsTest {
  @Test
  void hintsAreHiddenAndClawdPopUpsAndRoastsAreOnByDefault() throws Exception {
    GrillMeSettings settings = new GrillMeSettings(() -> null);
    assertFalse(settings.hints(), "winrate, graph and candidates stay hidden");
    assertTrue(settings.clawd().isOn());
    assertTrue(settings.popups());
    assertTrue(settings.roast());

    CoachClawdTest.SavingConfig config = CoachClawdTest.SavingConfig.create();
    GrillMeSettings saved = new GrillMeSettings(() -> config);
    assertFalse(saved.hints());
    assertTrue(saved.popups());
  }

  @Test
  void eachSwitchIsSavedInTheUiConfigOnlyWhenItChanges() throws Exception {
    CoachClawdTest.SavingConfig config = CoachClawdTest.SavingConfig.create();
    GrillMeSettings settings = new GrillMeSettings(() -> config);

    settings.set(GrillMeSettings.Option.HINTS, true);
    settings.set(GrillMeSettings.Option.ROAST, false);
    settings.set(GrillMeSettings.Option.ROAST, false);

    assertTrue(config.uiConfig.getBoolean("grill-me-hints"));
    assertFalse(config.uiConfig.getBoolean("grill-me-roast"));
    assertEquals(2, config.saves, "an unchanged value is not saved again");
    GrillMeSettings reread = new GrillMeSettings(() -> config);
    assertTrue(reread.hints());
    assertFalse(reread.roast());
  }

  @Test
  void grillMeHasItsOwnClawdSwitchApartFromTheAiCoach() throws Exception {
    CoachClawdTest.SavingConfig config = CoachClawdTest.SavingConfig.create();
    ClawdSetting coach = new ClawdSetting(() -> config);
    coach.setOn(false);

    GrillMeSettings settings = new GrillMeSettings(() -> config);
    assertTrue(settings.clawd().isOn(), "hiding him in the coach keeps him in Grill Me");
    settings.set(GrillMeSettings.Option.CLAWD, false);
    assertFalse(settings.isOn(GrillMeSettings.Option.CLAWD));
    assertFalse(config.uiConfig.getBoolean(ClawdSetting.GRILL_ME_KEY));
    coach.setOn(true);
    assertFalse(settings.clawd().isOn());
  }
}
