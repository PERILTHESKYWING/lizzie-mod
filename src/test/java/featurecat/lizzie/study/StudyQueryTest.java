package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class StudyQueryTest {
  static StudyQuery game(String... moves) {
    JSONArray list = new JSONArray();
    for (int i = 0; i < moves.length; i++) {
      list.put(new JSONArray().put(i % 2 == 0 ? "B" : "W").put(moves[i]));
    }
    return StudyQuery.of(
        new JSONObject()
            .put("id", "x")
            .put("maxVisits", 5)
            .put("moves", list)
            .put("rules", "chinese")
            .put("komi", 7.5)
            .put("boardXSize", 19)
            .put("boardYSize", 19));
  }

  @Test
  void keepsThePositionAndDropsTheRest() {
    JSONObject json = game("Q16", "D4").json();
    assertFalse(json.has("id"));
    assertFalse(json.has("maxVisits"));
    assertEquals("chinese", json.getString("rules"));
    assertEquals(2, json.getJSONArray("moves").length());
    assertEquals(
        "SIDETOMOVE", json.getJSONObject("overrideSettings").getString("reportAnalysisWinratesAs"));
  }

  @Test
  void everyStepLeavesTheQueryItCameFromAlone() {
    StudyQuery start = game("Q16");
    assertFalse(start.blackToMove());
    StudyQuery next = start.play("D4").human("rank_3d").visits(7).ownership();
    assertTrue(next.blackToMove());
    assertEquals(2, next.moveCount());
    assertEquals(
        "rank_3d", next.json().getJSONObject("overrideSettings").getString("humanSLProfile"));
    assertTrue(next.json().getBoolean("includePolicy"));
    assertTrue(next.json().getBoolean("includeOwnership"));
    assertEquals(7, next.json().getInt("maxVisits"));
    assertEquals(1, start.moveCount());
    assertFalse(start.json().getJSONObject("overrideSettings").has("humanSLProfile"));
    assertEquals(0, start.before(1).moveCount());
    assertEquals(0, start.before(9).moveCount());
  }

  @Test
  void aWholeGameKeepsItsRulesAndWhoPlayedEachMove() {
    PlayedGame game =
        PlayedGame.read(
            "g",
            new GameMetadata("", "", "", "", "", "", "", "", "", 19, 19, "Japanese", 6.5, 0, ""),
            "(;SZ[19]KM[6.5]RU[Japanese];B[pd];W[dp];W[pp];B[])");
    JSONObject json = StudyQuery.of(game).json();
    assertEquals("japanese", json.getString("rules"));
    assertEquals(6.5, json.getDouble("komi"));
    assertEquals(
        "[[\"B\",\"Q16\"],[\"W\",\"D4\"],[\"W\",\"Q4\"],[\"B\",\"pass\"]]",
        json.getJSONArray("moves").toString());
    assertEquals(2, StudyQuery.of(game).upTo(2).moveCount());
  }

  @Test
  void limitsTheFirstMoveOfTheSideToMove() {
    JSONObject allowed =
        game("Q16").only("D4", "D16").json().getJSONArray("allowMoves").getJSONObject(0);
    assertEquals("W", allowed.getString("player"));
    assertEquals("[\"D4\",\"D16\"]", allowed.getJSONArray("moves").toString());
    assertEquals(1, allowed.getInt("untilDepth"));
  }

  @Test
  void namesPointsAsKataGoDoes() {
    assertEquals("A19", StudyQuery.name(0, 19, 19));
    assertEquals("Q16", StudyQuery.name(3 * 19 + 15, 19, 19));
    assertEquals("pass", StudyQuery.name(GoPosition.PASS, 19, 19));
    assertEquals(3 * 19 + 15, StudyQuery.point("q16", 19, 19));
    assertEquals(GoPosition.PASS, StudyQuery.point("pass", 19, 19));
    assertEquals(GoPosition.PASS, StudyQuery.point("I5", 19, 19));
    assertEquals(GoPosition.PASS, StudyQuery.point("A20", 19, 19));
  }

  @Test
  void aMoveIsLeftOutOfTheOnesThatWereAllowed() {
    JSONObject json = game("Q16").only("D4", "C3", "Q3").without("C3").json();
    assertFalse(json.has("avoidMoves"), "KataGo refuses both lists at once");
    assertEquals(
        List.of("D4", "Q3"),
        json.getJSONArray("allowMoves").getJSONObject(0).getJSONArray("moves").toList());
  }
}
