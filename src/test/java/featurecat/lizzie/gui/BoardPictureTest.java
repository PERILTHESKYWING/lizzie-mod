package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ExtraMode;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.EngineManager;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.enginegame.BatchSummary;
import featurecat.lizzie.enginegame.EngineGameModule;
import featurecat.lizzie.enginegame.EngineGameSnapshot;
import featurecat.lizzie.enginegame.GameActivity;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import featurecat.lizzie.theme.Theme;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JPanel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Draws whole boards and compares the picture with the position. */
class BoardPictureTest {
  private static final Color WOOD = new Color(198, 178, 148);

  private final Leelaz engine = Lizzie.leelaz;
  private final Board board = Lizzie.board;
  private final Config config = Lizzie.config;
  private final LizzieFrame frame = Lizzie.frame;
  private final ResourceBundle words = Lizzie.resourceBundle;
  private final boolean noEngine = EngineManager.isEmpty;
  private final int width = Board.boardWidth;
  private final int height = Board.boardHeight;
  private final Font uiFont = LizzieFrame.uiFont;
  private final Font winrateFont = LizzieFrame.winrateFont;
  private final Font playoutsFont = LizzieFrame.playoutsFont;
  private final BoardRenderer mainBoard = LizzieFrame.boardRenderer;
  private final BoardRenderer secondBoard = LizzieFrame.boardRenderer2;
  private final SubBoardRenderer smallBoard = LizzieFrame.subBoardRenderer;

  @BeforeEach
  void open() throws Exception {
    Config c = allocate(Config.class);
    c.persisted = new JSONObject().put("ui-persist", new JSONObject().put("max-alpha", 240));
    c.uiConfig = new JSONObject();
    c.analyzeUpdateIntervalCentisec = 10;
    c.extraMode = ExtraMode.Normal;
    c.boardStyle = Config.BOARD_STYLE_JAPANESE;
    c.theme = theme(Color.BLACK);
    c.uiFontName = Font.SANS_SERIF;
    c.fontName = Font.SANS_SERIF;
    c.usePureBoard = true;
    c.pureBoardColor = WOOD;
    c.usePureStone = true;
    c.showBestMoves = true;
    c.showBranch = true;
    c.showBlackCandidates = true;
    c.showWhiteCandidates = true;
    c.moveRankMarkLastMove = -1;
    c.suggestionColorRatio = 2;
    Lizzie.config = c;
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
    EngineManager.isEmpty = false;
    Lizzie.leelaz = new Leelaz("");
    LizzieFrame f = allocate(LizzieFrame.class);
    f.priorityMoveCoords = new ArrayList<>();
    f.clickbadmove = LizzieFrame.outOfBoundCoordinate;
    f.mouseOverCoordinate = LizzieFrame.outOfBoundCoordinate;
    Lizzie.frame = f;
    LizzieFrame.uiFont = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    LizzieFrame.winrateFont = LizzieFrame.uiFont;
    LizzieFrame.playoutsFont = LizzieFrame.uiFont;
    LizzieFrame.boardRenderer = new BoardRenderer(false);
    size(9, 9);
  }

  @AfterEach
  void close() {
    Board.boardWidth = width;
    Board.boardHeight = height;
    Zobrist.init();
    Lizzie.leelaz = engine;
    Lizzie.board = board;
    Lizzie.config = config;
    Lizzie.frame = frame;
    Lizzie.resourceBundle = words;
    EngineManager.isEmpty = noEngine;
    LizzieFrame.uiFont = uiFont;
    LizzieFrame.winrateFont = winrateFont;
    LizzieFrame.playoutsFont = playoutsFont;
    LizzieFrame.boardRenderer = mainBoard;
    LizzieFrame.boardRenderer2 = secondBoard;
    LizzieFrame.subBoardRenderer = smallBoard;
  }

