package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.HumanMoveChoice;
import featurecat.lizzie.analysis.PhoneOpponent;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.OpponentStyles;
import featurecat.lizzie.phoneapp.JsNode;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.training.AiResignation;
import featurecat.lizzie.training.CoachLevel;
import featurecat.lizzie.training.GameResult;
import featurecat.lizzie.training.GameTreePosition;
import featurecat.lizzie.training.HumanSlPlaySettings;
import featurecat.lizzie.training.HumanThinkTime;
import featurecat.lizzie.training.MoveFeedback;
import featurecat.lizzie.training.MoveVerdict;
import featurecat.lizzie.training.OwnStrength;
import featurecat.lizzie.training.PlayStrength;
import featurecat.lizzie.training.PositionReview;
import featurecat.lizzie.training.TrainingMode;
import featurecat.lizzie.util.Utils;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.json.JSONArray;
import org.json.JSONObject;
import org.teavm.jso.JSObject;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

/**
 * The AI Coach's game on the phone: chooses the AI's moves and rates the player's with the
 * desktop's code. The page has the board, the clock and the buttons, and says what happens.
 */
public final class PhoneCoach implements CoachGame {
  /** What the page does for the coach. */
  public interface Page extends JSObject {
    /** There is something new to show, see {@link #state}. */
    void changed();
  }

  /** How long a teacher's look at the position after a move may take. */
  private static final int AHEAD_VISITS = 60;

  private static PhoneCoach game;

  private final PhoneDesk desk;
  private final Page page;
  private final CoachLevel level;

  /** The ghost's own strength at the start of the game; null for one of the coach's levels. */
  private final PlayStrength strength;

  /** The same as the page keeps it, with the ghost's other settings; null as well. */
  private final JSONObject begun;


  private final TrainingMode mode;
  private final boolean humanBlack;
  private final int handicap;
  private double komi;
  private final AiResignation resignation;
  private final CoachAssist assist;
  private final PhoneReviewer reviewer;
  private final CompletableFuture<OpponentStyle> style;
  private final BoardHistoryNode start;
  private final StudyEngine.Job job = new StudyEngine.Job();

  private BoardHistoryNode live;
  private CompletableFuture<Optional<MoveFeedback>> judgement;
  private MoveFeedback blunder;
  private GameResult result;
  private boolean thinking;
  private boolean failed;
  private boolean counting;
  private int takeBacks;
  private boolean left;

  /**
   * @param options {black: whether the player has Black, level, style, mode, handicap, komi, from:
   *     how many moves there were before the game}
   * @param kept what {@link #keep} said when the game was put away, or null
   */
  private PhoneCoach(PhoneDesk desk, Page page, JsNode node, JSONObject options, JSONObject kept) {
    this.desk = desk;
    this.page = page;
    level = CoachLevel.named(options.optString("level"), CoachLevel.DEFAULT);
    mode =
        TrainingMode.valueOf(options.optString("mode", TrainingMode.LIVE_FEEDBACK.name())).choice();
    humanBlack = options.getBoolean("black");
    /* only White gives stones */
    handicap = humanBlack ? options.optInt("handicap") : 0;
    komi = options.getDouble("komi");
    resignation = AiResignation.forPlay(level.play());
    assist = new CoachAssist(kept == null ? 0 : kept.optInt("hints"));
    takeBacks = kept == null ? 0 : kept.optInt("takeBacks");
    live = BoardHistoryNode.of(node);
    start = start(live, options.optInt("from"));
    reviewer =
        mode == TrainingMode.LIVE_FEEDBACK
            ? new PhoneReviewer(this::review, this::inGame, this::reviewChanged)
            : null;
    if (reviewer != null && kept != null) CoachRecord.read(kept.optJSONArray("moves"), reviewer);
    begun = options.optJSONObject("strength");
    strength = begun == null ? null : PlayStrength.read(begun);
    style = style(options.optString("style"), options.optString("ghost"));
  }

  /** Where the game of {@code node} began: after {@code moves} moves of the record. */
  private static BoardHistoryNode start(BoardHistoryNode node, int moves) {
    BoardHistoryNode at = node;
    while (at.previous().isPresent() && at.getData().moveNumber > moves) at = at.previous().get();
    return at;
  }

