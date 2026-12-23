package featurecat.lizzie;

import org.json.JSONObject;

/**
 * Clears what a window look the mod no longer has left in the ui section of config.txt, so someone
 * who had it switched on opens with the look they used before it.
 */
final class RetiredLook {
  private static final String ON = "xianjing-style";
  private static final String APPLE_BEFORE = "xianjing-apple-style-before";
  private static final String MORANDI_BEFORE = "xianjing-morandi-before";

  private RetiredLook() {}

  /**
   * Call before the look switches are read. The retired look turned the Apple-style and Morandi
   * switches off and noted how they were; they go back to that, and without a note stay as they
   * are, which is the standard light look.
   */
  static void migrate(JSONObject ui) {
    if (ui.optBoolean(ON, false)) {
      if (ui.has(APPLE_BEFORE)) {
        ui.put("is-apple-style", ui.optBoolean(APPLE_BEFORE, false));
      }
      if (ui.has(MORANDI_BEFORE)) {
        ui.put("use-morandi-colors", ui.optBoolean(MORANDI_BEFORE, false));
      }
    }
    ui.remove(ON);
    ui.remove(APPLE_BEFORE);
    ui.remove(MORANDI_BEFORE);
  }
}
