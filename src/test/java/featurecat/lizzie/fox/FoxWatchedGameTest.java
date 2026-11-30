package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FoxWatchedGameTest {
  private static FoxWatchProtocol.Operation start(int size, int handicap, int[]... stones) {
    FoxProto.Writer data =
        new FoxProto.Writer()
            .bytes(
                1,
                new FoxProto.Writer()
                    .varint(1, size)
                    .varint(3, handicap)
                    .varint(9, 1)
                    .toByteArray());
    for (int[] s : stones) {
      data.bytes(
          18,
          new FoxProto.Writer()
              .varint(1, s[0])
              .varint(2, s[1])
              .varint(3, s[2])
              .varint(4, s[3])
              .toByteArray());
    }
    return new FoxWatchProtocol.Operation(FoxWatchProtocol.OP_START, data.toByteArray(), 1);
  }

  private static FoxWatchProtocol.Operation stone(int x, int y, int color) {
    return new FoxWatchProtocol.Operation(
        FoxWatchProtocol.OP_STONE,
        new FoxProto.Writer().varint(1, x).varint(2, y).varint(3, color).toByteArray(),
        2);
  }

  @Test
  void handicapStonesArePlacedFromTheRuleWhenTheStartListsNone() {
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(List.of(start(19, 3), stone(15, 15, 2)));
    String sgf = game.toSgf();
    assertTrue(sgf.contains("HA[3]"), sgf);
    assertTrue(sgf.contains("AB[dp][pd][dd]"), sgf);
    assertTrue(sgf.endsWith(";W[pp])"), sgf);
  }

  @Test
  void handicapPointsFollowFoxsLayoutOnSmallerBoards() {
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(List.of(start(13, 4)));
    assertTrue(game.toSgf().contains("AB[dj][jd][dd][jj]"), game.toSgf());
    game.reset(List.of(start(9, 2)));
    assertTrue(game.toSgf().contains("AB[cg][gc]"), game.toSgf());
  }

  @Test
  void handicapStonesListedByTheStartAreNotDoubled() {
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(
        List.of(
            start(
                19,
                2,
                new int[] {FoxWatchProtocol.STONE_FLAG_HANDICAP, 15, 3, 1},
                new int[] {FoxWatchProtocol.STONE_FLAG_HANDICAP, 3, 15, 1})));
    String sgf = game.toSgf();
    assertTrue(sgf.contains("AB[pd][dp])"), sgf);
  }

  @Test
  void evenGamesGetNoSetupStones() {
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(List.of(start(19, 0), stone(3, 3, 1)));
    assertTrue(!game.toSgf().contains("AB["), game.toSgf());
  }

  @Test
  void aGameStartedAgainAfterAResultIsNotFinished() {
    FoxWatchProtocol.Operation result =
        new FoxWatchProtocol.Operation(
            FoxWatchProtocol.OP_RESULT, new FoxProto.Writer().varint(2, 2).toByteArray(), 3);
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(List.of(start(19, 0), stone(3, 3, 1), result, start(19, 0), stone(15, 15, 1)));
    assertFalse(game.finished(), game.toSgf());
    assertEquals(-1, game.winner());
    assertTrue(game.toSgf().endsWith(";B[pp])"), game.toSgf());
  }
}