  /**
   * @param name whose ghost it is, "" for the player's own
   */
  private CompletableFuture<OpponentStyle> style(String id, String name) {
    if (!GhostStyle.ID.equals(id)) {
      return CompletableFuture.completedFuture(OpponentStyles.named(id));
    }
    GhostStyle made = PhoneStudy.ghost();
    if (made != null && made.ghost().name().equals(name)) {
      return CompletableFuture.completedFuture(keeping(made));
    }
    /* the app was closed since: the ghost learns its games again */
    GhostMaker maker = desk.ghosts();
    CompletableFuture<Ghost> mine = maker.own(List.of(), desk.settings().rank());
    CompletableFuture<Ghost> again =
        name.isEmpty()
            ? mine
            : maker
                .players()
                .thenCompose(
                    all ->
                        maker.of(
                            all.stream()
                                .filter(player -> player.name().equals(name))
                                .findFirst()
                                .orElseThrow(),
                            List.of()));
    JSONObject was = begun == null ? new JSONObject() : begun;
    int above = was.optInt("above");
    boolean openings = was.optBoolean("openings", true);
    return again
        .thenCombine(
            was.optBoolean("mine") ? mine : again,
            (ghost, like) -> (OpponentStyle) keeping(new GhostStyle(ghost, like, above, openings)))
        .exceptionally(failure -> OpponentStyles.NATURAL);
  }

  /** A game goes on as it began; one from before ghosts had a strength of their own has none. */
  private GhostStyle keeping(GhostStyle ghost) {
    return strength == null ? ghost : ghost.keeping(strength);
  }

  // The page's side

  public static void begin(Page page, JsNode node, String options, String kept) {
    end();
    game =
        new PhoneCoach(
            PhoneStudy.desk(),
            page,
            node,
            new JSONObject(options),
            kept == null ? null : new JSONObject(kept));
  }

  public static void end() {
    if (game != null) game.job.cancel();
    game = null;
  }

  static PhoneCoach game() {
    return game;
  }

  /** The levels, styles and kinds of help a new game chooses from, with their names. */
  public static String choices() {
    JSONArray levels = new JSONArray();
    for (CoachLevel level : CoachLevel.values()) {
      levels.put(
          new JSONObject()
              .put("id", level.name())
              .put("name", CoachLevelText.fox(PhoneCoach::text, level))
              .put("detail", CoachLevelText.grade(PhoneCoach::text, level))
              .put("kataGo", CoachLevelText.kataGo(PhoneCoach::text, level))
              .put("profile", level.play().profile()));
    }
    JSONArray styles = new JSONArray();
    List<OpponentStyle> all = new ArrayList<>(OpponentStyles.ALL);
    if (PhoneStudy.ghost() != null) all.add(PhoneStudy.ghost());
    for (OpponentStyle style : all) {
      styles.put(
          new JSONObject()
              .put("id", style.id())
              .put("name", OpponentStyleText.name(PhoneCoach::text, style))
              .put("detail", OpponentStyleText.hint(PhoneCoach::text, style)));
    }
    JSONArray modes = new JSONArray();
    for (TrainingMode mode : TrainingMode.CHOICES) {
      String[] label = mode.label();
      modes.put(
          new JSONObject()
              .put("id", mode.name())
              .put("name", text(label[0], label[1]))
              .put("detail", text(label[0] + ".desc", "")));
    }
    GhostStyle ghost = PhoneStudy.ghost();
    return new JSONObject()
        .put("levels", levels)
        .put("styles", styles)
        .put("modes", modes)
        .put("usual", CoachLevel.DEFAULT.name())
        .putOpt("ghost", ghost == null ? null : ghost.ghost().name())
        .putOpt("ghostLevel", ghost == null ? null : ghost.strength().level().name())
        .putOpt("ghostStrength", ghost == null ? null : settings(ghost))
        .putOpt("ghostPlays", ghost == null ? null : GhostSheet.headline(ghost))
        .toString();
  }

