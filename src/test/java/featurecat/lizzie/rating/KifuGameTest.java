package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KifuGameTest {
  @Test
  void readsMainLineMovesAsGtpPointsWithPasses() {
    KifuGame g = KifuGame.parse("(;GM[1]SZ[19]KM[7.5];B[pd];W[dp](;B[aa];W[];B[tt])(;B[ss]))");

    assertEquals(19, g.size());
    assertEquals(5, g.totalMoves());
    assertArrayEquals(new String[] {"B", "Q16"}, g.moves().get(0));
    assertArrayEquals(new String[] {"W", "D4"}, g.moves().get(1));
    assertArrayEquals(new String[] {"B", "A19"}, g.moves().get(2));
    assertArrayEquals(new String[] {"W", "pass"}, g.moves().get(3));
    assertArrayEquals(new String[] {"B", "pass"}, g.moves().get(4));
    assertFalse(g.setup());
  }

  @Test
  void readsFoxAndCentipointKomiTheWayTheStrengthModelsScriptDoes() {
    assertEquals(7.5, KifuGame.parse("(;SZ[19]KM[375]RU[Chinese];B[pd])").komi());
    assertEquals(6.5, KifuGame.parse("(;SZ[19]KM[650]RU[Japanese];B[pd])").komi());
    assertEquals(6.5, KifuGame.parse("(;SZ[19]KM[6.5]RU[Japanese];B[pd])").komi());
    assertEquals(7.5, KifuGame.parse("(;SZ[19];B[pd])").komi());
    // Chinese records count komi in stones; KataGo refuses a quarter-point komi.
    assertEquals(7.5, KifuGame.parse("(;SZ[19]KM[3.75];B[pd])").komi());
    assertEquals(5.5, KifuGame.parse("(;SZ[19]KM[2.75]RU[Chinese];B[pd])").komi());
    assertEquals(7.0, KifuGame.parse("(;SZ[19]KM[7.0];B[pd])").komi());
    assertEquals("japanese", KifuGame.parse("(;RU[Japanese];B[pd])").rules());
    assertEquals("korean", KifuGame.parse("(;RU[Korean];B[pd])").rules());
    assertEquals("chinese", KifuGame.parse("(;RU[cn];B[pd])").rules());
  }

  @Test
  void marksHandicapAndSetUpPositions() {
    assertTrue(KifuGame.parse("(;SZ[19]HA[2]AB[pd][dp];W[pp])").setup());
    assertTrue(KifuGame.parse("(;SZ[19]AB[pd];W[pp])").setup());
    assertTrue(KifuGame.parse("(;SZ[19];B[pd];AW[dd];W[pp])").setup());
    assertFalse(KifuGame.parse("(;SZ[19]HA[0];B[pd];W[pp])").setup());
  }

  @Test
  void readsOtherBoardSizes() {
    KifuGame g = KifuGame.parse("(;SZ[13];B[jd])");

    assertEquals(13, g.size());
    assertArrayEquals(new String[] {"B", "K10"}, g.moves().get(0));
    assertEquals(GameRater.Unrated.NOT_19, GameRater.unrated(g));
  }

  @Test
  void refusesTextWithoutGame() {
    assertThrows(IllegalArgumentException.class, () -> KifuGame.parse("not a game"));
  }
}
