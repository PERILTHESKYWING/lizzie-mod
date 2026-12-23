package featurecat.lizzie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class RetiredLookTest {
  @Test
  void theLookFromBeforeComesBack() {
    JSONObject ui =
        new JSONObject()
            .put("xianjing-style", true)
            .put("xianjing-apple-style-before", true)
            .put("xianjing-morandi-before", false)
            .put("is-apple-style", false)
            .put("use-morandi-colors", false)
            .put("theme", "Hon-kaya");

    RetiredLook.migrate(ui);

    assertTrue(ui.getBoolean("is-apple-style"));
    assertFalse(ui.getBoolean("use-morandi-colors"));
    assertEquals("Hon-kaya", ui.getString("theme"));
    assertEquals(3, ui.length(), "nothing of the retired look stays: " + ui);
  }

  @Test
  void withoutANoteTheSwitchesStayAsTheyAre() {
    JSONObject ui = new JSONObject().put("xianjing-style", true).put("is-apple-style", false);

    RetiredLook.migrate(ui);

    assertFalse(ui.getBoolean("is-apple-style"));
    assertEquals(1, ui.length());
  }

  @Test
  void anOldNoteOfSomeoneWhoSwitchedItOffChangesNothing() {
    JSONObject ui =
        new JSONObject()
            .put("xianjing-style", false)
            .put("xianjing-apple-style-before", true)
            .put("is-apple-style", false);

    RetiredLook.migrate(ui);

    assertFalse(ui.getBoolean("is-apple-style"));
    assertEquals(1, ui.length());
  }
}