  @Test
  void bothBoardsShowTheStonesOfAThemeChosenWhileAGameIsOpen() throws Exception {
    Lizzie.config.usePureStone = false;
    Lizzie.config.theme = theme(Color.BLACK);
    SubBoardRenderer small = new SubBoardRenderer(false);
    BoardRenderer main = LizzieFrame.boardRenderer;
    LizzieFrame.subBoardRenderer = small;
    play(4, 4);
    assertEquals(Color.BLACK.getRGB(), at(draw(main, 400, 400), main.grid(), 4, 4));
    assertEquals(Color.BLACK.getRGB(), at(draw(small, 200, 200), grid(small), 4, 4));

    Lizzie.config.theme = theme(Color.BLUE);
    main.reCreateStoneImageAnyway();

    assertEquals(Color.BLUE.getRGB(), at(draw(main, 400, 400), main.grid(), 4, 4));
    assertEquals(Color.BLUE.getRGB(), at(draw(small, 200, 200), grid(small), 4, 4));
  }

  @Test
  void switchingToPlainStonesRedrawsTheStonesOnTheBoard() throws Exception {
    Lizzie.config.usePureStone = false;
    Lizzie.config.theme = theme(Color.BLUE);
    BoardRenderer main = LizzieFrame.boardRenderer;
    play(4, 4);
    assertEquals(Color.BLUE.getRGB(), at(draw(main, 400, 400), main.grid(), 4, 4));

    Lizzie.config.usePureStone = true;
    main.reDrawStoneAnyway();

    assertEquals(Color.BLACK.getRGB(), at(draw(main, 400, 400), main.grid(), 4, 4));
  }

  @Test
  void theSmallBoardShowsTheTerritoryOfThePositionOnItWhileCandidatesAreHidden() throws Exception {
    Config c = Lizzie.config;
    c.showKataGoEstimate = true;
    c.showKataGoEstimateOnSubbord = true;
    c.showWhiteCandidates = false;
    SubBoardRenderer small = new SubBoardRenderer(false);
    LizzieFrame.subBoardRenderer = small;
    // Black's area everywhere, as the engine says it: for the side to move
    Lizzie.board.getData().estimateArray = Collections.nCopies(81, 1.0);
    assertEquals(Color.BLACK.getRGB(), middle(draw(small, 200, 200), grid(small), 2, 2));

    play(4, 4);

    assertEquals(
        Color.BLACK.getRGB(),
        middle(draw(small, 200, 200), grid(small), 2, 2),
        "White to move without an answer yet: still Black's area");

    Lizzie.board.getData().estimateArray = Collections.nCopies(81, 1.0);
    assertEquals(
        Color.WHITE.getRGB(),
        middle(draw(small, 200, 200), grid(small), 2, 2),
        "the answer for this position says it is White's area");
  }

  @Test
  void theSmallBoardHeldByTheMouseKeepsItsTerritory() throws Exception {
    Config c = Lizzie.config;
    c.showKataGoEstimate = true;
    c.showKataGoEstimateOnSubbord = true;
    SubBoardRenderer small = new SubBoardRenderer(false);
    LizzieFrame.subBoardRenderer = small;
    Lizzie.board.getData().estimateArray = Collections.nCopies(81, 1.0);
    draw(small, 200, 200);

    small.isMouseOver = true;
    play(4, 4);

    assertEquals(Color.BLACK.getRGB(), middle(draw(small, 200, 200), grid(small), 2, 2));
  }

  @Test
  void theSmallBoardHeldByTheMouseShowsAnotherGameAtOnce() throws Exception {
    Lizzie.config.showKataGoEstimate = true;
    Lizzie.config.showKataGoEstimateOnSubbord = true;
    SubBoardRenderer small = new SubBoardRenderer(false);
    LizzieFrame.subBoardRenderer = small;
    play(4, 4);
    Lizzie.board.getData().estimateArray = Collections.nCopies(81, 1.0);
    draw(small, 200, 200);
    small.isMouseOver = true;
    draw(small, 200, 200);

    size(13, 13);

    assertEquals(
        pixels(draw(new SubBoardRenderer(false), 200, 200)), pixels(draw(small, 200, 200)));
  }

