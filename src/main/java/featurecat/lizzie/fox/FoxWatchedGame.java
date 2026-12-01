package featurecat.lizzie.fox;

import java.util.ArrayList;
import java.util.List;

/**
 * A Fox game rebuilt from its operations (start, stones, passes, undos, result), as SGF for the
 * board. Coordinates are column and row from the top left, like SGF.
 */
public final class FoxWatchedGame {
  private int boardSize = 19;
  private int handicap;
  private int chessRule;
  private String black = "";
  private String blackRank = "";
  private String white = "";
  private String whiteRank = "";
  private String title = "";
  private final List<int[]> setup = new ArrayList<>();

  /** Moves as {x, y, color}; a pass has x = -1. */
  private final List<int[]> moves = new ArrayList<>();

  private int winner = -1;
  private boolean started;

  public void title(String title) {
    if (title != null && !title.isBlank()) this.title = title.trim();
  }

  public String title() {
    return title;
  }

  public String black() {
    return black;
  }

  public String white() {
    return white;
  }

  public String blackRank() {
    return blackRank;
  }

  public String whiteRank() {
    return whiteRank;
  }

  public int moveCount() {
    return moves.size();
  }

  public boolean started() {
    return started;
  }

  /** Whether the game has a result. */
  public boolean finished() {
    return winner >= 0;
  }

  /** 1 black, 2 white, 0 a draw, -1 still playing. */
  public int winner() {
    return winner;
  }

  /** Starts over from the operations the server sends when entering or resetting a room. */
  void reset(List<FoxWatchProtocol.Operation> ops) {
    setup.clear();
    moves.clear();
    winner = -1;
    started = false;
    for (FoxWatchProtocol.Operation op : ops) apply(op);
  }

  /** Applies one operation; returns true when the game changed. */
  boolean apply(FoxWatchProtocol.Operation op) {
    switch (op.type()) {
      case FoxWatchProtocol.OP_START -> {
        start(FoxWatchProtocol.start(op.data()));
        return true;
      }
      case FoxWatchProtocol.OP_STONE -> {
        FoxWatchProtocol.Stone s = FoxWatchProtocol.stone(op.data());
        if (s.x() < 0 || s.y() < 0 || s.x() >= boardSize || s.y() >= boardSize) return false;
        moves.add(new int[] {s.x(), s.y(), s.color() == 2 ? 2 : 1});
        return true;
      }
      case FoxWatchProtocol.OP_PASS -> {
        moves.add(new int[] {-1, -1, nextColor()});
        return true;
      }
      case FoxWatchProtocol.OP_UNDO -> {
        int steps = FoxWatchProtocol.undoSteps(op.data());
        for (int i = 0; i < steps && !moves.isEmpty(); i++) moves.remove(moves.size() - 1);
        return steps > 0;
      }
      case FoxWatchProtocol.OP_RESULT -> {
        winner = FoxWatchProtocol.winner(op.data());
        return true;
      }
      case FoxWatchProtocol.OP_SWAP_COLORS -> {
        String n = black, r = blackRank;
        black = white;
        blackRank = whiteRank;
        white = n;
        whiteRank = r;
        return true;
      }
      default -> {
        return false;
      }
    }
  }

  private void start(FoxWatchProtocol.Start s) {
    started = true;
    winner = -1; // a game started again in the same room (a continued match) is not over

    boardSize = s.boardSize();
    handicap = s.handicap();
    chessRule = s.chessRule();
    for (FoxWatchProtocol.Player p : s.players()) {
      if (p.color() == 2) {
        white = p.name();
        whiteRank = rank(p.grade());
      } else {
        black = p.name();
        blackRank = rank(p.grade());
      }
    }
    setup.clear();
    moves.clear();
    boolean allMoves =
        s.stones().stream().allMatch(t -> t.flag() == FoxWatchProtocol.STONE_FLAG_MOVE);
    for (FoxWatchProtocol.StartStone t : s.stones()) {
      int color = t.color() == 2 ? 2 : 1;
      if (t.flag() == FoxWatchProtocol.STONE_FLAG_PASS) moves.add(new int[] {-1, -1, color});
      else if (allMoves || t.flag() == FoxWatchProtocol.STONE_FLAG_MOVE)
        moves.add(new int[] {t.x(), t.y(), color});
      else setup.add(new int[] {t.x(), t.y(), color});
    }
    if (setup.stream().noneMatch(p -> p[2] == 1)) {
      for (int[] p : handicapPoints(boardSize, handicap)) setup.add(new int[] {p[0], p[1], 1});
    }
  }

