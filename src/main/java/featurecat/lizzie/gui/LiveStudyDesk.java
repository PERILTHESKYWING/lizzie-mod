package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.AnalysisRequestBuilder;
import featurecat.lizzie.analysis.HumanSlAnalysisRunner;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.analysis.remote.PhoneVault;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostMeter;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.phone.PhoneQuestions;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.SGFParser;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.theme.Theme;
import featurecat.lizzie.training.GameResult;
import featurecat.lizzie.training.GrillPuzzle;
import featurecat.lizzie.util.AnalysisEngineCommandHelper;
import featurecat.lizzie.util.KataGoAutoSetupHelper;
import featurecat.lizzie.util.Utils;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Taskbar;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** {@link StudyDesk} for the main window. */
final class LiveStudyDesk implements StudyDesk {
  private static final Logger LOG = LoggerFactory.getLogger(LiveStudyDesk.class);

  private final LizzieFrame frame;
  private final GrillMeHost game;
  private final StudySettings settings;
  private final StudyEngine engine;
  private final HumanLens lens;
  private final StudyBoard drawing = new StudyBoard(this::grid, this::stone);
  private final Supplier<Board> board;
  private final Supplier<Leelaz> boardEngine;
  private final Supplier<Config> config;
  private final Set<Object> hiding = new HashSet<>();
  private final PracticeDesk practice;
  private final Earnings earnings;
  private final MyGames myGames;
  private final GhostMaker ghosts;
  private ProverbBook proverbs;
  private ThemedStones stones;
  private Theme stonesOf;

  LiveStudyDesk(
      LizzieFrame frame,
      Supplier<Board> board,
      Supplier<Leelaz> boardEngine,
      Supplier<Config> config) {
    this.frame = frame;
    this.board = board;
    this.boardEngine = boardEngine;
    this.config = config;
    this.game = new LiveGrillMeHost(frame, board, boardEngine, config);
    this.settings = new StudySettings(config);
    drawing
        .over(p -> game.occupied(p % game.boardWidth(), p / game.boardWidth()))
        .at(this::boardArea);
    this.engine = new StudyEngine(() -> start(config.get()));
    this.lens = new HumanLens(engine, folder().resolve("human-views.jsonl"));
    this.myGames = new MyGames(folder().resolve("fox"), new FoxImportSource(), engine);
    Supplier<OpeningExplorerService> kifus =
        () -> frame.openingExplorer == null ? null : frame.openingExplorer.service();
    this.earnings =
        LiveProgress.earnings(
            () -> practice().answers().all(), frame::getLayeredPane, this::showProgress);
    this.practice = new LivePracticeDesk(this, config, kifus, this::stone, this::trained);
    this.ghosts =
        new GhostMaker(
            myGames,
            LivePracticeDesk.library(kifus),
            new GhostMeter(folder().resolve("ghosts"), engine));
  }

  /** The study tools of the main window, and what the user's phone may ask of them. */
  static StudyHome home(
      LizzieFrame frame,
      Supplier<Board> board,
      Supplier<Leelaz> boardEngine,
      Supplier<Config> config) {
    LiveStudyDesk desk = new LiveStudyDesk(frame, board, boardEngine, config);
    ProgressForPhone.Library[] library = {null};
    PhoneQuestions.More more =
        LiveProgress.forPhone(
            () -> {
              OpeningExplorerPanel explorer = frame.openingExplorer;
              if (library[0] == null && explorer != null) library[0] = explorer.forPhone(config);
              return library[0];
            },
            () -> desk.practice().answers());
    return new StudyHome(
        desk,
        new PhoneHome(
                desk.settings(), desk::engine, LiveStudyDesk::phoneGames, new PhoneVault(), more)
            .with(PhoneTurn.live()));
  }

  /** Where the study tools keep their data. */
  static Path folder() {
    return folder(Config.resolvedWorkDirPath());
  }

  static Path folder(Path work) {
    return work.resolve("study");
  }

  /** Where the games of the user's phone are saved. */
  static Path phoneGames() {
    return phoneGames(Config.resolvedWorkDirPath());
  }

  static Path phoneGames(Path work) {
    return work.resolve("phone-games");
  }