  @Test
  void onlyTheBoardsOfTheLayoutAreDrawnWithTheAnalysis() throws Exception {
    Config c = Lizzie.config;
    BoardRenderer main = LizzieFrame.boardRenderer;
    BoardRenderer second = new BoardRenderer(false);
    SubBoardRenderer small = new SubBoardRenderer(false);
    LizzieFrame.boardRenderer2 = second; // stays when its layout is left
    LizzieFrame.subBoardRenderer = small;
    c.showSubBoard = true;
    assertEquals(List.of(main, small), surfaces());
    c.extraMode = ExtraMode.Thinking;
    assertEquals(List.of(main, second), surfaces());
    c.extraMode = ExtraMode.Double_Engine;
    assertEquals(List.of(main, second), surfaces());
    c.extraMode = ExtraMode.Float_Board;
    assertEquals(List.of(small), surfaces());
  }

  @Test
  void theGlowOfTheCandidatesFollowsTheLook() {
    CandidateGlow glow = new CandidateGlow();
    int usual = pixels(glow.sprite(0.4f, 20));
    Lizzie.config.xianjingStyle = true;
    assertNotEquals(usual, pixels(glow.sprite(0.4f, 20)));
    Lizzie.config.xianjingStyle = false;
    assertEquals(usual, pixels(glow.sprite(0.4f, 20)));
  }

  private static Object surfaces() throws Exception {
    Method surfaces = LizzieFrame.class.getDeclaredMethod("dynamicBoardSurfaces");
    surfaces.setAccessible(true);
    return surfaces.invoke(Lizzie.frame);
  }

  @Test
  void aVariationShowsItsNumbersAlsoWhileTheLastMoveCarriesItsRank() throws Exception {
    Config c = Lizzie.config;
    c.moveRankMarkLastMove = 1; // as in a new installation
    c.allowMoveNumber = 0;
    c.stoneIndicatorType = 1;
    c.showMoveAllInBranch = true;
    BoardRenderer main = LizzieFrame.boardRenderer;
    play(2, 2);
    play(6, 6);
    assertFalse(marked(draw(main, 400, 400), main.grid(), 2, 2), "no numbers on the main line");
    Lizzie.board.getHistory().previous();
    play(6, 2);
    play(2, 6);
    BufferedImage image = draw(main, 400, 400);
    assertTrue(marked(image, main.grid(), 6, 2), "a move of the variation");
    assertTrue(marked(image, main.grid(), 2, 6), "its last move");
  }

  @Test
  void triedMovesShowTheirNumbersWhileTheLastMoveCarriesItsRank() throws Exception {
    Config c = Lizzie.config;
    c.moveRankMarkLastMove = 1;
    c.allowMoveNumber = 0;
    c.stoneIndicatorType = 1;
    BoardRenderer main = LizzieFrame.boardRenderer;
    play(2, 2);
    Lizzie.frame.isTrying = true;
    play(6, 6);
    Lizzie.board.getData().moveNumberList[Board.getIndex(6, 6)] = -1;
    play(6, 2);
    Lizzie.board.getData().moveNumberList[Board.getIndex(6, 6)] = -1;
    Lizzie.board.getData().moveNumberList[Board.getIndex(6, 2)] = -2;
    BufferedImage image = draw(main, 400, 400);
    assertTrue(marked(image, main.grid(), 6, 6));
    assertFalse(marked(image, main.grid(), 2, 2), "played before trying");
  }

  @Test
  void theCoordinatesBelowTheBoardComeBackWhenTheHeatMapIsTurnedOff() throws Exception {
    Lizzie.config.showCoordinates = true;
    Lizzie.board.getHistory().getGameInfo().setPlayerBlack("Black");
    BoardRenderer main = LizzieFrame.boardRenderer;
    int before = pixels(draw(main, 400, 400));

    Lizzie.frame.isShowingHeatmap = true;
    draw(main, 400, 400);
    draw(main, 400, 400);
    Lizzie.frame.isShowingHeatmap = false;

    assertEquals(before, pixels(draw(main, 400, 400)));
  }

