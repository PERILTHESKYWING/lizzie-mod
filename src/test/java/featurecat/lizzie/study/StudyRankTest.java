package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StudyRankTest {
  @Test
  void ranksRunFromTwentyKyuToNineDan() {
    assertEquals("20k", new StudyRank(0).label());
    assertEquals("1k", StudyRank.kyu(1).label());
    assertEquals("1d", StudyRank.kyu(1).plus(1).label());
    assertEquals("9d", StudyRank.dan(9).plus(3).label());
    assertEquals("20k", StudyRank.kyu(20).plus(-1).label());
    assertTrue(StudyRank.dan(9).isStrongest());
    assertTrue(StudyRank.kyu(20).isWeakest());
    assertEquals("rank_3d", StudyRank.dan(3).profile());
  }

  @Test
  void readsWhatItWroteAndNothingElse() {
    for (int i = 0; i <= StudyRank.LAST; i++) {
      StudyRank rank = new StudyRank(i);
      assertEquals(rank, StudyRank.parse(rank.label(), null));
    }
    for (String wrong : new String[] {null, "", "d", "0d", "10d", "21k", "3p", "xd"}) {
      assertEquals(StudyRank.DEFAULT, StudyRank.parse(wrong, StudyRank.DEFAULT), wrong);
    }
    assertEquals(StudyRank.dan(2), StudyRank.parse(" 2D ", StudyRank.DEFAULT));
  }
}
