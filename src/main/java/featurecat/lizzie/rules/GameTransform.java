package featurecat.lizzie.rules;

import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.analysis.MoveData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The whole game turned, mirrored or with the colours exchanged: every node, with its set-up
 * stones, comments, marks and variations. A turned or mirrored position is worth the same, so its
 * analysis turns with it; with the colours exchanged the komi goes to the other player, so there
 * the analysis is dropped.
 */
final class GameTransform {
  static final int TURN_RIGHT = 1;
  static final int TURN_LEFT = 2;
  static final int MIRROR_LEFT_RIGHT = 3;
  static final int MIRROR_TOP_BOTTOM = 4;
  static final int EXCHANGE_COLORS = 6;

  private static final List<String> POINT_PROPERTIES =
      List.of("LB", "CR", "SQ", "MA", "TR", "AB", "AW", "AE");

  private final int type;
  private final boolean recolor;

  private GameTransform(int type) {
    this.type = type;
    this.recolor = type == EXCHANGE_COLORS;
  }

  /**
   * A changed copy of the game's nodes, at the same position. The players, komi and rules go with
   * it; when the colours are exchanged the players keep their own moves.
   */
  static BoardHistoryList of(BoardHistoryList game, int type) {
    GameTransform transform = new GameTransform(type);
    BoardHistoryNode root = transform.node(game.getStart());
    BoardHistoryNode current = root;
    Deque<BoardHistoryNode[]> pairs = new ArrayDeque<>();
    pairs.push(new BoardHistoryNode[] {game.getStart(), root});
    while (!pairs.isEmpty()) {
      BoardHistoryNode[] pair = pairs.pop();
      if (pair[0] == game.getCurrentHistoryNode()) current = pair[1];
      for (BoardHistoryNode child : pair[0].getVariations()) {
        BoardHistoryNode changed = transform.node(child);
        changed.reparentAsLastVariationOf(pair[1]);
        pairs.push(new BoardHistoryNode[] {child, changed});
      }
    }
    BoardHistoryList changed = new BoardHistoryList(root.getData());
    changed.setHead(current);
    changed.setGameInfo(game.getGameInfo());
    changed.adoptSessionRulesFrom(game);
    if (transform.recolor) exchangePlayers(game.getGameInfo());
    return changed;
  }

  /** The set-up stones kept beside the game, changed the same way. */
  static ArrayList<Movelist> stones(List<Movelist> stones, int type) {
    GameTransform transform = new GameTransform(type);
    ArrayList<Movelist> changed = new ArrayList<>();
    for (Movelist stone : stones) {
      Movelist copy = new Movelist();
      int[] point = stone.ispass ? new int[2] : transform.point(stone.x, stone.y);
      copy.x = point[0];
      copy.y = point[1];
      copy.ispass = stone.ispass;
      copy.isblack = stone.isblack != transform.recolor;
      copy.movenum = stone.movenum;
      changed.add(copy);
    }
    return changed;
  }

  /** The players keep their own moves when these change colour. */
  static void exchangePlayers(GameInfo info) {
    String black = info.getPlayerBlack();
    info.setPlayerBlack(info.getPlayerWhite());
    info.setPlayerWhite(black);
    info.setHandicap(0);
    String result = info.getResult();
    if (result != null && result.startsWith("B+")) info.setResult("W" + result.substring(1));
    else if (result != null && result.startsWith("W+")) info.setResult("B" + result.substring(1));
  }

  private BoardHistoryNode node(BoardHistoryNode source) {
    BoardData data = source.getData().clone();
    if (data.lastMove.isPresent()) data.lastMove = Optional.of(point(data.lastMove.get()));
    data.lastMoveColor = color(data.lastMoveColor);
    turnStones(data);
    data.setProperties(properties(data.getProperties()));
    if (recolor) {
      data.blackToPlay = !data.blackToPlay;
      int captures = data.blackCaptures;
      data.blackCaptures = data.whiteCaptures;
      data.whiteCaptures = captures;
      data.clearAnalysisPayloadState();
    } else {
      turnAnalysis(data);
    }
    BoardHistoryNode changed = new BoardHistoryNode(data);
    changed.analyzed = source.analyzed && !recolor;
    changed.diffAnalyzed = source.diffAnalyzed && !recolor;
    changed.isBest = source.isBest && !recolor;
    if (source.hasRemovedStone()) changed.setRemovedStone();
    if (source.extraStones != null) {
      for (ExtraStones stone : source.extraStones) {
        int[] point = point(stone.x, stone.y);
        changed.addExtraStones(point[0], point[1], stone.isBlack != recolor);
      }
    }
    return changed;
  }

