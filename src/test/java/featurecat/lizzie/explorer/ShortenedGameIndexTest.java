package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Indexing only the first moves of a game (the Fox import's "first 100 moves" option). */
class ShortenedGameIndexTest {
  private static SgfReader.Node game(int moves) {
    List<Integer> points = new ArrayList<>();
    for (int i = 0; i < 361; i++) points.add(i);
    Collections.shuffle(points, new Random(5));
    StringBuilder sb = new StringBuilder("(;SZ[19]PB[a]PW[b]DT[2026-01-01]");
    for (int i = 0; i < moves; i++) {
      int p = points.get(i);
      sb.append(i % 2 == 0 ? ";B[" : ";W[")
          .append((char) ('a' + p % 19))
          .append((char) ('a' + p / 19))
          .append(']');
    }
    return SgfReader.parse(sb.append(')').toString()).get(0);
  }

  @Test
  void aShortenedGameRecordsItsFirstMovesAndTheMovePlayedNextButNoEnd() {
    SgfGameIndexer.IndexedGame whole = SgfGameIndexer.index(game(150), "g", false, 0);
    SgfGameIndexer.IndexedGame first = SgfGameIndexer.index(game(150), "g", false, 100);
    assertEquals(150, whole.mainLineMoves);
    assertEquals(151, whole.size()); // 150 moves + the final position
    assertEquals(100, first.mainLineMoves);
    assertEquals(101, first.size()); // positions before moves 1..101, no end of game
    for (int i = 0; i < first.size(); i++) {
      assertEquals(whole.keyHi[i], first.keyHi[i]);
      assertEquals(whole.moves[i], first.moves[i]);
      assertTrue(first.moves[i] != CanonicalPosition.END);
    }
    // The same first-100-moves digest lets the whole game replace the short copy later.
    assertEquals(whole.prefixDigest, first.prefixDigest);
    assertNotEquals(whole.fingerprint, first.fingerprint);
    assertEquals(100, first.record.split(";[BW]\\[").length - 1);
  }

  @Test
  void gamesShorterThanTheLimitAreIndexedWhole() {
    SgfGameIndexer.IndexedGame whole = SgfGameIndexer.index(game(80), "g", false, 0);
    SgfGameIndexer.IndexedGame first = SgfGameIndexer.index(game(80), "g", false, 100);
    assertEquals(whole.fingerprint, first.fingerprint);
    assertArrayEquals(whole.moves, first.moves);
    assertEquals(whole.record, first.record);
  }
}
