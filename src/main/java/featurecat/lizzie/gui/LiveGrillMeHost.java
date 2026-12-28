package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.EngineManager;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GrillGrade;
import java.util.Optional;
import java.util.function.Supplier;

/** {@link GrillMeHost} for the main window. */
final class LiveGrillMeHost implements GrillMeHost {
  private final LizzieFrame frame;
  private final Supplier<Board> board;
  private final Supplier<Leelaz> engine;
  private final Supplier<Config> config;
  private final CoachFocusLayout focusLayout = new CoachFocusLayout();

  private boolean hidden;
  private boolean blackCandidates;
  private boolean whiteCandidates;
  private boolean nextMoves;
  private boolean estimate;
  private boolean policy;
  private boolean heatmap;
  private boolean winrateGraph;
  private boolean titleWinrate;
  private Leelaz startedEngine;

  LiveGrillMeHost(
      LizzieFrame frame, Supplier<Board> board, Supplier<Leelaz> engine, Supplier<Config> config) {
    this.frame = frame;
    this.board = board;
    this.engine = engine;
    this.config = config;
  }

  @Override
  public BoardHistoryNode root() {
    Board current = board.get();
    return current == null ? null : current.getHistory().getStart();
  }

  @Override
  public BoardHistoryNode current() {
    Board current = board.get();
    return current == null ? null : current.getHistory().getCurrentHistoryNode();
  }

  @Override
  public void show(BoardHistoryNode node) {
    Board current = board.get();
    if (current != null && node != null && current.getHistory().getCurrentHistoryNode() != node) {
      current.moveToAnyPosition(node);
    }
  }

  @Override
  public BoardHistoryNode play(int x, int y) {
    Board current = board.get();
    if (current == null) {
      return null;
    }
    current.place(x, y);
    return current.getHistory().getCurrentHistoryNode();
  }

  @Override
  public boolean occupied(int x, int y) {
    Board current = board.get();
    return current != null && current.hasStoneAt(new int[] {x, y});
  }

  @Override
  public void remove(BoardHistoryNode variation) {
    Board current = board.get();
    if (current == null || variation == null || variation.previous().isEmpty()) {
      return;
    }
    BoardHistoryNode parent = variation.previous().get();
    int index = parent.indexOfNode(variation);
    if (index <= 0) {
      return; // never the game's own line
    }
    for (BoardHistoryNode node = current.getHistory().getCurrentHistoryNode();
        node != null;
        node = node.previous().orElse(null)) {
      if (node == variation) {
        current.moveToAnyPosition(parent);
        break;
      }
    }
    parent.deleteChild(index);
  }

  @Override
  public Optional<int[]> boardPoint(int screenX, int screenY) {
    BoardRenderer renderer = LizzieFrame.boardRenderer;
    return renderer == null
        ? Optional.empty()
        : renderer.convertScreenToCoordinates(screenX, screenY);
  }

  @Override
  public int boardWidth() {
    return Board.boardWidth;
  }

  @Override
  public int boardHeight() {
    return Board.boardHeight;
  }

  @Override
  public ProblemListSnapshot problems() {
    frame.refreshProblemListSnapshot();
    return frame.getProblemListSnapshot();
  }

  @Override
  public String playerName(boolean black) {
    Board current = board.get();
    GameInfo info = current == null ? null : current.getHistory().getGameInfo();
    String name = info == null ? "" : black ? info.getPlayerBlack() : info.getPlayerWhite();
    return name == null ? "" : name.trim();
  }

  @Override
  public boolean engineReady() {
    Leelaz current = engine.get();
    return current != null && current.isLoaded();
  }

  @Override
  public boolean engineOff() {
    Leelaz current = engine.get();
    return EngineManager.isEmpty
        || current == null
        || !current.isStarted()
        || current.isDownWithError;
  }

  @Override
  public void keepAnalysing() {
    Leelaz current = engine.get();
    if (current != null && current.isLoaded() && !current.isPondering()) {
      current.togglePonder();
      startedEngine = current; // the newest: the engine may be switched during a round
    }
  }

  @Override
  public void hideAnalysis() {
    Config settings = config.get();
    if (hidden || settings == null) {
      return;
    }
    hidden = true;
    frame.wholeGameAnalysisResultView().hold(true); // an analysed game shows candidates otherwise
    blackCandidates = settings.showBlackCandidates;
    whiteCandidates = settings.showWhiteCandidates;
    nextMoves = settings.showNextMoves;
    estimate = settings.showKataGoEstimate;
    policy = frame.isShowingPolicy;
    heatmap = frame.isShowingHeatmap;
    winrateGraph = settings.showWinrateGraph;
    titleWinrate = settings.showTitleWr;
    settings.showWinrateGraph = false;
    settings.showTitleWr = false;
    settings.showBlackCandidates = false;
    settings.showWhiteCandidates = false;
    settings.showNextMoves = false;
    settings.showKataGoEstimate = false;
    settings.showBestMovesTemporarily = false;
    frame.isShowingPolicy = false;
    frame.isShowingHeatmap = false;
    frame.clearKataEstimate();
    focusLayout.enter(frame, settings);
  }

  @Override
  public void showHints(boolean shown) {
    Config settings = config.get();
    if (!hidden || settings == null) {
      return;
    }
    settings.showBlackCandidates = shown && blackCandidates;
    settings.showWhiteCandidates = shown && whiteCandidates;
    settings.showWinrateGraph = shown && winrateGraph;
    settings.showTitleWr = shown && titleWinrate;
    frame.wholeGameAnalysisResultView().hold(!shown);
    frame.refreshContainer();
  }

  @Override
  public void restoreAnalysis() {
    Leelaz started = startedEngine;
    startedEngine = null;
    if (started != null && started == engine.get() && started.isPondering()) {
      started.togglePonder();
    }
    Config settings = config.get();
    if (!hidden || settings == null) {
      return;
    }
    hidden = false;
    frame.wholeGameAnalysisResultView().hold(false);
    settings.showBlackCandidates = blackCandidates;
    settings.showWhiteCandidates = whiteCandidates;
    settings.showNextMoves = nextMoves;
    settings.showKataGoEstimate = estimate;
    settings.showWinrateGraph = winrateGraph;
    settings.showTitleWr = titleWinrate;
    frame.isShowingPolicy = policy;
    frame.isShowingHeatmap = heatmap;
    focusLayout.exit(frame, settings);
  }

  @Override
  public void setMarks(BoardMarks marks) {
    if (LizzieFrame.boardRenderer != null) {
      LizzieFrame.boardRenderer.setCoachMarks(marks);
    }
  }

  @Override
  public void refreshBoard() {
    frame.refresh();
  }

  @Override
  public void relayout() {
    frame.reSetLoc();
    frame.refresh();
  }

  @Override
  public boolean coachActive() {
    return frame.hasActiveHumanSlGame();
  }

  @Override
  public boolean gameOnBoard() {
    return GameEditGuard.gameOnBoard(frame);
  }

  @Override
  public void answered(BoardHistoryNode position, GrillGrade grade, long millis) {
    if (frame.study == null) return;
    frame
        .study
        .desk()
        .practice()
        .answers()
        .add(GrillRecord.of(StudyDesk.key(this, position), position, grade, millis));
  }

  @Override
  public void analyseGame() {
    frame.flashAnalyzeGame(true, false);
  }

  @Override
  public java.awt.image.BufferedImage boardTexture() {
    Config current = config.get();
    return current == null || current.theme == null ? null : current.theme.board();
  }
}
