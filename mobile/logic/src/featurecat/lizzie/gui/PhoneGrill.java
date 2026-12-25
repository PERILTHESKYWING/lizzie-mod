package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.training.GrillCheck;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillPicker;
import featurecat.lizzie.training.GrillPuzzle;
import featurecat.lizzie.training.GrillSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

/** Grill Me for the phone: the desktop's own round, with the page as its board and its panel. */
public final class PhoneGrill {
  private static GrillMeController round;
  private static PhoneBoard board;

  private PhoneGrill() {}

  /** Opens Grill Me on the game the page shows; its blunders wait to be picked from. */
  public static void open(PhoneBoard.Page page, int size) {
    PhoneBoard.size(size);
    board = new PhoneBoard(page);
    round = new GrillMeController(board);
    round.open();
  }

  /** What the page can ask of the round, by the name of the button. */
  public static void act(String what) {
    switch (what) {
      case "black" -> round.start(GrillPicker.Side.BLACK);
      case "white" -> round.start(GrillPicker.Side.WHITE);
      case "both" -> round.start(GrillPicker.Side.BOTH);
      case "tick" -> round.tick();
      case "hint" -> round.hint();
      case "reveal" -> round.reveal();
      case "skip" -> round.skip();
      case "next" -> round.next();
      case "retry" -> round.retry();
      case "missed" -> round.retryMissed();
      case "again" -> round.checkAgain();
      case "back" -> round.backToPuzzle();
      case "reply" -> round.reply();
      case "follow" -> round.followUp();
      case "finish" -> round.finish();
      case "close" -> round.close();
      default -> throw new IllegalArgumentException(what);
    }
  }

  public static void hints(boolean shown) {
    round.setHints(shown);
  }

  /** Draws the round's marks over the page's board, see {@link PhoneBoard#paintMarks}. */
  public static void paint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    board.paintMarks(context, left, top, square);
  }

  /** Starts on these mistakes, as [{number, black, move, winrate, points}]. */
  public static boolean start(String mistakes) {
    JSONArray moves = new JSONArray(mistakes);
    List<GrillPuzzle> puzzles = new ArrayList<>();
    for (int i = 0; i < moves.length(); i++) {
      JSONObject move = moves.getJSONObject(i);
      puzzles.add(
          new GrillPuzzle(
              move.getInt("number"),
              move.getBoolean("black"),
              move.getString("move"),
              move.getDouble("winrate"),
              move.getDouble("points")));
    }
    return round.start(puzzles);
  }

  /** How deep the answers are checked, see {@link GrillCheck#pace}. */
  public static void pace(int least, int low, int high) {
    GrillCheck.pace(least, low, high);
  }

  /** A tap on the board; true when it was an answer or the round does not want it played. */
  public static boolean tap(int point) {
    return round.boardClicked(point % Board.boardWidth, point / Board.boardWidth);
  }

  /** Everything the page shows of the round. */
  public static String state() {
    GrillSession session = round.session();
    JSONObject state =
        new JSONObject().put("phase", name(round.phase())).put("owns", round.ownsBoard());
    if (round.phase() == GrillMeController.Phase.SETUP) {
      List<GrillPuzzle> blunders = round.blunders();
      return state
          .put("black", GrillPicker.count(blunders, GrillPicker.Side.BLACK))
          .put("white", GrillPicker.count(blunders, GrillPicker.Side.WHITE))
          .put("both", GrillPicker.count(blunders, GrillPicker.Side.BOTH))
          .toString();
    }
    if (session == null) return state.toString();
    JSONArray entries = new JSONArray();
    for (GrillSession.Entry entry : session.entries()) {
      entries.put(
          new JSONObject()
              .put("number", entry.puzzle().moveNumber())
              .put("black", entry.puzzle().black())
              .put("outcome", name(entry.outcome())));
    }
    state
        .put("entries", entries)
        .put("index", session.index())
        .put("score", session.score())
        .put("streak", session.streak())
        .put("bestStreak", session.bestStreak())
        .put("solved", session.solvedFirstTry())
        .put("stars", session.stars())
        .put("missed", session.notSolvedFirstTry().size());
    if (!round.ownsBoard()) return state.toString();
    GrillPuzzle puzzle = round.puzzle();
    boolean byPoints = round.decided() && puzzle.hasScore();
    state
        .put("puzzle", puzzle(puzzle))
        .put("inPoints", byPoints)
        .put("hinted", session.current().hinted())
        .put("revealed", round.revealed())
        .put("away", round.away())
        .put("bestKnown", round.bestKnown())
        .put("followKnown", round.followUpKnown())
        .put("following", round.followingUp())
        .put("visits", round.visits())
        .put("target", round.target())
        .put("checked", GrillCheck.progress(round.visits(), Math.max(1, round.target())))
        .put("fightMove", round.fightMove())
        .put("fightGoesOn", round.fightGoesOn())
        .put("fightWon", round.fightWon())
        .putOpt("reply", round.replyMove())
        .putOpt("best", round.bestMove());
    if (round.grade() != null) state.put("grade", json(round.grade()));
    GrillSession.Award award = round.award();
    if (award != null) {
      state.put(
          "award",
          new JSONObject()
              .put("total", award.total())
              .put("bonus", award.streakBonus())
              .put("first", award.firstTry()));
    }
    return state.toString();
  }

  private static JSONObject puzzle(GrillPuzzle puzzle) {
    return new JSONObject()
        .put("number", puzzle.moveNumber())
        .put("black", puzzle.black())
        .put("move", puzzle.gameMove())
        .put("winrate", puzzle.gameWinrateLoss())
        .putOpt("points", puzzle.hasScore() ? puzzle.gameScoreLoss() : null);
  }

  static JSONObject json(GrillGrade grade) {
    return new JSONObject()
        .put("move", grade.move())
        .put("verdict", name(grade.verdict()))
        .put("solved", grade.verdict().solved())
        .put("winrate", grade.winrateLoss())
        .putOpt("points", grade.hasScore() ? grade.scoreLoss() : null)
        .putOpt("best", grade.bestMove())
        .put("playedBest", grade.playedBest())
        .put("gameMove", grade.gameMove())
        .put("byPoints", grade.byPoints());
  }

  private static String name(Enum<?> value) {
    return value.name().toLowerCase(Locale.ROOT);
  }
}