  private void turnStones(BoardData data) {
    Stone[] stones = new Stone[data.stones.length];
    Arrays.fill(stones, Stone.EMPTY);
    int[] numbers = data.moveNumberList == null ? null : new int[data.moveNumberList.length];
    Zobrist zobrist = new Zobrist();
    for (int index = 0; index < stones.length; index++) {
      int[] from = Board.getCoord(index);
      int[] to = point(from);
      int target = Board.getIndex(to[0], to[1]);
      stones[target] = color(data.stones[index]);
      if (numbers != null) numbers[target] = data.moveNumberList[index];
      if (!stones[target].isEmpty()) zobrist.toggleStone(to[0], to[1], stones[target]);
    }
    data.stones = stones;
    data.moveNumberList = numbers;
    data.zobrist = zobrist;
  }

  private void turnAnalysis(BoardData data) {
    data.bestMoves = moves(data.bestMoves);
    data.bestMovesOutOfRange = moves(data.bestMovesOutOfRange);
    data.bestMoves2 = moves(data.bestMoves2);
    data.bestMoves2OutOfRange = moves(data.bestMoves2OutOfRange);
    data.estimateArray = ownership(data.estimateArray);
    data.estimateArray2 = ownership(data.estimateArray2);
  }

  private List<MoveData> moves(List<MoveData> moves) {
    if (moves == null) return null;
    List<MoveData> changed = new ArrayList<>(moves.size());
    for (MoveData move : moves) {
      MoveData copy = move.shallowCopy();
      copy.coordinate = name(move.coordinate);
      if (move.variation != null) {
        copy.variation = new ArrayList<>(move.variation.size());
        for (String step : move.variation) copy.variation.add(name(step));
      }
      copy.movesEstimateArray = ownership(move.movesEstimateArray);
      changed.add(copy);
    }
    return changed;
  }

  private String name(String coordinate) {
    int[] point = Board.asCoordinates(coordinate).orElse(null);
    if (!Board.isValid(point)) return coordinate;
    int[] to = point(point);
    return Board.convertCoordinatesToName(to[0], to[1]);
  }

  /** KataGo lists the points row by row. */
  private List<Double> ownership(List<Double> values) {
    if (values == null || values.size() != Board.boardWidth * Board.boardHeight) return values;
    Double[] changed = new Double[values.size()];
    for (int index = 0; index < changed.length; index++) {
      int[] to = point(index % Board.boardWidth, index / Board.boardWidth);
      changed[to[1] * Board.boardWidth + to[0]] = values.get(index);
    }
    return BoardData.compactEstimateArray(Arrays.asList(changed));
  }

  private Map<String, String> properties(Map<String, String> properties) {
    Map<String, String> changed = new java.util.LinkedHashMap<>();
    for (Map.Entry<String, String> property : properties.entrySet()) {
      String key = property.getKey();
      String value = property.getValue();
      if (POINT_PROPERTIES.contains(key) && value != null) value = points(value);
      if (recolor) {
        if ("HA".equals(key)) continue;
        if ("AB".equals(key)) key = "AW";
        else if ("AW".equals(key)) key = "AB";
        else if ("PL".equals(key)) value = "B".equalsIgnoreCase(value) ? "W" : "B";
      }
      changed.put(key, value);
    }
    return changed;
  }

  /** "cg,dd" or, for labels, "cg:A,dd:B". */
  private String points(String value) {
    StringBuilder changed = new StringBuilder();
    for (String entry : value.split(",", -1)) {
      if (changed.length() > 0) changed.append(',');
      int label = entry.indexOf(':');
      String place = (label < 0 ? entry : entry.substring(0, label)).trim();
      int[] point = place.length() < 2 ? null : SGFParser.convertSgfPosToCoord(place);
      if (Board.isValid(point)) {
        changed.append(SGFParser.asCoord(point(point)));
        if (label >= 0) changed.append(entry.substring(label));
      } else {
        changed.append(entry);
      }
    }
    return changed.toString();
  }

  private Stone color(Stone stone) {
    return recolor ? stone.opposite() : stone;
  }

  private int[] point(int[] point) {
    return point(point[0], point[1]);
  }

  private int[] point(int x, int y) {
    int right = Board.boardWidth - 1;
    int bottom = Board.boardHeight - 1;
    switch (type) {
      case TURN_RIGHT:
        return new int[] {right - y, x};
      case TURN_LEFT:
        return new int[] {y, bottom - x};
      case MIRROR_LEFT_RIGHT:
        return new int[] {right - x, y};
      case MIRROR_TOP_BOTTOM:
        return new int[] {x, bottom - y};
      default:
        return new int[] {x, y};
    }
  }
}
