package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostMeter;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** A desk without a window: one game, and an engine that answers what the test says. */
final class FakeStudyDesk implements StudyDesk {
  final Game game = new Game();
  final StudySettings settings = new StudySettings(() -> null);
  final StudyEngine engine;
  final HumanLens lens;
  final StudyBoard drawing =
      new StudyBoard(() -> new StudyBoard.Grid(40, 40, 40, 40, 19), (black, size) -> null);
  PracticeDesk practice;
  boolean taken;
  boolean sound = true;

  /** The settings that say whether there is sound, in place of {@link #sound}. */
  featurecat.lizzie.Config config;

  boolean live;
  int calls;
  boolean suggestionsHidden;
  MyGames myGames;
  Path opened;

  /** What putting a record on the board does, in place of reading it. */
  Runnable board = () -> {};

  private final java.util.Set<Object> hiding = new java.util.HashSet<>();
  List<StudyMove> grilled = List.of();
  String downloadProblem;
  int downloads;

  FakeStudyDesk(StudyEngine.Starter starter) {
    engine = new StudyEngine(starter);
    lens = new HumanLens(engine, null);
    myGames =
        new MyGames(
            Path.of(System.getProperty("java.io.tmpdir"), "no-fox-games"), new NoFox(), engine);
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
    return config == null ? sound : SoundSwitch.isOn(config);
  }

  @Override
  public void turnSoundOn() {
    sound = true;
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
  public void open(Path record, Runnable then) {
    opened = record;
    board.run();
    then.run();
  }

  /** The language model, or null for none. */
  AskModels.Talk model;

  final ProverbBook proverbs =
      new ProverbBook(
          Path.of(
              System.getProperty("java.io.tmpdir"), "proverbs-" + System.nanoTime() + ".jsonl"));

  @Override
  public ProverbBook proverbs() {
    return proverbs;
  }

  @Override
  public AskModels models() {
    return new AskModels() {
      @Override
      public Optional<Talk> connect() {
        return Optional.ofNullable(model);
      }

      @Override
      public boolean setUp(java.awt.Component parent) {
        return false;
      }
    };
  }

  private Rectangle window = new Rectangle(0, 0, 1200, 900);
  private Runnable moved = () -> {};

  @Override
  public Rectangle window() {
    return window;
  }

  void setWindow(int x, int y, int width, int height) {
    window = new Rectangle(x, y, width, height);
    moved.run();
  }

  @Override
  public void onRoom(Runnable moved) {
    this.moved = moved;
  }

  @Override
  public StudyQuery query(BoardHistoryNode node) {
    JSONArray moves = new JSONArray();
    for (BoardHistoryNode n = node; n.previous().isPresent(); n = n.previous().get()) {
      int[] p = n.getData().lastMove.get();
      moves.put(
          new JSONArray()
              .put(n.getData().blackToPlay ? "W" : "B")
              .put(StudyQuery.name(p[1] * 19 + p[0], 19, 19)));
    }
    JSONArray forward = new JSONArray();
    for (int i = moves.length() - 1; i >= 0; i--) forward.put(moves.get(i));
    return StudyQuery.of(
        new JSONObject()
            .put("moves", forward)
            .put("rules", "chinese")
            .put("komi", 7.5)
            .put("boardXSize", 19)
            .put("boardYSize", 19));
  }

  @Override
  public Rectangle boardArea() {
    return new Rectangle(0, 0, 800, 800);
  }

  @Override
  public StudyBoard drawing() {
    return drawing;
  }

  @Override
  public void hideSuggestions(Object who, boolean hidden) {
    if (hidden) hiding.add(who);
    else hiding.remove(who);
    suggestionsHidden = !hiding.isEmpty();
  }

  @Override
  public boolean live() {
    return live;
  }

  @Override
  public void callAttention() {
    calls++;
  }

  @Override
  public boolean boardTaken() {
    return taken;
  }

  /** The kifus of the Opening Explorer. */
  final List<featurecat.lizzie.explorer.OpeningDatabase.GameRef> kifus =
      new java.util.ArrayList<>();

  final java.util.Map<Integer, String> records = new java.util.HashMap<>();
  GhostStyle ghostPlayed;

  /** Without one, nobody's strength is looked into. */
  GhostMeter meter;

  GhostHome.Game ghostGame;

  @Override
  public GhostMaker ghosts() {
    return new GhostMaker(
        myGames,
        new featurecat.lizzie.practice.GameShelf.Library() {
          @Override
          public void games(
              Consumer<List<featurecat.lizzie.explorer.OpeningDatabase.GameRef>> result) {
            result.accept(kifus);
          }

          @Override
          public String record(int id) {
            return records.get(id);
          }
        },
        meter);
  }

  @Override
  public void playGhost(GhostStyle ghost) {
    ghostPlayed = ghost;
  }

  @Override
  public GhostHome.Game ghostGame() {
    return ghostGame;
  }

  @Override
  public boolean grill(List<StudyMove> mistakes) {
    grilled = mistakes;
    return true;
  }

  @Override
  public void downloadHumanNetwork(DoubleConsumer progress, Consumer<String> done) {
    downloads++;
    progress.accept(0.5);
    done.accept(downloadProblem);
  }

  /** The board of {@link FakeStudyDesk}. */
  static final class Game implements GrillMeHost {
    BoardHistoryNode root;
    BoardHistoryNode current;
    BoardMarks marks;

    /** The position on the board when it was last redrawn. */
    BoardHistoryNode redrawn;

    final List<Integer> played = new java.util.ArrayList<>();
    int layouts;
    int analyses;
    boolean analysing;

    @Override
    public BoardHistoryNode root() {
      return root;
    }

    @Override
    public BoardHistoryNode current() {
      return current;
    }

    @Override
    public void show(BoardHistoryNode node) {
      current = node;
    }

    @Override
    public BoardHistoryNode play(int x, int y) {
      played.add(y * 19 + x);
      return current;
    }

    @Override
    public boolean occupied(int x, int y) {
      return false;
    }

    @Override
    public void remove(BoardHistoryNode variation) {}

    @Override
    public Optional<int[]> boardPoint(int screenX, int screenY) {
      return Optional.of(new int[] {screenX, screenY});
    }

    @Override
    public int boardWidth() {
      return 19;
    }

    @Override
    public int boardHeight() {
      return 19;
    }

    @Override
    public ProblemListSnapshot problems() {
      return null;
    }

    @Override
    public String playerName(boolean black) {
      return black ? "Black" : "White";
    }

    @Override
    public boolean engineReady() {
      return true;
    }

    @Override
    public void keepAnalysing() {}

    @Override
    public void hideAnalysis() {}

    @Override
    public void restoreAnalysis() {}

    @Override
    public void setMarks(BoardMarks marks) {
      this.marks = marks;
    }

    @Override
    public void refreshBoard() {
      redrawn = current;
    }

    @Override
    public void relayout() {
      layouts++;
    }

    @Override
    public boolean coachActive() {
      return false;
    }

    @Override
    public void analyseGame() {
      analyses++;
    }
  }
}