  @Test
  void everyBoardFollowsAnotherBoardSizeAlsoAtTheSameWidth() throws Exception {
    Lizzie.config.showCoordinates = true;
    for (int w = 300; w < 420; w++) {
      size(19, 19);
      BoardRenderer main = LizzieFrame.boardRenderer;
      SubBoardRenderer small = new SubBoardRenderer(false);
      draw(main, w, w);
      draw(small, w, w);
      size(13, 13);
      // another board drew first: the word that everything is to be drawn anew is gone
      Lizzie.board.setForceRefresh(false);
      Lizzie.board.setForceRefresh2(false);
      assertEquals(pixels(draw(new BoardRenderer(false), w, w)), pixels(draw(main, w, w)), "" + w);
      assertEquals(
          pixels(draw(new SubBoardRenderer(false), w, w)), pixels(draw(small, w, w)), "small " + w);
    }
  }

  @Test
  void everyBoardWritesTheCoordinatesInTheChosenWay() throws Exception {
    Lizzie.config.showCoordinates = true;
    BoardRenderer main = LizzieFrame.boardRenderer;
    int usual = pixels(draw(main, 400, 400));
    Lizzie.config.useNumCoordsFromTop = true;
    assertNotEquals(usual, pixels(draw(main, 400, 400)));
    Lizzie.config.useNumCoordsFromTop = false;
    Lizzie.config.useIinCoordsName = true;
    assertNotEquals(usual, pixels(draw(main, 400, 400)));
    Lizzie.config.useIinCoordsName = false;
    assertEquals(usual, pixels(draw(main, 400, 400)));
  }

  @Test
  void aWindowInOneColourPaintsItsBackgroundOnce() throws Exception {
    Lizzie.config.usePureBackground = true;
    Lizzie.config.pureBackgroundColor = Color.BLUE;
    Field panel = LizzieFrame.class.getDeclaredField("mainPanel");
    panel.setAccessible(true);
    panel.set(Lizzie.frame, new JPanel());
    Lizzie.frame.redrawBackgroundAnyway = true;
    Method create = LizzieFrame.class.getDeclaredMethod("createBackground", int.class, int.class);
    create.setAccessible(true);
    create.invoke(Lizzie.frame, 300, 200);
    assertFalse(Lizzie.frame.redrawBackgroundAnyway);
  }

  @Test
  void stonesFollowTheMarginThatTheNamesNeed() throws Exception {
    Lizzie.config.showNameInBoard = true;
    for (int w = 300; w < 420; w++) {
      size(9, 9);
      play(4, 4);
      BoardRenderer main = LizzieFrame.boardRenderer;
      draw(main, w, w);
      Lizzie.board.getHistory().getGameInfo().setPlayerBlack("Black");
      draw(main, w, w);
      BoardRenderer fresh = new BoardRenderer(false);
      assertEquals(pixels(draw(fresh, w, w)), pixels(draw(main, w, w)), "" + w);
    }
  }

  @Test
  void inAnEngineGameTheCandidatesOfTheMoveBeforeAreCountedForTheirOwnSide() throws Exception {
    Config c = Lizzie.config;
    c.showPreviousBestmovesInEngineGame = true;
    c.showWinrateInSuggestion = true;
    c.showScoremeanInSuggestion = true;
    Lizzie.board.getData().bestMoves = List.of(answer("C3", 80, 6.5));
    play(4, 4);
    int plain = pixels(draw(LizzieFrame.boardRenderer, 400, 400));
    BufferedImage[] shown = new BufferedImage[2];
    inAnEngineGame(
        () -> {
          shown[0] = draw(LizzieFrame.boardRenderer, 400, 400);
          c.winrateAlwaysBlack = true;
          shown[1] = draw(LizzieFrame.boardRenderer, 400, 400);
        });
    assertNotEquals(plain, pixels(shown[0]), "the candidate is shown");
    assertEquals(pixels(shown[0]), pixels(shown[1]), "Black's own numbers are Black's numbers");
  }

