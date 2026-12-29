package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.FakeKataGo.Says;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImmortalStonesTest {
  @Test
  void everyMountainIsOneStoneFewer() {
    assertEquals(3, ImmortalStones.stones(StudyRank.dan(9).index(), 19));
    assertEquals(7, ImmortalStones.stones(StudyRank.dan(5).index(), 19));
    assertEquals(9, ImmortalStones.stones(StudyRank.dan(3).index(), 19));
    assertEquals(9, ImmortalStones.stones(StudyRank.kyu(5).index(), 19));
    for (int size : new int[] {9, 13, 19}) {
      for (int level = 1; level <= 28; level++) {
        int fewer = ImmortalStones.stones(level - 1, size) - ImmortalStones.stones(level, size);
        assertTrue(fewer >= 0 && fewer <= 2, size + " " + level);
      }
    }
    assertEquals(4, ImmortalStones.stones(StudyRank.dan(3).index(), 13));
  }

  @Test
  void theStonesStandOnTheStarPointsAndTheImmortalMovesFirst() {
    Challenge start = ImmortalStones.challenge(StudyRank.dan(5).index(), 19);
    GoPosition position = start.position();
    int stones = 0;
    for (byte cell : position.copyCells()) if (cell == GoPosition.BLACK) stones++;
    assertEquals(7, stones);
    assertEquals(GoPosition.BLACK, position.get(StudyQuery.point("Q16", 19, 19)));
    assertFalse(position.isBlackToMove());
    assertTrue(start.black());
    assertFalse(start.blackFirst());
    Challenge read = Challenge.read(new org.json.JSONObject(start.json().toString()));
    assertEquals(start.id(), read.id());
    assertEquals("W", read.query().json().getString("initialPlayer"));
  }

  @Test
  void onASmallBoardTheBestJustMoveFirst() {
    Challenge start = ImmortalStones.challenge(StudyRank.dan(9).index(), 9);
    assertTrue(start.position().isBlackToMove());
    assertTrue(start.blackFirst());
  }

  @Test
  void belowThreeDanItIsNineRanksAboveThePlayer() throws Exception {
    assertTrue(ImmortalStones.isKataGo(StudyRank.dan(3).index()));
    int level = StudyRank.kyu(5).index();
    assertFalse(ImmortalStones.isKataGo(level));
    FakeKataGo kataGo = new FakeKataGo(q -> new Says(0, 0, List.of("K10"), List.of(0.0)));
    BoardFight fight =
        new BoardFight(
            ImmortalStones.challenge(level, 19), kataGo.engine, kataGo::hands, () -> 0.1, 10);
    fight.start();
    kataGo.until(() -> fight.state() == Fight.State.YOURS);
    assertEquals(
        "rank_5d",
        kataGo.asked.get(0).getJSONObject("overrideSettings").getString("humanSLProfile"));
  }
}
