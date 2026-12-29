package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Zobrist;
import featurecat.lizzie.training.GrillPicker;
import java.lang.reflect.Field;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Grill Me's hints switch on the real main-window host. */
class LiveGrillMeHostTest {
  private static final int BOARD_SIZE = 19;

  private int previousBoardWidth;
  private int previousBoardHeight;
  private Config previousConfig;
  private Board previousBoard;
  private Config config;
  private Board board;
  private BoardHistoryNode root;
  private LizzieFrame frame;
  private LiveGrillMeHost host;

  @BeforeEach
  void setUp() throws Exception {
    previousBoardWidth = Board.boardWidth;
    previousBoardHeight = Board.boardHeight;
    previousConfig = Lizzie.config;
    previousBoard = Lizzie.board;
    config = allocate(Config.class);
    board = allocate(Board.class);
    board.setHistory(new BoardHistoryList(analysedPosition()));
    root = board.getHistory().getStart();
    Lizzie.config = config;
    Lizzie.board = board;
    frame = allocate(QuietFrame.class);
    host = new LiveGrillMeHost(frame, () -> board, () -> null, () -> config);
  }

  @AfterEach
  void tearDown() {
    Lizzie.config = previousConfig;
    Lizzie.board = previousBoard;
    // setHistory sizes the static board (and the Zobrist tables) to the history's board
    if (Board.boardWidth != previousBoardWidth || Board.boardHeight != previousBoardHeight) {
      Board.boardWidth = previousBoardWidth;
      Board.boardHeight = previousBoardHeight;
      Zobrist.init();
    }
  }

  @Test
  void analysedGameShowsNoCandidatesUntilHintsAreAskedFor() {
    config.showBlackCandidates = false;
    config.showWhiteCandidates = false;
    frame.wholeGameAnalysisResultView().activate(root);
    assertTrue(
        frame.shouldShowCandidatesFor(root),
        "a whole-game analysis shows its candidates even with the switches off");

    host.hideAnalysis();
    host.showHints(false);
    assertFalse(frame.shouldShowCandidatesFor(root), "Grill Me without hints");
    assertFalse(frame.shouldShowBestMovesFor(root));
    assertFalse(frame.shouldShowSuggestionWinrateFor(root));
    assertFalse(frame.isWholeGameMoveEvaluationVisibleFor(root));

    host.showHints(true);
    assertTrue(frame.shouldShowCandidatesFor(root), "Show AI hints gives them back");

    host.showHints(false);
    assertFalse(frame.shouldShowCandidatesFor(root));

    host.restoreAnalysis();
    assertTrue(frame.shouldShowCandidatesFor(root), "closing Grill Me gives them back");
  }

  @Test
  void switchesTurnedOnDuringTheRoundStillShowNothingWithoutHints() {
    config.showBlackCandidates = true;
    config.showWhiteCandidates = true;

    host.hideAnalysis();
    host.showHints(false);
    // the delayed "show candidates" option turns the switches back on after each move
    config.showBlackCandidates = true;
    config.showWhiteCandidates = true;
    assertFalse(frame.shouldShowCandidatesFor(root));

    host.restoreAnalysis();
    assertTrue(frame.shouldShowCandidatesFor(root));
  }

  @Test
  void anEngineSwitchedInDuringTheRoundIsStoppedAtItsEnd() throws Exception {
    PonderEngine first = allocate(PonderEngine.class);
    PonderEngine second = allocate(PonderEngine.class);
    Leelaz[] engine = {first};
    host = new LiveGrillMeHost(frame, () -> board, () -> engine[0], () -> config);
    host.keepAnalysing();
    assertTrue(first.pondering);
    first.pondering = false; // switching engines stops the old one
    engine[0] = second;
    host.keepAnalysing();
    assertTrue(second.pondering);

    host.restoreAnalysis();
    assertFalse(second.pondering, "nobody else asked for this analysis");
  }

  @Test
  void aGameAgainstTheEngineOwnsTheBoard() {
    assertFalse(host.gameOnBoard());
    frame.isPlayingAgainstLeelaz = true;
    assertTrue(host.gameOnBoard());
    frame.isPlayingAgainstLeelaz = false;
    frame.isAnaPlayingAgainstLeelaz = true;
    assertTrue(host.gameOnBoard());
  }

  @Test
  void closingTheAppEndsTheRoundBeforeTheGameIsSaved() throws Exception {
    GrillMeControllerTest.FakeHost game = new GrillMeControllerTest.FakeHost();
    GrillMeController controller = new GrillMeController(game);
    SwingUtilities.invokeAndWait(
        () -> {
          frame.grillMePanel = new GrillMePanel(controller);
          controller.start(GrillPicker.Side.WHITE);
          controller.answer(9, 9);
          assertEquals(2, game.first.getVariations().size());
          frame.shutdownHumanSlPreparation();
          assertEquals(1, game.first.getVariations().size(), "the try is not in the record");
          assertSame(game.first, game.current);
        });
    assertFalse(controller.isOpen());
  }

  /** An engine that is loaded and only knows whether it ponders. */
  private static final class PonderEngine extends Leelaz {
    boolean pondering;

    private PonderEngine() throws Exception {
      super("");
    }

    @Override
    public boolean isLoaded() {
      return true;
    }

    @Override
    public boolean isPondering() {
      return pondering;
    }

    @Override
    public void togglePonder() {
      pondering = !pondering;
    }
  }

  private static BoardData analysedPosition() {
    BoardData data = BoardData.empty(BOARD_SIZE, BOARD_SIZE);
    data.setPlayouts(500);
    MoveData move = new MoveData();
    move.coordinate = "A1";
    move.playouts = 500;
    move.variation = List.of("A1");
    data.bestMoves.add(move);
    return data;
  }

  /** A main window that paints and lays out nothing. */
  private static final class QuietFrame extends LizzieFrame {
    private QuietFrame() {
      super();
    }

    @Override
    public void clearKataEstimate() {}

    @Override
    public void setHideListScrollpane(boolean visible) {}

    @Override
    public void setVarTreeVisible(boolean visible) {}

    @Override
    public void hideCommentPanel() {}

    @Override
    public void setCommentPaneContent() {}

    @Override
    public void refreshContainer() {}

    @Override
    public void refresh() {}
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (T) ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
  }
}