  @Test
  void theNumberOnTheNextMoveIsWrittenLikeThoseOfTheCandidates() throws Exception {
    Config c = Lizzie.config;
    c.showNextMoves = true;
    c.showNextMoveBlunder = true;
    c.showScoremeanInSuggestion = true;
    Lizzie.board.getData().bestMoves = List.of(answer("C3", 60, 6.5));
    Lizzie.board.getData().isKataData = true;
    play(4, 4);
    Lizzie.board.getData().bestMoves = List.of(answer("G7", 70, 3.5));
    Lizzie.board.getData().isKataData = true;
    Lizzie.board.getHistory().previous();
    BufferedImage lead = draw(LizzieFrame.boardRenderer, 400, 400);
    c.showScoreAsDiff = true;
    BufferedImage difference = draw(LizzieFrame.boardRenderer, 400, 400);
    Rectangle grid = LizzieFrame.boardRenderer.grid();

    assertNotEquals(pixels(around(lead, grid, 4, 4)), pixels(around(difference, grid, 4, 4)));
  }

  @Test
  void aNewEngineGameStartsWithoutTheCandidatesOfTheLastOne() throws Exception {
    Lizzie.config.showPreviousBestmovesInEngineGame = true;
    BoardRenderer main = LizzieFrame.boardRenderer;
    Lizzie.board.getData().bestMoves = List.of(answer("C3", 80, 6.5));
    play(4, 4);
    inAnEngineGame(
        () -> {
          draw(main, 400, 400);
          size(9, 9);
          assertEquals(
              pixels(draw(new BoardRenderer(false), 400, 400)), pixels(draw(main, 400, 400)));
        });
  }

  private interface Drawing {
    void run() throws Exception;
  }

  private static void inAnEngineGame(Drawing drawing) throws Exception {
    Field state = EngineGameModule.class.getDeclaredField("snapshot");
    state.setAccessible(true);
    Object before = state.get(Lizzie.engineGame);
    state.set(
        Lizzie.engineGame,
        new EngineGameSnapshot.BatchActive(
            allocate(BatchSummary.class), allocate(GameActivity.Playing.class)));
    try {
      drawing.run();
    } finally {
      state.set(Lizzie.engineGame, before);
    }
  }

  @Test
  void whatACandidateHidesIsTheWoodAtItsOwnPlace() throws Exception {
    Lizzie.config.usePureBoard = false;
    Lizzie.board.getData().bestMoves = List.of(answer("C3", 80, 6.5));
    BoardRenderer main = LizzieFrame.boardRenderer;
    BufferedImage atTheCorner = draw(main, 400, 400);

    BufferedImage window = new BufferedImage(500, 500, BufferedImage.TYPE_INT_ARGB);
    main.setLocation(70, 40);
    main.setBoardLength(400, 400);
    Graphics2D g = window.createGraphics();
    main.draw(g);
    g.dispose();

    assertEquals(pixels(atTheCorner), pixels(window.getSubimage(70, 40, 400, 400)));
  }

  @Test
  void theSmallBoardTakesCapturedStonesOffAPlainBoard() throws Exception {
    Lizzie.config.removeDeadChainInVariation = true;
    SubBoardRenderer small = new SubBoardRenderer(false);
    LizzieFrame.subBoardRenderer = small;
    play(1, 0);
    play(0, 0);
    MoveData capture = answer("A8", 80, 6.5);
    Lizzie.board.getData().bestMoves = List.of(capture);
    BufferedImage image = draw(small, 200, 200);

    assertEquals(Stone.WHITE, Lizzie.board.getStones()[Board.getIndex(0, 0)]);
    Color corner = new Color(middle(image, grid(small), 0, 0));
    assertTrue(corner.getBlue() < 200, "the wood shimmers through: " + corner);
  }

  private static MoveData answer(String point, double winrate, double score) {
    MoveData move = new MoveData();
    move.coordinate = point;
    move.winrate = winrate;
    move.scoreMean = score;
    move.isKataData = true;
    move.playouts = 100;
    move.variation = List.of(point);
    return move;
  }

