package featurecat.lizzie.rating;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.analysis.PlayerStrengthEstimator;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Rates one game with the app's strength model, the one the strength dialog uses by default ({@code
 * xgboost20tun}, distilled from 涨棋网's per-game grades of how strongly each side played). The model
 * learnt from games analysed move by move up to move {@link #MAX_MOVES}, so the game is analysed
 * the same way: every position of its first moves searched on its own.
 */
public final class GameRater {
  /** Moves of a game the model judges (it was fitted on the first 210 moves of each game). */
  public static final int MAX_MOVES = 210;

  /** Shorter games say too little about either player. */
  public static final int MIN_MOVES = 50;

  public static final PlayerStrengthEstimator.StrengthModel MODEL =
      PlayerStrengthEstimator.StrengthModel.XGBOOST20TUN;

  /** Why a game cannot be rated. */
  public enum Unrated {
    NO_RECORD,
    UNREADABLE,
    NOT_19,
    HANDICAP,
    SHORT,
    REJECTED
  }

  private GameRater() {}

  /** Why the model cannot judge this game, or null when it can. */
  public static Unrated unrated(KifuGame game) {
    if (game.size() != 19) return Unrated.NOT_19;
    if (game.setup()) return Unrated.HANDICAP;
    if (game.totalMoves() < MIN_MOVES) return Unrated.SHORT;
    return null;
  }

  /** The last turn the query asks about: the position after the last judged move. */
  public static int lastTurn(KifuGame game) {
    return Math.min(game.totalMoves(), MAX_MOVES);
  }

  /** The analysis query for every position of the game's judged moves. */
  public static JSONObject query(KifuGame game, int visits) {
    int last = lastTurn(game);
    JSONArray moves = new JSONArray();
    for (int i = 0; i < last; i++) moves.put(new JSONArray(game.moves().get(i)));
    JSONArray turns = new JSONArray();
    for (int t = 0; t <= last; t++) turns.put(t);
    return new JSONObject()
        .put("moves", moves)
        .put("rules", game.rules())
        .put("komi", game.komi())
        .put("boardXSize", game.size())
        .put("boardYSize", game.size())
        .put("analyzeTurns", turns)
        .put("maxVisits", visits)
        .put("includeOwnership", false)
        .put("includePolicy", false)
        .put("overrideSettings", new JSONObject().put("reportAnalysisWinratesAs", "SIDETOMOVE"));
  }

  /**
   * Rates the game from the engine's answers.
   *
   * @param turns each turn's answer, indexed by turn number (null where none came)
   */
  public static GameRating rate(
      KifuGame game, JSONObject[] turns, String digest, int visits, String network) {
    // The estimator names a played point by the board size the main window shows at the moment;
    // build and judge at one board size, again if the window changed size meanwhile.
    PlayerStrengthEstimator.Report report;
    int height;
    do {
      height = Board.boardHeight;
      report = PlayerStrengthEstimator.estimate(mainLine(game, turns, height), MODEL);
    } while (height != Board.boardHeight);
    return new GameRating(
        digest,
        lastTurn(game),
        game.totalMoves(),
        visits,
        network,
        side(report.black),
        side(report.white),
        story(game, turns, report));
  }

  /** The game move by move: the root's win rates and the estimator's own loss for each move. */
  private static GameStory story(
      KifuGame game, JSONObject[] turns, PlayerStrengthEstimator.Report report) {
    int last = lastTurn(game);
    double[] winrates = new double[last + 1];
    double[] losses = new double[last];
    Arrays.fill(winrates, Double.NaN);
    Arrays.fill(losses, Double.NaN);
    for (int t = 0; t <= last && t < turns.length; t++) {
      JSONObject root = turns[t] == null ? null : turns[t].optJSONObject("rootInfo");
      if (root == null || !root.has("winrate")) continue;
      double mover = root.getDouble("winrate");
      winrates[t] = blackToMove(game, t) ? mover : 1 - mover;
    }
    for (PlayerStrengthEstimator.SideReport side : List.of(report.black, report.white)) {
      for (PlayerStrengthEstimator.Sample s : side.samples) {
        if (s.moveNumber >= 1 && s.moveNumber <= last) {
          losses[s.moveNumber - 1] = s.scoreEquivalentLoss;
        }
      }
    }
    return GameStory.of(winrates, losses);
  }

  private static boolean blackToMove(KifuGame game, int turn) {
    List<String[]> moves = game.moves();
    if (turn < moves.size()) return "B".equals(moves.get(turn)[0]);
    return moves.isEmpty() || "W".equals(moves.get(moves.size() - 1)[0]);
  }

  private static GameRating.Side side(PlayerStrengthEstimator.SideReport r) {
    return new GameRating.Side(
        r.sampleCount > 0 ? r.rankValue : Double.NaN,
        r.sampleCount,
        r.firstChoiceRate,
        r.matchRate,
        r.weightedScoreLoss,
        r.mistakeRate);
  }

  /** The judged moves as history nodes carrying the engine's answers, as analysis leaves them. */
  static BoardHistoryNode mainLine(KifuGame game, JSONObject[] turns, int boardHeight) {
    int area = game.size() * game.size();
    Stone[] empty = new Stone[area];
    Arrays.fill(empty, Stone.EMPTY);
    List<String[]> moves = game.moves();
    BoardData rootData = BoardData.empty(game.size(), game.size());
    rootData.blackToPlay = moves.isEmpty() || "B".equals(moves.get(0)[0]);
    seed(rootData, turns.length > 0 ? turns[0] : null);
    BoardHistoryNode root = new BoardHistoryNode(rootData);
    BoardHistoryNode node = root;
    for (int i = 0; i < lastTurn(game); i++) {
      Stone color = "B".equals(moves.get(i)[0]) ? Stone.BLACK : Stone.WHITE;
      boolean blackNext = color == Stone.WHITE;
      String point = moves.get(i)[1];
      BoardData data =
          "pass".equals(point)
              ? BoardData.pass(
                  empty, color, blackNext, new Zobrist(), i + 1, new int[area], 0, 0, 50, 0)
              : BoardData.move(
                  empty,
                  coordinates(point, boardHeight),
                  color,
                  blackNext,
                  new Zobrist(),
                  i + 1,
                  new int[area],
                  0,
                  0,
                  50,
                  0);
      seed(data, i + 1 < turns.length ? turns[i + 1] : null);
      node = node.add(new BoardHistoryNode(data));
    }
    return root;
  }

  /** A GTP point as the board coordinates the estimator turns back into the same name. */
  static int[] coordinates(String point, int boardHeight) {
    int x = KifuGame.COLUMNS.indexOf(Character.toUpperCase(point.charAt(0)));
    int row = Integer.parseInt(point.substring(1));
    return new int[] {x, boardHeight - row};
  }

  /** Puts a turn's answer on a node the way the analysis engine does. */
  static void seed(BoardData data, JSONObject turn) {
    JSONArray infos = turn == null ? null : turn.optJSONArray("moveInfos");
    if (infos == null || infos.isEmpty()) return;
    List<MoveData> moves = new ArrayList<>();
    for (int i = 0; i < infos.length(); i++) {
      JSONObject info = infos.getJSONObject(i);
      MoveData m = new MoveData();
      m.isKataData = true;
      m.order = info.optInt("order", i);
      m.coordinate = info.getString("move");
      m.playouts = info.optInt("visits");
      m.winrate = info.getDouble("winrate") * 100;
      m.lcb = info.optDouble("lcb", info.getDouble("winrate")) * 100;
      m.policy = info.optDouble("prior", 0) * 100;
      m.scoreMean = info.getDouble("scoreLead");
      m.scoreStdev = info.optDouble("scoreStdev", 0);
      moves.add(m);
    }
    moves.sort(Comparator.comparingInt(m -> m.order));
    MoveData top = moves.get(0);
    data.bestMoves = moves;
    data.winrate = top.winrate;
    data.scoreMean = top.scoreMean;
    data.scoreStdev = top.scoreStdev;
    data.isKataData = true;
    data.engineName = "KataGo";
    JSONObject root = turn.optJSONObject("rootInfo");
    int visits = root == null ? 0 : root.optInt("visits");
    data.setPlayouts(visits > 0 ? visits : Math.max(1, MoveData.getPlayouts(moves)));
  }
}
