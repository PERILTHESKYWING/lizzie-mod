package featurecat.lizzie.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class ThemeBlurTest {
  @Test
  void panelsFollowTheBlurChosenInTheSettingsWindow() {
    assertEquals(10, theme(new JSONObject()).glassBlurRadius(), "the look it comes with");
    assertEquals(20, theme(new JSONObject().put("background-filter", 40)).glassBlurRadius());
    assertEquals(0, theme(new JSONObject().put("background-filter", 0)).glassBlurRadius());
  }

  @Test
  void anAbsurdBlurIsCapped() {
    Theme theme = theme(new JSONObject().put("background-filter", 999_999_999));
    assertEquals(Theme.MAX_BLUR, theme.backgroundFilter());
  }

  private static Theme theme(JSONObject ui) {
    Theme theme = new Theme();
    theme.getTheme(ui.put("theme", "no such theme"));
    return theme;
  }
}