  private static BufferedImage around(BufferedImage image, Rectangle grid, int x, int y) {
    return image.getSubimage(
        grid.x + grid.width * x - grid.width / 2,
        grid.y + grid.height * y - grid.height / 2,
        grid.width,
        grid.height);
  }

  private static int pixels(BufferedImage image) {
    int w = image.getWidth();
    return Arrays.hashCode(image.getRGB(0, 0, w, image.getHeight(), null, 0, w));
  }

  /** Whether something is drawn on the middle of the stone at a point. */
  private static boolean marked(BufferedImage image, Rectangle grid, int x, int y) {
    int cx = grid.x + grid.width * x;
    int cy = grid.y + grid.height * y;
    int stone = image.getRGB(cx + grid.width / 3, cy);
    for (int i = -grid.width / 6; i <= grid.width / 6; i++)
      if (image.getRGB(cx + i, cy) != stone || image.getRGB(cx, cy + i) != stone) return true;
    return false;
  }

  /** A theme whose black stones are {@code black} and whose white stones are white. */
  private static Theme theme(Color black) {
    return new Theme() {
      @Override
      public BufferedImage background() {
        return new BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB);
      }

      @Override
      public BufferedImage board() {
        BufferedImage wood = new BufferedImage(250, 250, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 250 * 250; i++) wood.setRGB(i % 250, i / 250, 0xff806000 + i % 250);
        return wood;
      }

      @Override
      public boolean isUsingCustomBoardImage() {
        return false;
      }

      @Override
      public boolean usesStockBackground() {
        return false;
      }

      @Override
      public List<BufferedImage> stoneVariants(boolean isBlack) {
        BufferedImage stone = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = stone.createGraphics();
        g.setColor(isBlack ? black : Color.WHITE);
        g.fillRect(0, 0, 100, 100);
        g.dispose();
        return List.of(stone);
      }
    };
  }

  private static void size(int w, int h) throws Exception {
    Board.boardWidth = w;
    Board.boardHeight = h;
    Zobrist.init();
    Board b = allocate(QuietBoard.class);
    b.setHistory(new BoardHistoryList(BoardData.empty(w, h)));
    Lizzie.board = b;
  }

  private static void play(int x, int y) {
    BoardHistoryList history = Lizzie.board.getHistory();
    history.place(x, y, history.isBlacksTurn() ? Stone.BLACK : Stone.WHITE, false);
  }

  private static BufferedImage draw(BoardRenderer renderer, int w, int h) {
    renderer.setLocation(0, 0);
    renderer.setBoardLength(w, h);
    BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    renderer.draw(g);
    g.dispose();
    return image;
  }

  private static BufferedImage draw(SubBoardRenderer renderer, int w, int h) {
    renderer.setLocation(0, 0);
    renderer.setBoardLength(w, h);
    BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    renderer.draw(g);
    g.dispose();
    return image;
  }

  private static Rectangle grid(SubBoardRenderer small) {
    int[] sizes = SubBoardRenderer.availableLength(200, 200, false);
    int square = (sizes[2] - 1) / (Board.boardWidth - 1);
    return new Rectangle(small.x + sizes[1], small.y + sizes[4], square, square);
  }

  /** The colour next to the lines in the middle of a point. */
  private static int middle(BufferedImage image, Rectangle grid, int x, int y) {
    return image.getRGB(grid.x + grid.width * x + 2, grid.y + grid.height * y + 2);
  }

  /** The colour a little below and right of the middle of a point, clear of most marks. */
  private static int at(BufferedImage image, Rectangle grid, int x, int y) {
    int off = grid.width * 3 / 10;
    return image.getRGB(grid.x + grid.width * x + off, grid.y + grid.height * y + off / 2);
  }

  /** A board that only keeps the position: nothing outside it is told about a move. */
  private static final class QuietBoard extends Board {
    @Override
    public void clearAfterMove() {}
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (T) ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
  }
}