  /**
   * The fixed handicap points Fox's share page places itself from the rule's handicap: the room's
   * start usually lists no handicap stones.
   */
  static List<int[]> handicapPoints(int size, int handicap) {
    List<int[]> points = new ArrayList<>();
    if (handicap < 2 || handicap > 9 || size < 9) return points;
    int lo = size >= 13 ? 3 : 2, hi = size - 1 - lo, mid = size / 2;
    points.add(new int[] {lo, hi});
    points.add(new int[] {hi, lo});
    if (handicap >= 3) points.add(new int[] {lo, lo});
    if (handicap >= 4) points.add(new int[] {hi, hi});
    if (handicap >= 6) {
      points.add(new int[] {lo, mid});
      points.add(new int[] {hi, mid});
    }
    if (handicap >= 8) {
      points.add(new int[] {mid, lo});
      points.add(new int[] {mid, hi});
    }
    if (handicap % 2 == 1 && handicap >= 5) points.add(new int[] {mid, mid});
    return points;
  }

  private int nextColor() {
    if (!moves.isEmpty()) return moves.get(moves.size() - 1)[2] == 1 ? 2 : 1;
    return handicap > 1 || !setup.isEmpty() ? 2 : 1;
  }

  /** Komi as Fox's own page shows it: none with handicap, 7.5 Chinese rules, else 6.5. */
  public double komi() {
    if (handicap > 0) return 0;
    return chessRule == 1 ? 7.5 : 6.5;
  }

  /** SGF rank for a Fox grade: 100 and up are professional dans. */
  static String rank(int grade) {
    if (grade >= 100) return (grade - 99) + "p";
    if (grade <= 0) return "";
    int r = grade - 17;
    return r > 0 ? r + "d" : (Math.abs(r) + 1) + "k";
  }

  /** The game so far as SGF. */
  public String toSgf() {
    StringBuilder sb = new StringBuilder("(;GM[1]FF[4]CA[UTF-8]AP[LizzieYzy:Fox live]");
    sb.append("SZ[").append(boardSize).append(']');
    sb.append("KM[").append(komi()).append(']');
    if (handicap > 1) sb.append("HA[").append(handicap).append(']');
    sb.append("RU[").append(chessRule == 1 ? "Chinese" : "Japanese").append(']');
    property(sb, "GN", title);
    property(sb, "PB", black);
    property(sb, "BR", blackRank);
    property(sb, "PW", white);
    property(sb, "WR", whiteRank);
    if (winner == 1) sb.append("RE[B+]");
    else if (winner == 2) sb.append("RE[W+]");
    else if (winner == 0) sb.append("RE[0]");
    for (int color = 1; color <= 2; color++) {
      boolean any = false;
      for (int[] s : setup) {
        if (s[2] != color) continue;
        if (!any) sb.append(color == 1 ? "AB" : "AW");
        any = true;
        sb.append('[').append(point(s[0], s[1])).append(']');
      }
    }
    for (int[] m : moves) {
      sb.append(';').append(m[2] == 1 ? 'B' : 'W').append('[');
      if (m[0] >= 0) sb.append(point(m[0], m[1]));
      sb.append(']');
    }
    return sb.append(')').toString();
  }

  private static String point(int x, int y) {
    return "" + (char) ('a' + x) + (char) ('a' + y);
  }

  private static void property(StringBuilder sb, String key, String value) {
    if (value == null || value.isEmpty()) return;
    sb.append(key).append('[').append(value.replace("\\", "\\\\").replace("]", "\\]")).append(']');
  }
}