  /**
   * Starts the settings' analysis engine for the study tools, with the human network when it is
   * installed.
   */
  static StudyEngine.Link start(Config config) throws IOException {
    AnalysisEngineCommandHelper.Result command =
        AnalysisEngineCommandHelper.resolveHumanSlCommand(config);
    if (!command.isSuccess()) throw new IOException(command.getMessage());
    Path human = HumanSlGameController.resolveDefaultHumanModel();
    HumanSlAnalysisRunner runner =
        new HumanSlAnalysisRunner(
            command.getCommand(), human, HumanSlAnalysisRunner.LaunchProfile.STUDY);
    return new StudyEngine.Link() {
      @Override
      public JSONObject request(JSONObject query, Duration timeout) throws Exception {
        JSONObject settings = query.optJSONObject("overrideSettings");
        if (human == null && settings != null && settings.has("humanSLProfile")) {
          throw new HumanLens.NoHumanNetwork();
        }
        return runner.request(query, timeout);
      }

      @Override
      public void close() {
        runner.close();
      }
    };
  }

  @Override
  public GrillMeHost game() {
    return game;
  }

  @Override
  public StudyEngine engine() {
    return engine;
  }

  @Override
  public HumanLens lens() {
    return lens;
  }

  @Override
  public StudySettings settings() {
    return settings;
  }

  @Override
  public boolean soundOn() {
    return SoundSwitch.isOn(config.get());
  }

  @Override
  public void turnSoundOn() {
    SoundSwitch.turn(config.get(), true);
  }

  @Override
  public PracticeDesk practice() {
    return practice;
  }

  @Override
  public MyGames myGames() {
    return myGames;
  }

  @Override
  public void openMyGames() {
    frame.toFront();
    frame.study.myGames();
  }

  @Override
  public String foxName() {
    Config current = config.get();
    boolean named = current != null && !current.lastFoxQueryByUid && current.lastFoxName != null;
    return named ? current.lastFoxName : "";
  }

