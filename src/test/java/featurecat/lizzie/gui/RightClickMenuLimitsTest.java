package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ResourceBundle;
import javax.swing.JMenuItem;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** "Analyse only here", "do not analyse here" and taking that back, from the board's own menu. */
class RightClickMenuLimitsTest {
  private final Config config = Lizzie.config;
  private final LizzieFrame frame = Lizzie.frame;
  private final Board board = Lizzie.board;
  private final Leelaz leelaz = Lizzie.leelaz;
  private final ResourceBundle texts = Lizzie.resourceBundle;
  private final BoardRenderer renderer = LizzieFrame.boardRenderer;
  private final String allowed = LizzieFrame.allowcoords;
  private final String avoided = LizzieFrame.avoidcoords;
  private final boolean forcing = LizzieFrame.isforcing;
  private final boolean allow = LizzieFrame.isallow;
  private final boolean temporary = LizzieFrame.isTempForcing;
  private final int[] coords = RightClickMenu.coords;
  private final int width = Board.boardWidth;
  private final int height = Board.boardHeight;
  private RightClickMenu menu;
  private Engine engine;

  @BeforeEach
  void open() throws Exception {
    Lizzie.config = allocate(Config.class);
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings");
    Lizzie.frame = allocate(Frame.class);
    Lizzie.board = allocate(EmptyBoard.class);
    Lizzie.leelaz = engine = allocate(Engine.class);
    LizzieFrame.boardRenderer = allocate(Renderer.class);
    LizzieFrame.allowcoords = "";
    LizzieFrame.avoidcoords = "";
    Board.boardWidth = 19;
    Board.boardHeight = 19;
    menu = new RightClickMenu();
  }

  @AfterEach
  void close() {
    Lizzie.config = config;
    Lizzie.frame = frame;
    Lizzie.board = board;
    Lizzie.leelaz = leelaz;
    Lizzie.resourceBundle = texts;
    LizzieFrame.boardRenderer = renderer;
    LizzieFrame.allowcoords = allowed;
    LizzieFrame.avoidcoords = avoided;
    LizzieFrame.isforcing = forcing;
    LizzieFrame.isallow = allow;
    LizzieFrame.isTempForcing = temporary;
    RightClickMenu.coords = coords;
    Board.boardWidth = width;
    Board.boardHeight = height;
  }

  @Test
  void theLimitsCanBeClearedAfterAGameAgainstTheEngine() {
    Lizzie.frame.isPlayingAgainstLeelaz = true;
    show();
    assertFalse(item("cancelavoid").isVisible());
    Lizzie.frame.isPlayingAgainstLeelaz = false;

    at(3, 3);
    item("avoid").doClick();
    show();
    assertTrue(item("cancelavoid").isVisible(), "do not analyse");

    item("allow").doClick();
    show();
    assertTrue(item("cancelavoid").isVisible(), "analyse only");
  }

  @Test
  void takingOnePointAwayKeepsTheOthers() {
    LizzieFrame.allowcoords = "D16,Q16,D4,Q4";
    at(15, 3);

    item("allow3").doClick();

    assertEquals("D16,D4,Q4", LizzieFrame.allowcoords);
    assertEquals("allow D16,D4,Q4", engine.asked);
  }

  @Test
  void avoidingAPointEndsAnalyseOnlyHere() {
    LizzieFrame.allowcoords = "D16";
    at(15, 3);

    item("avoid").doClick();

    assertEquals("avoid Q16", engine.asked);
    assertEquals("", LizzieFrame.allowcoords);
  }

  private void at(int x, int y) {
    menu.setCoords(new int[] {x, y});
  }

  private void show() {
    for (PopupMenuListener listener : menu.getPopupMenuListeners())
      listener.popupMenuWillBecomeVisible(new PopupMenuEvent(menu));
  }

  private JMenuItem item(String name) {
    try {
      Field field = RightClickMenu.class.getDeclaredField(name);
      field.setAccessible(true);
      return (JMenuItem) field.get(menu);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static final class Frame extends LizzieFrame {
    @Override
    public boolean canStartTrackingAnalysis() {
      return false;
    }

    @Override
    public boolean isTrackingPoint(String coordinate) {
      return false;
    }

    @Override
    public boolean hasTrackingPoints() {
      return false;
    }

    @Override
    public void refresh() {}

    @Override
    public void repaint() {}
  }

  private static final class EmptyBoard extends Board {
    private EmptyBoard() {
      super();
    }

    @Override
    public boolean canUndoEdit() {
      return false;
    }

    @Override
    public boolean canRedoEdit() {
      return false;
    }

    @Override
    public boolean iscoordsempty(int x, int y) {
      return true;
    }

    @Override
    public BoardHistoryList getHistory() {
      return new BoardHistoryList(BoardData.empty(19, 19));
    }

    @Override
    public void clearBestMovesAfter(BoardHistoryNode node) {}
  }

  private static final class Engine extends Leelaz {
    private String asked;

    private Engine() throws IOException {
      super("");
    }

    @Override
    public boolean isPondering() {
      return true;
    }

    @Override
    public void Pondering() {}

    @Override
    public MoveFocusCapability moveFocusCapability() {
      return MoveFocusCapability.SUPPORTED;
    }

    @Override
    public void analyzeAvoid(String type, String coordList, int untilMove) {
      asked = type + " " + coordList;
    }
  }

  private static final class Renderer extends BoardRenderer {
    private Renderer() {
      super(false);
    }

    @Override
    public boolean hasSelectedVariation() {
      return false;
    }

    @Override
    public void drawAllSelectedRectByCoords(boolean isAllow, String coordsName) {}
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
  }
}
