package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.enginegame.EngineGameSnapshotFixtures;
import featurecat.lizzie.rules.Board;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameEditGuardTest {
  private final LizzieFrame previousFrame = Lizzie.frame;
  private final Board previousBoard = Lizzie.board;
  private final List<String> done = new ArrayList<>();

  @BeforeEach
  void putABoardThatOnlyRecords() {
    Lizzie.frame = null;
    Lizzie.board =
        new Board() {
          @Override
          public void pass() {
            done.add("pass");
          }

          @Override
          public void place(int x, int y) {
            done.add("play");
          }
        };
  }

  @AfterEach
  void restore() {
    EngineGameSnapshotFixtures.publishIdle();
    Lizzie.frame = previousFrame;
    Lizzie.board = previousBoard;
  }

  @Test
  void nothingFromTheMenusChangesTheRecordOfAnEngineGame() {
    EngineGameSnapshotFixtures.publishPlaying();

    everyWay();

    assertEquals(List.of(), done);
    assertTrue(GameEditGuard.blocked(null), "undo, redo and deleting branches wait as well");
    assertTrue(GameEditGuard.gameFirst());
  }

  @Test
  void theRecordCanBeChangedWithoutAGame() {
    EngineGameSnapshotFixtures.publishIdle();

    everyWay();

    assertEquals(List.of("edit", "delete", "pass", "play"), done);
  }

  private void everyWay() {
    GameEditGuard.edit(board -> done.add("edit"));
    GameEditGuard.delete(board -> done.add("delete"));
    GameEditGuard.pass();
    GameEditGuard.play(new int[] {2, 2});
  }
}