  @Override
  public void open(Path record, Runnable then) {
    if (!frame.loadFile(record.toFile(), true, false)) return;
    // Loading ends with steps of its own on the event thread; the game is on the board after them.
    SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(then));
  }

  @Override
  public String result() {
    Board current = board.get();
    String result = current == null ? null : current.getHistory().getGameInfo().getResult();
    return result == null ? "" : result;
  }

  @Override
  public boolean live() {
    return LizzieFrame.urlSgf || frame.foxLiveDialog != null && frame.foxLiveDialog.isLive();
  }

  @Override
  public void callAttention() {
    if (frame.isActive() || !Taskbar.isTaskbarSupported()) return;
    Taskbar bar = Taskbar.getTaskbar();
    if (bar.isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW)) {
      bar.requestWindowUserAttention(frame);
    } else if (bar.isSupported(Taskbar.Feature.USER_ATTENTION)) {
      bar.requestUserAttention(true, false);
    }
  }

  @Override
  public ProverbBook proverbs() {
    if (proverbs == null) proverbs = new ProverbBook(folder().resolve("proverbs.jsonl"));
    return proverbs;
  }

  @Override
  public AskModels models() {
    return new LiveAskModels();
  }

  @Override
  public Rectangle window() {
    return frame.mainPanel == null ? null : frame.mainPanel.getBounds();
  }

  @Override
  public void onRoom(Runnable moved) {
    frame.mainPanel.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(ComponentEvent event) {
            moved.run();
          }

          @Override
          public void componentMoved(ComponentEvent event) {
            moved.run();
          }
        });
  }

  @Override
  public StudyQuery query(BoardHistoryNode node) {
    return StudyQuery.of(
        AnalysisRequestBuilder.buildRequest("study", node, 1, false, false, false));
  }

  @Override
  public Rectangle boardArea() {
    BoardRenderer renderer = LizzieFrame.boardRenderer;
    if (renderer == null || frame.mainPanel == null) return null;
    Point at = renderer.getLocation(); // the board panel paints in device pixels
    return new Rectangle(
        frame.mainPanel.getX() + Utils.zoomIn(at.x),
        frame.mainPanel.getY() + Utils.zoomIn(at.y),
        Utils.zoomIn(renderer.boardWidth),
        Utils.zoomIn(renderer.boardHeight));
  }

  @Override
  public StudyBoard drawing() {
    return drawing;
  }

  /** The board's lines inside {@link #boardArea}. */
  private StudyBoard.Grid grid() {
    BoardRenderer renderer = LizzieFrame.boardRenderer;
    if (renderer == null) return null;
    Rectangle lines = renderer.grid();
    Point at = renderer.getLocation();
    double scale = Config.isScaled ? Lizzie.javaScaleFactor : 1;
    return new StudyBoard.Grid(
        (lines.x - at.x) / scale,
        (lines.y - at.y) / scale,
        lines.width / scale,
        lines.height / scale,
        Board.boardWidth);
  }

  @Override
  public BufferedImage stone(boolean black, int size) {
    Config current = config.get();
    if (current == null || current.theme == null || size <= 0) return null;
    if (stones == null || stonesOf != current.theme) {
      stonesOf = current.theme;
      stones = ThemedStones.of(stonesOf);
    }
    return stones.stone(black, size, 0);
  }

  @Override
  public void hideSuggestions(Object who, boolean hidden) {
    boolean changed = hidden ? hiding.add(who) : hiding.remove(who);
    if (!changed) return;
    frame.wholeGameAnalysisResultView().hideForThinking(!hiding.isEmpty());
    frame.refresh(); // the moves themselves are drawn or left out, not only shown again
  }

  @Override
  public boolean boardTaken() {
    return game.coachActive()
        || frame.grillMePanel != null && frame.grillMePanel.controller().isOpen();
  }

  @Override
  public void clearSide() {
    OpeningExplorerPanel explorer = frame.openingExplorer;
    if (explorer != null && explorer.isVisible()) explorer.toggle();
  }

  @Override
  public void showProgress() {
    showProgress(ProgressNav.Place.OVERVIEW);
  }

  private void showProgress(ProgressNav.Place page) {
    if (frame.openingExplorer != null) frame.openingExplorer.showProgress(page);
  }

  @Override
  public void beginProgress() {
    if (frame.openingExplorer == null) return;
    frame.openingExplorer.progressHome().begin(config, this::boardGame, this::engineWanted);
  }

  @Override
  public void closeProgress() {
    if (frame.openingExplorer != null) frame.openingExplorer.progressHome().close();
  }

  /** The game on the board without its analysis, "" when no move was played. */
  private String boardGame() {
    Board current = board.get();
    if (current == null || current.getHistory().getStart().next().isEmpty()) return "";
    try {
      return SGFParser.saveSnapshot(current, true, false, false);
    } catch (IOException e) {
      LOG.warn("Could not write down the game on the board", e);
      return "";
    }
  }

  /** Whether the user is at something the engine has to be quick for. */
  private boolean engineWanted() {
    if (boardTaken() || live()) return true;
    if (frame.analysisEngine != null && frame.analysisEngine.isAnalysisInProgress()) return true;
    Leelaz current = boardEngine.get();
    return frame.isActive() && current != null && current.isPondering();
  }

  @Override
  public void trained() {
    LiveProgress.trained();
    earnings.trained();
  }

  @Override
  public GhostMaker ghosts() {
    return ghosts;
  }

  @Override
  public void playGhost(GhostStyle ghost) {
    frame.study.ghosts().offer(ghost);
    frame.startHumanSlGameDialog();
  }

  @Override
  public GhostHome.Game ghostGame() {
    HumanSlGameController coach = frame.humanSlGame;
    if (coach == null || coach.isFinished()) return null;
    if (!(coach.opponent() instanceof GhostStyle style)) return null;
    boolean black = coach.humanPlaysBlack();
    GameResult result = coach.result();
    boolean decided = result != null && result.isCounted() && !result.isDraw();
    return new GhostHome.Game(style.ghost(), black, decided ? result.blackWins() == black : null);
  }

  @Override
  public boolean grill(List<StudyMove> mistakes) {
    if (mistakes.isEmpty() || frame.grillMePanel == null || GameEditGuard.gameFirst()) return false;
    List<GrillPuzzle> puzzles =
        mistakes.stream()
            .map(
                m ->
                    new GrillPuzzle(
                        m.number(), m.black(), m.played(), 100 * m.winrateLost(), m.pointsLost()))
            .toList();
    return frame.grillMePanel.start(puzzles);
  }

  @Override
  public void downloadHumanNetwork(DoubleConsumer progress, Consumer<String> done) {
    Thread worker =
        new Thread(
            () -> {
              String problem = null;
              try {
                KataGoAutoSetupHelper.downloadHumanSlModel(
                    (text, there, total) -> {
                      double share = total <= 0 ? 0 : there / (double) total;
                      SwingUtilities.invokeLater(() -> progress.accept(share));
                    });
                engine.restart();
              } catch (IOException | RuntimeException failure) {
                LOG.warn("The human network could not be downloaded", failure);
                problem = failure.getLocalizedMessage();
                if (problem == null || problem.isBlank()) problem = failure.toString();
              }
              String result = problem;
              SwingUtilities.invokeLater(() -> done.accept(result));
            },
            "study-human-network");
    worker.setDaemon(true);
    worker.start();
  }
}