  /** What a game against the ghost has to keep, so that it goes on as it began. */
  private static JSONObject settings(GhostStyle ghost) {
    return ghost
        .strength()
        .json()
        .put("above", ghost.above())
        .put("openings", ghost.playsOpenings())
        .put("mine", ghost.like().own());
  }

  /** The game stands at {@code node}, where the player is to move. */
  public static void turn(JsNode node) {
    game.live = BoardHistoryNode.of(node);
    game.thinking = false;
    game.failed = false;
    if (game.reviewer != null) game.reviewer.playerToMove(game.live);
  }

  /** The game goes on with another komi, or by other rules. */
  public static void rules(double komi) {
    PhoneCoach g = game;
    g.komi = komi;
    if (g.reviewer == null) return;
    g.reviewer.forget();
    if (g.result == null && !g.counting && g.isHumanTurn()) g.reviewer.playerToMove(g.live);
  }

  /** The player's move led to {@code node}. */
  public static void played(JsNode node) {
    PhoneCoach g = game;
    BoardHistoryNode after = BoardHistoryNode.of(node);
    BoardHistoryNode before = after.previous().orElseThrow();
    g.live = after;
    g.assist.clearTurn();
    g.blunder = null;
    g.judgement =
        g.reviewer == null ? null : g.reviewer.judge(before, after, pointName(after.getData()));
  }

  /** Answers with the AI's move in {@code node}: {move, resign, pause}. */
  public static void reply(JsNode node, PhoneDesk.Answer answer) {
    PhoneCoach g = game;
    BoardHistoryNode position = BoardHistoryNode.of(node);
    g.live = position;
    g.thinking = true;
    g.failed = false;
    g.style
        .thenCompose(
            style -> {
              HumanSlPlaySettings play =
                  OwnStrength.play(g.level, style).givingHandicap(g.handicap);
              return new PhoneOpponent(g.asker(play, style), play).choose(position);
            })
        .whenComplete(
            (choice, failure) -> {
              if (g != game || g.live != position) return;
              if (failure != null || choice.isEmpty()) {
                g.thinking = false;
                g.failed = true;
                answer.come(null, failure == null ? "" : message(failure));
              } else {
                answer.come(g.said(choice.get(), position).toString(), null);
              }
            });
  }

  private static String message(Throwable failure) {
    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
    return String.valueOf(cause.getMessage());
  }

  private JSONObject said(HumanMoveChoice choice, BoardHistoryNode position) {
    int area = Board.boardWidth * Board.boardHeight;
    int number = position.getData().moveNumber;
    boolean resign =
        resignation.shouldResign(choice.aiWinrate(), choice.aiScoreLead(), number, area);
    return new JSONObject()
        .put("point", StudyQuery.point(choice.move(), Board.boardWidth, Board.boardHeight))
        .put("resign", resign)
        .put(
            "pause",
            HumanThinkTime.millis(
                choice.topHumanProbability(),
                number,
                area,
                Math.random(),
                HumanThinkTime.Pace.NATURAL));
  }

  /** Says once the player's last move is rated whether it was a 恶手. */
  public static void judged(PhoneDesk.Answer answer) {
    PhoneCoach g = game;
    if (g.judgement == null) {
      answer.come("", null);
      return;
    }
    g.judgement.whenComplete(
        (feedback, failure) -> {
          boolean blunder =
              failure == null
                  && feedback.filter(f -> f.verdict() == MoveVerdict.BLUNDER).isPresent();
          if (g == game) g.blunder = blunder ? feedback.get() : null;
          answer.come(blunder ? "blunder" : "", null);
        });
  }

  /** The AI waits with its reply until the player has decided about the 恶手. */
  public static void hold() {
    game.thinking = false;
    game.assist.decideAbout(game.blunder);
  }

  /** The player keeps the 恶手. */
  public static void goOn() {
    game.assist.clearTurn();
    game.blunder = null;
  }

  /** The player took moves back; the game stands at {@code node} again. */
  public static void takenBack(JsNode node) {
    PhoneCoach g = game;
    g.live = BoardHistoryNode.of(node);
    g.takeBacks++;
    g.left = false;
    g.thinking = false;
    g.counting = false;
    g.result = null;
    g.blunder = null;
    g.judgement = null;
    g.assist.clearTurn();
    if (g.reviewer != null) g.reviewer.takenBack(g.live);
  }

