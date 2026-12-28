package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.enginegame.EngineGameSnapshotFixtures;
import featurecat.lizzie.rules.Board;
import java.lang.reflect.Field;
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

          @Override
          public boolean previousMove(boolean needRefresh) {
            done.add("back");
            return false;
          }

          @Override
          public boolean nextMove(boolean needRefresh) {
            done.add("forward");
            return false;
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

  @Test
  void theEngineOfAnEngineGameIsNotPausedOrAskedForItsRawNetwork() throws Exception {
    // Opening the settings pauses the analysis, for one: the engine would never make its move.
    Leelaz engine = new Leelaz("");
    engine.Pondering();
    EngineGameSnapshotFixtures.publishPlaying();

    engine.togglePonder();
    engine.toggleHeatmap(false);

    assertTrue(engine.isPondering());
    assertFalse(engine.isheatmap);
  }

  @Test
  void theMovesOfAnEngineGameAreNotSteppedThrough() throws Exception {
    LizzieFrame frame = allocate(LizzieFrame.class);
    EngineGameSnapshotFixtures.publishPlaying();

    frame.firstMove();
    frame.lastMove();

    assertEquals(List.of(), done);
  }

  private void everyWay() {
    GameEditGuard.edit(board -> done.add("edit"));
    GameEditGuard.delete(board -> done.add("delete"));
    GameEditGuard.pass();
    GameEditGuard.play(new int[] {2, 2});
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
  }
}
