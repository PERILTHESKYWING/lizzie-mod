package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class TsumegoHuntDialogTest {
  private final ResourceBundle bundle =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);

  @Test
  void theNoteSaysWhenTheBestResultIsAKoOrAnApproachKo() {
    assertEquals("", TsumegoHuntDialog.koNote(bundle, 0));
    assertEquals("Best result: ko.", TsumegoHuntDialog.koNote(bundle, 1));
    assertEquals("Best result: approach ko, one move short.", TsumegoHuntDialog.koNote(bundle, 2));
    assertEquals("Best result: approach ko, two moves short.", TsumegoHuntDialog.koNote(bundle, 3));
  }

  @Test
  void theStatusLineSaysHowFarTheHuntIsAndWhyItStopped() {
    assertEquals(
        "120 positions tried, 2 problems found.", TsumegoHuntDialog.statusText(bundle, 120, 2, ""));
    assertEquals(
        "0 positions tried, 0 problems found. Stopped: no engine",
        TsumegoHuntDialog.statusText(bundle, 0, 0, "no engine"));
  }
}