  public static void hint() {
    PhoneCoach g = game;
    if (!g.canHint()) return;
    if (g.reviewer.failed(g.live)) g.reviewer.playerToMove(g.live);
    g.assist.hint(g.reviewer.currentReview(g.live));
  }

  public static void closeHint() {
    game.assist.closeHint();
  }

  public static void showBest() {
    game.assist.showBest();
  }

  /** Both passed: the board in {@code node} is counted. */
  public static void count(JsNode node) {
    game.live = BoardHistoryNode.of(node);
    game.thinking = false;
    game.counting = true;
  }

  /**
   * @param winner 1 for Black, 2 for White, 0 for a draw, -1 when the game was not counted
   * @param margin points, or -1 for a resignation
   */
  public static void over(int winner, double margin) {
    PhoneCoach g = game;
    g.thinking = false;
    g.counting = false;
    g.assist.clearTurn();
    g.result =
        winner < 0
            ? GameResult.uncounted()
            : winner == 0
                ? new GameResult(null, 0.0, false)
                : margin < 0
                    ? GameResult.resignation(winner == 1)
                    : new GameResult(winner == 1, margin, false);
  }

  /** The player has read how the game ended. */
  public static void leave() {
    game.left = true;
  }

  /**
   * The game for {@link GhostHome}, until its end was seen; null when it is not against a ghost.
   */
  GhostHome.Game ghostGame() {
    if (left && result != null) return null;
    if (!(opponent() instanceof GhostStyle ghost)) return null;
    boolean decided = result != null && result.isCounted() && !result.isDraw();
    return new GhostHome.Game(
        ghost.ghost(), humanBlack, decided ? result.blackWins() == humanBlack : null);
  }

  /** What the page keeps with the game, so that it can go on after the app was closed. */
  public static String keep() {
    PhoneCoach g = game;
    JSONObject kept =
        new JSONObject().put("hints", g.assist.hintsUsed()).put("takeBacks", g.takeBacks);
    if (g.reviewer != null) kept.put("moves", CoachRecord.write(g.reviewer.feedback()));
    return kept.toString();
  }

