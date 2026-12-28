package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.rules.Board;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Counting the score ends when another position comes on the board. */
class ScoreOfLeftPositionTest {
  static class CountingFrame extends LizzieFrame {
    @Override
    public void endFinalScore() {
      isInScoreMode = false;
    }

    @Override
    public void clearKataEstimate() {}
  }

  private LizzieFrame oldFrame;
  private Leelaz oldEngine;

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    f.setAccessible(true);
    return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(type);
  }

  @BeforeEach
  void setUp() {
    oldFrame = Lizzie.frame;
    oldEngine = Lizzie.leelaz;
    Lizzie.leelaz = null;
  }

  @AfterEach
  void restore() {
    Lizzie.frame = oldFrame;
    Lizzie.leelaz = oldEngine;
  }

  @Test
  void anotherPositionEndsTheCount() throws Exception {
    CountingFrame frame = allocate(CountingFrame.class);
    frame.priorityMoveCoords = new ArrayList<>();
    Lizzie.frame = frame;
    Board board = allocate(Board.class);
    board.isLoadingFile = true; // also while a game is being opened
    frame.isInScoreMode = true;
    board.clearAfterMove(); // moves also come from other threads
    SwingUtilities.invokeAndWait(() -> {});
    assertFalse(frame.isInScoreMode);

    frame.isInScoreMode = true;
    SwingUtilities.invokeAndWait(board::clearAfterMove);
    assertFalse(frame.isInScoreMode);

    // A game of another size used to be refused: its komi redrew the old count on the new board.
    for (Runnable opening :
        List.<Runnable>of(
            () -> board.clear(false),
            board::clearWithoutPrimaryEngineForwarding,
            () -> board.reopen(Board.boardWidth, Board.boardHeight))) {
      frame.isInScoreMode = true;
      SwingUtilities.invokeAndWait(
          () -> {
            try {
              opening.run();
            } catch (NullPointerException hereTheBoardIsOnlyAStub) {
            }
          });
      assertFalse(frame.isInScoreMode);
    }
  }
}
