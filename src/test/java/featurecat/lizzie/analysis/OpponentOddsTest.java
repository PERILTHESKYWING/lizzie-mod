package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.training.HumanSlPlaySettings;
import featurecat.lizzie.training.PlayStrength;
import featurecat.lizzie.training.Reading;
import java.util.Arrays;
import java.util.Map;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class OpponentOddsTest {
  /** People play Q16 and D4 as often as each other; D4 loses four points. */
  private static Map<String, Double> odds(int played, HumanSlPlaySettings play) {
    JSONObject answer = FakeEngine.human("Q16", 0.5, "D4", 0.5);
    answer
        .getJSONArray("moveInfos")
        .put(FakeEngine.move("Q16", 60, 2).put("order", 0).put("utility", 0.2))
        .put(FakeEngine.move("D4", 20, -2).put("order", 1).put("utility", -0.2));
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    return new OpponentOdds(answer, 19, 19, stones, true, played).of(play);
  }

  @Test
  void whoReadsFurtherPlaysTheGoodMoveMoreOften() {
    double before = 0.5;
    for (double lambda : new double[] {20, 2, 0.5, 0.1}) {
      Map<String, Double> odds = odds(10, PlayStrength.ofRank(9).play().pikl(lambda));
      assertEquals(1, odds.values().stream().mapToDouble(p -> p).sum(), 1e-9);
      assertTrue(odds.get("Q16") > before, lambda + ": " + odds);
      before = odds.get("Q16");
    }
    assertTrue(before > 0.97, "with next to nothing it plays what the search likes");
  }

  @Test
  void eachPartOfTheGameIsReadAsFarAsItSays() {
    HumanSlPlaySettings play = PlayStrength.ofRank(9).reading(new Reading(0.1, 0.5, 20)).play();
    double opening = odds(49, play).get("Q16");
    double middle = odds(50, play).get("Q16");
    double endgame = odds(150, play).get("Q16");
    assertTrue(opening > 0.97, "the 50th move: " + opening);
    assertTrue(middle < 0.75 && middle > 0.6, "the 51st: " + middle);
    assertTrue(endgame < 0.52, "the 151st: " + endgame);
  }
}
