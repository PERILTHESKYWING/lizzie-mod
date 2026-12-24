package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SgfTextTest {
  @Test
  void textSurvivesEscaping() {
    for (String text : new String[] {"", "Lee", "[9d] Kim", "a]b", "back\\slash", "\\]\\", "一力"}) {
      assertEquals(text, SgfText.unescape(SgfText.escape(text)), text);
    }
    assertEquals("Foo [9d\\]", SgfText.escape("Foo [9d]"));
    assertEquals("", SgfText.escape(null));
    assertEquals("", SgfText.unescape(null));
    assertEquals("one line", SgfText.unescape("one \\\nline"));
  }

  @Test
  void aNameWithBracketsShowsWithoutBackslashes() throws Exception {
    try (var ignored = RulesLayerTestHarness.open()) {
      String sgf = "(;SZ[5]PB[Foo \\[9d\\]]PW[Bar\\\\x]RE[B+R];B[aa])";
      GameInfo info = SGFParser.parseSgf(sgf, false).getGameInfo();
      assertEquals("Foo [9d]", info.getPlayerBlack());
      assertEquals("Bar\\x", info.getPlayerWhite());
      assertTrue(SGFParser.loadFromString(sgf, false));
      info = Lizzie.board.getHistory().getGameInfo();
      assertEquals("Foo [9d]", info.getPlayerBlack());
      assertEquals("Bar\\x", info.getPlayerWhite());
    }
  }

  @Test
  void aNameWithBracketsIsSavedWhole() throws Exception {
    try (var ignored = RulesLayerTestHarness.open()) {
      Lizzie.board.setHistory(SGFParser.parseSgf("(;SZ[5]PB[x]PW[y]EV[Cup \\]1];B[aa])", false));
      Lizzie.board.getHistory().getGameInfo().setPlayerBlack("Foo [9d]");
      Lizzie.board.getHistory().getGameInfo().setPlayerWhite("a]b\\");
      for (int round = 0; round < 3; round++) {
        String saved = SGFParser.saveToString(false);
        Lizzie.board.setHistory(SGFParser.parseSgf(saved, false));
        GameInfo info = Lizzie.board.getHistory().getGameInfo();
        assertEquals("Foo [9d]", info.getPlayerBlack(), saved);
        assertEquals("a]b\\", info.getPlayerWhite(), saved);
        BoardHistoryNode start = Lizzie.board.getHistory().getStart();
        assertEquals("Cup ]1", RootGameDetails.of(start.getData().getProperties()).event());
        assertTrue(start.next().isPresent(), saved);
      }
    }
  }

  @Test
  void theRanksAndTheEventAreKeptInTheRoot() {
    Map<String, String> root = new LinkedHashMap<>(Map.of("BR", "9d", "EV", "Old"));
    new RootGameDetails(" 7d [pro] ", "", "Final").writeTo(root);
    assertEquals("7d [pro\\]", root.get("BR"));
    assertFalse(root.containsKey("WR"));
    assertEquals(new RootGameDetails("7d [pro]", "", "Final"), RootGameDetails.of(root));
    new RootGameDetails("", null, " ").writeTo(root);
    assertTrue(root.isEmpty());
  }
}