  /** Draws the hint's marks over the page's board. */
  public static void paint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    if (game != null) PhoneBoard.paint(game.assist.marks(), context, left, top, square);
  }

  /** Everything the page shows of the game. */
  public static String state() {
    PhoneCoach g = game;
    return CoachRecord.state(CoachPanelState.of(g, PhoneCoach::text))
        .put("hint", g.canHint())
        .put("awaiting", g.isAwaitingDecision())
        .put("rated", g.reviewer != null)
        .toString();
  }

  // The engine

  private PhoneOpponent.Engine asker(HumanSlPlaySettings play, OpponentStyle style) {
    return new PhoneOpponent.Engine() {
      @Override
      public CompletableFuture<JSONObject> search(BoardHistoryNode position) {
        return ask(
            desk.query(position).visits(play.maxVisits()).human(play.profile()),
            new JSONObject()
                .put("do", "turn")
                .put("level", level.name())
                .putOpt(
                    "strength", style instanceof OwnStrength own ? own.strength().json() : null)
                .put("handicap", handicap));
      }

      @Override
      public CompletableFuture<JSONObject> ahead(BoardHistoryNode position, String move) {
        if (!desk.isFar()) return null;
        return ask(
            desk.query(position).play(move).visits(AHEAD_VISITS).human(play.profile()),
            review(PhoneReviewer.TURN_SECONDS).put("ahead", true));
      }
    };
  }

  private static JSONObject review(double seconds) {
    return new JSONObject().put("do", "review").put("seconds", seconds);
  }

  private CompletableFuture<PositionReview> review(
      BoardHistoryNode position, int visits, double seconds) {
    return ask(desk.query(position).visits(visits).human(level.play().profile()), review(seconds))
        .thenApply(answer -> PhoneOpponent.review(answer, position));
  }

  private CompletableFuture<JSONObject> ask(StudyQuery query, JSONObject coach) {
    CompletableFuture<JSONObject> answer = new CompletableFuture<>();
    desk.ask(query.json().put("coach", coach), job, answer);
    return answer;
  }

  private boolean inGame(BoardHistoryNode node) {
    return GameTreePosition.movesSince(node, live) >= 0;
  }

  private void reviewChanged() {
    if (game != this) return;
    assist.reviewArrived(reviewer.currentReview(live));
    if (reviewer.failed(live) && assist.hintStep() == CoachAssist.Hint.WAITING) {
      assist.closeHint(); // pressing it again asks again
      Utils.showMsg(text("HumanSlGame.aiMoveFailed", "The AI did not respond."));
    }
    page.changed();
  }

  // The game as the coach's panel reads it

  private static String text(String key, String fallback) {
    String found = StudyTexts.get(key);
    return found.equals(key) ? fallback : found;
  }

  private static String pointName(BoardData move) {
    return move.lastMove
        .map(point -> Board.convertCoordinatesToName(point[0], point[1]))
        .orElse("pass");
  }

  @Override
  public OpponentStyle opponent() {
    return style.getNow(OpponentStyles.NATURAL);
  }

  @Override
  public String opponentLabel() {
    return CoachLevelText.fox(PhoneCoach::text, level);
  }

  @Override
  public boolean humanPlaysBlack() {
    return humanBlack;
  }

  @Override
  public TrainingMode mode() {
    return mode;
  }

  @Override
  public JudgedMoves judgedMoves() {
    return reviewer;
  }

  @Override
  public CoachAssist assist() {
    return assist;
  }

  @Override
  public boolean isHumanTurn() {
    return live.getData().blackToPlay == humanBlack;
  }

  @Override
  public boolean isAiThinking() {
    return thinking;
  }

  @Override
  public boolean isAwaitingDecision() {
    return assist.decision().isPresent();
  }

  @Override
  public boolean hasAiFailure() {
    return failed;
  }

  @Override
  public boolean isCounting() {
    return counting;
  }

  @Override
  public boolean isGameOver() {
    return result != null;
  }

  @Override
  public boolean isStopRequested() {
    return false;
  }

  @Override
  public boolean isExitRecoveryPending() {
    return false;
  }

  private boolean canHint() {
    return reviewer != null
        && result == null
        && !counting
        && !isAwaitingDecision()
        && isHumanTurn();
  }

  @Override
  public int[] captures() {
    BoardData data = live.getData();
    return humanBlack
        ? new int[] {data.blackCaptures, data.whiteCaptures}
        : new int[] {data.whiteCaptures, data.blackCaptures};
  }

  /** The page shows no clocks. */
  @Override
  public long humanElapsedMillis() {
    return 0;
  }

  @Override
  public long aiElapsedMillis() {
    return 0;
  }

  @Override
  public double gameKomi() {
    return komi;
  }

  @Override
  public double[] humanWinrates() {
    return reviewer == null ? new double[0] : reviewer.winChances();
  }

  private BoardData lastHumanMove() {
    Stone human = humanBlack ? Stone.BLACK : Stone.WHITE;
    for (BoardHistoryNode node = live;
        node != null && node != start;
        node = node.previous().orElse(null)) {
      if (node.getData().lastMoveColor == human) return node.getData();
    }
    return null;
  }

  @Override
  public String lastHumanMoveText() {
    BoardData move = lastHumanMove();
    if (move == null) return null;
    String point = pointName(move);
    return MessageFormat.format(
        text("CoachPanel.moveAt", "Move {0}: {1}"),
        move.moveNumber,
        point.equals("pass") ? text("HumanSlGame.btn.pass", "Pass") : point);
  }

  @Override
  public int lastHumanMoveNumber() {
    BoardData move = lastHumanMove();
    return move == null ? 0 : move.moveNumber;
  }

  @Override
  public int movesPlayed() {
    return GameTreePosition.movesSince(start, live);
  }

  @Override
  public int takeBackCount() {
    return takeBacks;
  }

  @Override
  public GameResult result() {
    return result;
  }

  /** The page says it in its own words. */
  @Override
  public String resultText() {
    return "";
  }
}
