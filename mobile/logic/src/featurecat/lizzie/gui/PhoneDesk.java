package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.phoneapp.JsNode;
import featurecat.lizzie.practice.Classics;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.practice.PuzzleFinder;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Rectangle;
import java.awt.Screen;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.dom.html.HTMLCanvasElement;

/** The page as the study tools' and the drills' desk. */
public final class PhoneDesk implements StudyDesk, PracticeDesk {
  /** The answer to a question: KataGo's JSON, or what went wrong. */
  @JSFunctor
  public interface Answer extends JSObject {
    void come(String json, String problem);
  }

  /** Whether nobody waits for an answer any more. */
  @JSFunctor
  public interface Dropped extends JSObject {
    boolean is();
  }

  @JSFunctor
  public interface Done extends JSObject {
    void run();
  }

  /** What the page does for the study tools. */
  public interface Page extends JSObject {
    PhoneBoard.Page board();

    /** Asks the computer or the phone's own networks, in KataGo's JSON. */
    void ask(String query, Dropped dropped, Answer answer);

    /** Whether the computer is there to be asked. */
    boolean far();

    /** The position of a node with its moves, see Kifu.question. */
    String question(JsNode node);

    /** How the game ended, or "". */
    String result();

    /** Where the board is: [left, top, width, height, first line's left, its top, square]. */
    String place();

    /** The room for cards: [width, height]. */
    String room();

    HTMLCanvasElement stone(boolean black, int size);

    HTMLCanvasElement wood();

    void hideSuggestions(boolean hidden);

    boolean boardTaken();

    void openGame(String record, Done then);

    boolean grill(String mistakes);

    /** The first node of a record that stays off the board. */
    JsNode read(String record);

    /** Opens the sheet of a new game with the ghost as the opponent. */
    void playGhost();

    /** Opens the list of the player's own games. */
    void openMyGames();

    /** Gives the practice window its place, see {@link PhoneStudy#practice}. */
    void openPractice();

    void openBosses();

    void openProgress();

    /**
     * What Fox shows of its games: "uid" of a name, "nick" of a uid, "games" of a uid after a
     * game's id, or one "game".
     */
    void fox(String what, String of, String after, Answer answer);

    /** Plays a sound of the app, or one that {@code maker} makes the first time it is asked for. */
    void sound(String name, PhoneSound.Maker maker);

    /** Fetches the human network; hears the share that is there, and what went wrong or null. */
    void humanNetwork(Answer done);
  }

  /** The width of a {@link StudyCard}. */
  private static final int CARD = 330;

  private final Page page;
  private final PhoneBoard board;
  private final StudySettings settings;
  private final StudyEngine engine;
  private final HumanLens lens;
  private final StudyBoard drawing = new StudyBoard(this::grid, this::stone);
  private final Set<Object> hiding = new HashSet<>();
  private final GameShelf games;
  private final MyGames myGames;
  private final GhostMaker ghosts;

  /** A page keeps its files in memory; the computer keeps more. */
  private static final int GAMES_KEPT = 600;

  private AnswerLog answers;
  private PuzzlePool puzzles;
  private ProverbBook proverbs;

  PhoneDesk(Page page) {
    Config config = new Config();
    this.page = page;
    this.board = new PhoneBoard(page.board());
    this.settings = new StudySettings(() -> config);
    this.engine = new StudyEngine(this::ask);
    this.lens = new HumanLens(engine, LiveStudyDesk.folder().resolve("human-views.jsonl"));
    this.games = new GameShelf(new NoLibrary(), new Random());
    this.myGames =
        new MyGames(
            LiveStudyDesk.folder().resolve("fox"), new PhoneFox(page), engine, GAMES_KEPT);
    this.ghosts = new GhostMaker(myGames, new OldGames());
    drawing.over(p -> board.occupied(p % board.boardWidth(), p / board.boardWidth()));
  }

  /** There is no library of games on a phone yet, so the drills take the games that come along. */
  private static final class NoLibrary implements GameShelf.Library {
    @Override
    public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
      result.accept(List.of());
    }

