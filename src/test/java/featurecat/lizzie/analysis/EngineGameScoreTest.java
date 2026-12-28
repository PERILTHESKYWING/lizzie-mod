package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class EngineGameScoreTest {
  private final ResourceBundle texts =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.forLanguageTag("en-US"));

  @Test
  void aWhitewashEitherWayHasNoRating() {
    for (EngineGameScore score :
        new EngineGameScore[] {new EngineGameScore(5, 0), new EngineGameScore(0, 5)}) {
      String text = score.statistics(texts);
      assertFalse(text.contains("Infinity"), text);
      assertTrue(text.contains(texts.getString("EngineGameInfo.elo100Wr")), text);
    }
    assertEquals("100.00", new EngineGameScore(5, 0).winrate());
  }

  @Test
  void gamesWithoutAWinnerSayNothingAboutTheEngines() {
    String text = new EngineGameScore(0, 0).statistics(texts);
    assertFalse(text.contains("NaN"), text);
    assertFalse(text.contains("100%"), text);
    assertEquals("-", new EngineGameScore(0, 0).interval(2));
  }

  @Test
  void theErrorIsThatOfTheDecidedGames() {
    // Wilson's interval for 60 of 100 at two sigmas.
    assertEquals("59.62% ± 9.62%", new EngineGameScore(60, 40).interval(2));
    String text = new EngineGameScore(60, 40).statistics(texts);
    assertTrue(text.contains("-70.44 ± "), text);
    assertFalse(text.contains(texts.getString("EngineGameInfo.notEnoughGames")), text);
  }
}