    @Override
    public String record(int id) {
      return null;
    }
  }

  /** Shusaku's games as a library, so that he has a ghost, too. */
  private static final class OldGames implements GameShelf.Library {
    @Override
    public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
      List<OpeningDatabase.GameRef> all = new ArrayList<>();
      for (PlayedGame game : Classics.games()) {
        all.add(new OpeningDatabase.GameRef(all.size(), professional(game.info()), true));
      }
      result.accept(all);
    }

    /** He had other family names before he was Honinbo. */
    private static String name(String player) {
      return player.endsWith(" Shusaku") ? "Honinbo Shusaku" : player;
    }

    /** A dan of 1850 is not one of today. */
    private static GameMetadata professional(GameMetadata info) {
      return new GameMetadata(
          name(info.blackPlayer()),
          name(info.whitePlayer()),
          info.blackRank().replace('d', 'p'),
          info.whiteRank().replace('d', 'p'),
          info.date(),
          "",
          "",
          "",
          info.result(),
          19,
          19,
          info.rules(),
          0,
          0,
          info.source());
    }

    @Override
    public String record(int id) {
      PlayedGame game = Classics.games().get(id);
      StringBuilder sgf = new StringBuilder("(;GM[1]SZ[19]");
      for (int i = 0; i < game.length(); i++) {
        int point = game.moves()[i];
        sgf.append(i % 2 == 0 ? ";B[" : ";W[")
            .append((char) ('a' + point % 19))
            .append((char) ('a' + point / 19))
            .append(']');
      }
      return sgf.append(')').toString();
    }
  }

  /** Whether the computer answers, so a search is no burden for the phone. */
  boolean isFar() {
    return page.far();
  }

  void ask(JSONObject query, StudyEngine.Job job, CompletableFuture<JSONObject> answer) {
    page.ask(
        query.toString(),
        job::isCancelled,
        (json, problem) -> {
          if (problem == null) answer.complete(new JSONObject(json));
          else if (problem.equals("no human network")) {
            answer.completeExceptionally(new HumanLens.NoHumanNetwork());
          } else answer.completeExceptionally(new IOException(problem));
        });
  }

  Page page() {
    return page;
  }

  PhoneBoard board() {
    return board;
  }

  @Override
  public GrillMeHost game() {
    return board;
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
  public PracticeDesk practice() {
    return this;
  }

  @Override
  public MyGames myGames() {
    return myGames;
  }

  @Override
  public void openMyGames() {
    page.openMyGames();
  }

  @Override
  public void open(Path record, Runnable then) {
    try {
      page.openGame(Files.readString(record), then::run);
    } catch (IOException e) {
      featurecat.lizzie.util.Utils.showMsg(e.getMessage());
    }
  }

  @Override
  public String result() {
    return page.result();
  }

  @Override
  public ProverbBook proverbs() {
    if (proverbs == null) {
      proverbs = new ProverbBook(LiveStudyDesk.folder().resolve("proverbs.jsonl"));
    }
    return proverbs;
  }

  @Override
  public AskModels models() {
    return null;
  }

  @Override
  public Rectangle window() {
    JSONArray room = new JSONArray(page.room());
    /* a card is almost as wide as a phone, so it stands in the middle */
    int width = (int) down(room.getDouble(0));
    return new Rectangle(
        0, 0, Math.min(width, (width + CARD) / 2 + 18), (int) down(room.getDouble(1)));
  }

  /** CSS pixels of the page as pixels of the desktop. */
  private static double down(double pixels) {
    return pixels / Screen.scale();
  }

  @Override
  public StudyQuery query(BoardHistoryNode node) {
    JSONObject q = new JSONObject(page.question(node.js()));
    int size = q.getInt("size");
    JSONArray stones = new JSONArray();
    for (String colour : List.of("black", "white")) {
      JSONArray points = q.getJSONArray(colour);
      for (int i = 0; i < points.length(); i++) {
        stones.put(move(colour.equals("black") ? 1 : 2, points.getInt(i), size));
      }
    }
    JSONArray moves = new JSONArray();
    JSONArray played = q.getJSONArray("moves");
    for (int i = 0; i + 1 < played.length(); i += 2) {
      moves.put(move(played.getInt(i), played.getInt(i + 1), size));
    }
    return StudyQuery.of(
        new JSONObject()
            .put("initialStones", stones)
            .put("initialPlayer", q.getInt("first") == 1 ? "B" : "W")
            .put("moves", moves)
            .put("rules", q.getBoolean("territory") ? "japanese" : "chinese")
            .put("komi", q.getDouble("komi"))
            .put("boardXSize", size)
            .put("boardYSize", size));
  }

  private static JSONArray move(int colour, int point, int size) {
    return new JSONArray().put(colour == 1 ? "B" : "W").put(StudyQuery.name(point, size, size));
  }

  @Override
  public Rectangle boardArea() {
    JSONArray at = new JSONArray(page.place());
    return new Rectangle(
        (int) Math.round(down(at.getDouble(0))),
        (int) Math.round(down(at.getDouble(1))),
        (int) Math.round(down(at.getDouble(2))),
        (int) Math.round(down(at.getDouble(3))));
  }

  @Override
  public StudyBoard drawing() {
    return drawing;
  }

  private StudyBoard.Grid grid() {
    JSONArray at = new JSONArray(page.place());
    double gap = down(at.getDouble(6));
    return new StudyBoard.Grid(
        down(at.getDouble(4)), down(at.getDouble(5)), gap, gap, Board.boardWidth);
  }

  @Override
  public BufferedImage stone(boolean black, int size) {
    HTMLCanvasElement picture = size <= 0 ? null : page.stone(black, size);
    return picture == null ? null : new BufferedImage(picture);
  }

  @Override
  public BufferedImage wood() {
    HTMLCanvasElement picture = page.wood();
    return picture == null ? null : new BufferedImage(picture);
  }

  @Override
  public BossSound sound() {
    return new PhoneSound(page);
  }

  @Override
  public void hideSuggestions(Object who, boolean hidden) {
    boolean changed = hidden ? hiding.add(who) : hiding.remove(who);
    if (changed) page.hideSuggestions(!hiding.isEmpty());
  }

  @Override
  public boolean boardTaken() {
    return page.boardTaken();
  }

  @Override
  public boolean isLow() {
    return true;
  }

  @Override
  public GhostMaker ghosts() {
    return ghosts;
  }

  @Override
  public void playGhost(GhostStyle ghost) {
    PhoneStudy.offer(ghost);
    page.playGhost();
  }

  @Override
  public GhostHome.Game ghostGame() {
    PhoneCoach coach = PhoneCoach.game();
    return coach == null ? null : coach.ghostGame();
  }

  @Override
  public boolean grill(List<StudyMove> mistakes) {
    if (mistakes.isEmpty()) return false;
    JSONArray moves = new JSONArray();
    for (StudyMove m : mistakes) {
      moves.put(
          new JSONObject()
              .put("number", m.number())
              .put("black", m.black())
              .put("move", m.played())
              .put("winrate", 100 * m.winrateLost())
              .put("points", m.pointsLost()));
    }
    return page.grill(moves.toString());
  }

  @Override
  public void downloadHumanNetwork(DoubleConsumer progress, Consumer<String> done) {
    page.humanNetwork(
        (share, problem) -> {
          if (share != null) progress.accept(Double.parseDouble(share));
          else done.accept(problem);
        });
  }

  @Override
  public void showProgress() {
    page.openProgress();
  }

  @Override
  public void trained() {
    PhoneProgress.trained();
  }

  // The drills

  @Override
  public AnswerLog answers() {
    if (answers == null) {
      answers = new AnswerLog(LiveStudyDesk.folder().resolve("answers.jsonl"));
    }
    return answers;
  }

  @Override
  public GameShelf games() {
    return games;
  }

  @Override
  public PuzzlePool puzzles() {
    if (puzzles == null) {
      puzzles =
          new PuzzlePool(
              LiveStudyDesk.folder().resolve("puzzles.jsonl"),
              new PuzzleFinder(games, engine, lens));
    }
    return puzzles;
  }

  @Override
  public void close() {}
}
