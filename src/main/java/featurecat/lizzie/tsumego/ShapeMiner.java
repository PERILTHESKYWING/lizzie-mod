package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Big shut-in shapes to search for problems: the wall of a sample problem with its inside cleared,
 * then KataGo's policy (sampled, with the side to move sometimes playing elsewhere) fills the
 * inside again. Every position on the way where the raw network thinks who moves first decides the
 * defender's fate is kept: one game crosses from "alive" to "dead" somewhere, and that crossing is
 * where problems live. Many games are played side by side so each step is one batch for the engine.
 *
 * <p>Boards are 19x19, row by row, with the corner at the top left.
 */
public final class ShapeMiner {
  static final int SIZE = 19;

  /** Moves are drawn from the policy raised to 1 / TEMPERATURE. */
  static final double TEMPERATURE = 0.8;

  /** Chance that a lining stone of the sample is left out of a game (new outlines). */
  static final double LINING_DROP = 0.25;

  /** Weight of a move that touches no stone (not even diagonally). */
  static final double LOOSE = 0.1;

  /** Weight of a move away from where the sample's inside stones stood. */
  static final double OFF_TEMPLATE = 0.3;

  /** Chance per move that the side to move plays elsewhere (the other side moves twice). */
  static final double TENUKI = 0.2;

  /** Moves per game at most. */
  static final int MAX_MOVES = 40;

  /** Raw ownership of the defender's stones beyond which a side counts as winning. */
  static final double RAW_MARGIN = 0.2;

  /** A starting wall: the attacker's outside stones and the area the new inside may use. */
  public static final class Start {
    final byte[] stones;
    final byte attacker;
    final boolean[] region;
    final int defenderStones;
    final int insideAttackerStones;

    /** Where the sample's own inside stones stood, and next to them: where new stones are drawn. */
    final boolean[] template;

    /** The sample's defender stones kept against the wall: the outline of the group. */
    final boolean[] lining;

    /** Empty points of the region in the sample: how full a problem of this wall is. */
    final int sampleEmpty;

    Start(
        byte[] stones,
        byte attacker,
        boolean[] region,
        int defenderStones,
        int insideAttackerStones,
        boolean[] template,
        boolean[] lining,
        byte[] sample) {
      this.stones = stones;
      this.attacker = attacker;
      this.region = region;
      this.defenderStones = defenderStones;
      this.insideAttackerStones = insideAttackerStones;
      this.template = template;
      this.lining = lining;
      int empty = 0;
      for (int p = 0; p < region.length; p++) {
        if (region[p] && sample[p] == TsumegoPosition.EMPTY) {
          empty++;
        }
      }
      this.sampleEmpty = empty;
    }
  }

  /** A position the raw network thinks is unsettled. */
  public static final class Position {
    public final byte[] stones;
    public final byte attacker;

    /**
     * The sample problem this position was made from by small changes ({@link ShapeRemix}), null
     * when it was played anew: a find whose answer also solves the origin is the sample's own.
     */
    final byte[] origin;

    /** The shape this one was changed from ({@link ShapeRemix}), null when it was played anew. */
    final ShapeRemix.Seed parent;

    Position(byte[] stones, byte attacker) {
      this(stones, attacker, null);
    }

    Position(byte[] stones, byte attacker, byte[] origin) {
      this(stones, attacker, origin, null);
    }

    Position(byte[] stones, byte attacker, byte[] origin, ShapeRemix.Seed parent) {
      this.stones = stones;
      this.attacker = attacker;
      this.origin = origin;
      this.parent = parent;
    }

    /** How far the hunt got with the shape this one was changed from ({@link SeedPool}). */
    int parentLevel() {
      return parent == null ? 0 : parent.level;
    }
  }

  private final KataGoJudge engine;
  private final Random random;

  public ShapeMiner(KataGoJudge engine, Random random) {
    this.engine = engine;
    this.random = random;
  }

  /**
   * Walls from sample problems. The defender is the colour shut in: its stones cannot reach the far
   * side of the quarter board (row or column {@link #FAR} or beyond) without crossing the other
   * colour's stones or a closed gap (an empty point next to two attacker stones, or next to one on
   * the first line, as books draw loose walls). The attacker's chains that touch the outside are
   * the wall and stay; the defender's stones and the attacker's chains inside are cleared. Samples
   * where neither or both colours are shut in, or whose room is below {@code minRoom}, are skipped.
   */
  public static List<Start> walls(List<byte[]> samples, int minRoom) {
    List<Start> out = new ArrayList<>();
    for (byte[] b : samples) {
      boolean[] blackRoom = shutIn(b, TsumegoPosition.BLACK);
      boolean[] whiteRoom = shutIn(b, TsumegoPosition.WHITE);
      if ((blackRoom == null) == (whiteRoom == null)) {
        continue;
      }
      byte defender = blackRoom != null ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
      boolean[] room = blackRoom != null ? blackRoom : whiteRoom;
      byte attacker = (byte) (3 - defender);
      boolean[] outside = outside(b, attacker, room);
      byte[] wall = b.clone();
      boolean[] region = room.clone();
      int inside = 0;
      int defenders = 0;
      boolean[] chainDone = new boolean[b.length];
      for (int p = 0; p < b.length; p++) {
        if (b[p] == defender) {
          wall[p] = TsumegoPosition.EMPTY;
          defenders++;
        } else if (b[p] == attacker && !chainDone[p]) {
          List<Integer> chain = chain(b, p, chainDone);
          boolean touchesOutside = false;
          for (int q : chain) {
            for (int n : neighbours(q)) {
              touchesOutside |= outside[n];
            }
          }
          if (!touchesOutside) {
            for (int q : chain) {
              wall[q] = TsumegoPosition.EMPTY;
              region[q] = true;
              inside++;
            }
          }
        }
      }
      int empty = 0;
      for (int p = 0; p < b.length; p++) {
        if (room[p] && b[p] == TsumegoPosition.EMPTY) {
          empty++;
        }
        // Gaps in the wall are part of the fight (cuts, pushes), so the new inside may use them.
        if (closedGap(b, p, attacker)) {
          for (int n : neighbours(p)) {
            region[p] |= room[n];
          }
        }
      }
      // The defender's stones against the wall stay: they draw the group's outline as real
      // problems have it (pressed against the wall, the eye space inside), and the fight is played
      // anew inside them.
      boolean[] lining = new boolean[b.length];
      for (int p = 0; p < b.length; p++) {
        if (b[p] == defender) {
          for (int n : neighbours(p)) {
            lining[p] |= wall[n] == attacker;
          }
        }
      }
      for (int p = 0; p < b.length; p++) {
        if (lining[p]) {
          wall[p] = defender;
        }
      }
      if (empty >= minRoom) {
        boolean[] template = new boolean[b.length];
        for (int p = 0; p < b.length; p++) {
          if (region[p] && b[p] != TsumegoPosition.EMPTY) {
            template[p] = true;
            for (int n : neighbours(p)) {
              template[n] |= region[n];
            }
          }
        }
        out.add(new Start(wall, attacker, region, defenders, inside, template, lining, b));
      }
    }
    return out;
  }

  /** Rows and columns from here on are beyond the problem lists' quarter board. */
  static final int FAR = 11;

  /**
   * The points {@code defender}'s stones reach without crossing attacker stones or closed gaps, or
   * null when they reach row or column {@link #FAR} (not shut in) or there are no stones.
   */
  static boolean[] shutIn(byte[] board, byte defender) {
    byte attacker = (byte) (3 - defender);
    boolean[] seen = new boolean[board.length];
    int[] stack = new int[board.length];
    int top = 0;
    for (int p = 0; p < board.length; p++) {
      if (board[p] == defender) {
        seen[p] = true;
        stack[top++] = p;
      }
    }
    if (top == 0) {
      return null;
    }
    while (top > 0) {
      int q = stack[--top];
      if (q % SIZE >= FAR || q / SIZE >= FAR) {
        return null;
      }
      for (int n : neighbours(q)) {
        if (!seen[n] && board[n] != attacker && !closedGap(board, n, attacker)) {
          seen[n] = true;
          stack[top++] = n;
        }
      }
    }
    return seen;
  }

  /** An empty point a wall closes: two attacker neighbours, or one on the first line. */
  static boolean closedGap(byte[] board, int p, byte attacker) {
    if (board[p] != TsumegoPosition.EMPTY) {
      return false;
    }
    int walls = 0;
    for (int n : neighbours(p)) {
      if (board[n] == attacker) {
        walls++;
      }
    }
    int x = p % SIZE;
    int y = p / SIZE;
    boolean firstLine = x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1;
    return walls >= 2 || (firstLine && walls >= 1);
  }

  /** The points outside the wall: reached from the far corner over points not in the room. */
  private static boolean[] outside(byte[] board, byte attacker, boolean[] room) {
    boolean[] seen = new boolean[board.length];
    int[] stack = new int[board.length];
    int top = 0;
    int far = board.length - 1;
    seen[far] = true;
    stack[top++] = far;
    while (top > 0) {
      int q = stack[--top];
      for (int n : neighbours(q)) {
        if (!seen[n] && !room[n] && board[n] != attacker) {
          seen[n] = true;
          stack[top++] = n;
        }
      }
    }
    return seen;
  }

  private static List<Integer> chain(byte[] board, int p, boolean[] done) {
    List<Integer> chain = new ArrayList<>();
    done[p] = true;
    chain.add(p);
    for (int i = 0; i < chain.size(); i++) {
      for (int n : neighbours(chain.get(i))) {
        if (!done[n] && board[n] == board[p]) {
          done[n] = true;
          chain.add(n);
        }
      }
    }
    return chain;
  }

  static int[] neighbours(int p) {
    int x = p % SIZE;
    int y = p / SIZE;
    int[] out = new int[4];
    int n = 0;
    if (x > 0) {
      out[n++] = p - 1;
    }
    if (x < SIZE - 1) {
      out[n++] = p + 1;
    }
    if (y > 0) {
      out[n++] = p - SIZE;
    }
    if (y < SIZE - 1) {
      out[n++] = p + SIZE;
    }
    return Arrays.copyOf(out, n);
  }

  /**
   * Reads sample problems, one per line: ten rows of ten points ({@code X} black, {@code O} white,
   * {@code .} empty) joined by {@code /}, the top-right corner of the board as problem lists show
   * it. Lines that do not fit are skipped. Boards come back with the corner at the top left.
   */
  public static List<byte[]> parseSamples(List<String> lines) {
    List<byte[]> out = new ArrayList<>();
    for (String line : lines) {
      String[] rows = line.trim().split("/");
      if (rows.length != 10) {
        continue;
      }
      byte[] board = new byte[SIZE * SIZE];
      boolean ok = true;
      for (int y = 0; y < 10 && ok; y++) {
        if (rows[y].length() != 10) {
          ok = false;
          break;
        }
        for (int gx = 0; gx < 10; gx++) {
          char c = rows[y].charAt(gx);
          int p = y * SIZE + (9 - gx);
          if (c == 'X') {
            board[p] = TsumegoPosition.BLACK;
          } else if (c == 'O') {
            board[p] = TsumegoPosition.WHITE;
          } else if (c != '.') {
            ok = false;
          }
        }
      }
      if (ok) {
        out.add(board);
      }
    }
    return out;
  }

  /** Plays {@code games} new insides on randomly chosen walls and returns the positions found. */
  public List<Position> mine(List<Start> starts, int games) throws IOException {
    byte[][] boards = new byte[games][];
    Start[] start = new Start[games];
    byte[] toMove = new byte[games];
    int[] needEmpty = new int[games];
    for (int g = 0; g < games; g++) {
      start[g] = starts.get(random.nextInt(starts.size()));
      boards[g] = start[g].stones.clone();
      for (int p = 0; p < boards[g].length; p++) {
        if (start[g].lining[p] && random.nextDouble() < LINING_DROP) {
          boards[g][p] = TsumegoPosition.EMPTY;
        }
      }
      needEmpty[g] = start[g].sampleEmpty - 1 + random.nextInt(3);
      toMove[g] = (byte) (3 - start[g].attacker);
    }
    boolean[] done = new boolean[games];
    List<Position> found = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int step = 0; step < MAX_MOVES; step++) {
      List<KataGoJudge.Query> queries = new ArrayList<>();
      List<Integer> playing = new ArrayList<>();
      for (int g = 0; g < games; g++) {
        if (done[g]) {
          continue;
        }
        byte attacker = start[g].attacker;
        // A game ends once the region is as full as the sample's; turns alternate, with tenuki.
        if (emptyIn(boards[g], start[g].region) <= needEmpty[g]) {
          done[g] = true;
          continue;
        }
        if (random.nextDouble() < TENUKI) {
          toMove[g] = (byte) (3 - toMove[g]);
        }
        TsumegoJudge.Problem p = new TsumegoJudge.Problem(boards[g], SIZE, SIZE, attacker);
        queries.add(TsumegoJudge.query(p, toMove[g], 1));
        queries.add(TsumegoJudge.query(p, (byte) (3 - toMove[g]), 1));
        playing.add(g);
      }
      if (playing.isEmpty()) {
        break;
      }
      List<KataGoJudge.Answer> answers = engine.ask(queries);
      for (int i = 0; i < playing.size(); i++) {
        int g = playing.get(i);
        byte attacker = start[g].attacker;
        TsumegoJudge.Problem p = new TsumegoJudge.Problem(boards[g], SIZE, SIZE, attacker);
        double mover = TsumegoJudge.life(p, answers.get(2 * i));
        double other = TsumegoJudge.life(p, answers.get(2 * i + 1));
        double attackerFirst = toMove[g] == attacker ? mover : other;
        double defenderFirst = toMove[g] == attacker ? other : mover;
        // Only shapes about as full as the sample: early, open positions are not problems.
        if (attackerFirst < -RAW_MARGIN
            && defenderFirst > RAW_MARGIN
            && emptyIn(boards[g], start[g].region) <= needEmpty[g] + FULL_SLACK
            && count(boards[g], (byte) (3 - attacker), null) >= 4
            && compact(boards[g], (byte) (3 - attacker))
            && seen.add(Arrays.toString(boards[g]))) {
          found.add(new Position(boards[g].clone(), attacker));
        }
        int move = sample(answers.get(2 * i).policy, boards[g], start[g]);
        if (move < 0) {
          done[g] = true;
          continue;
        }
        place(boards[g], move, toMove[g]);
        toMove[g] = (byte) (3 - toMove[g]);
      }
    }
    return found;
  }

  /** An empty point of the region drawn from the policy, or -1 when there is none. */
  int sample(float[] policy, byte[] board, Start start) {
    double total = 0;
    double[] weight = new double[board.length];
    for (int p = 0; p < board.length; p++) {
      if (start.region[p] && board[p] == TsumegoPosition.EMPTY && policy[p] > 0) {
        // Problems are dense: contact moves where the sample's own stones stood, not the loose
        // territorial moves KataGo prefers in an empty corner.
        weight[p] =
            Math.pow(policy[p], 1 / TEMPERATURE)
                * (touchesStone(board, p) ? 1 : LOOSE)
                * (start.template[p] ? 1 : OFF_TEMPLATE);
        total += weight[p];
      }
    }
    if (total <= 0) {
      return -1;
    }
    double r = random.nextDouble() * total;
    int last = -1;
    for (int p = 0; p < weight.length; p++) {
      if (weight[p] > 0) {
        last = p;
        r -= weight[p];
        if (r <= 0) {
          return p;
        }
      }
    }
    return last;
  }

  /**
   * Puts a stone and removes the opposing blocks it leaves without liberties (and itself if none).
   */
  static void place(byte[] board, int p, byte colour) {
    board[p] = colour;
    byte other = (byte) (3 - colour);
    for (int q : neighbours(p)) {
      if (board[q] == other && !hasLiberty(board, q)) {
        remove(board, q);
      }
    }
    if (!hasLiberty(board, p)) {
      remove(board, p);
    }
  }

  private static boolean hasLiberty(byte[] board, int start) {
    byte c = board[start];
    boolean[] seen = new boolean[board.length];
    int[] stack = new int[board.length];
    int top = 0;
    stack[top++] = start;
    seen[start] = true;
    while (top > 0) {
      int p = stack[--top];
      for (int q : neighbours(p)) {
        if (board[q] == TsumegoPosition.EMPTY) {
          return true;
        }
        if (board[q] == c && !seen[q]) {
          seen[q] = true;
          stack[top++] = q;
        }
      }
    }
    return false;
  }

  private static void remove(byte[] board, int start) {
    byte c = board[start];
    int[] stack = new int[board.length];
    int top = 0;
    stack[top++] = start;
    board[start] = TsumegoPosition.EMPTY;
    while (top > 0) {
      int p = stack[--top];
      for (int q : neighbours(p)) {
        if (board[q] == c) {
          board[q] = TsumegoPosition.EMPTY;
          stack[top++] = q;
        }
      }
    }
  }

  static boolean touchesStone(byte[] board, int p) {
    int x = p % SIZE;
    int y = p / SIZE;
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        int nx = x + dx;
        int ny = y + dy;
        if ((dx != 0 || dy != 0)
            && nx >= 0
            && ny >= 0
            && nx < SIZE
            && ny < SIZE
            && board[ny * SIZE + nx] != TsumegoPosition.EMPTY) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Every stone of {@code colour} is linked to another of its colour: next to it, diagonal to it,
   * or a one-space jump away along a line with the point between empty. A stone without such a link
   * reads as a stray in a problem diagram (a critic's first complaint about mined shapes).
   */
  static boolean compact(byte[] board, byte colour) {
    for (int p = 0; p < board.length; p++) {
      if (board[p] == colour && !linked(board, p)) {
        return false;
      }
    }
    return true;
  }

  static boolean linked(byte[] board, int p) {
    byte colour = board[p];
    int x = p % SIZE;
    int y = p / SIZE;
    for (int dy = -2; dy <= 2; dy++) {
      for (int dx = -2; dx <= 2; dx++) {
        int nx = x + dx;
        int ny = y + dy;
        if ((dx == 0 && dy == 0) || nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) {
          continue;
        }
        boolean near = Math.abs(dx) <= 1 && Math.abs(dy) <= 1;
        boolean jump =
            (Math.abs(dx) == 2 && dy == 0 || Math.abs(dy) == 2 && dx == 0)
                && board[(y + dy / 2) * SIZE + x + dx / 2] == TsumegoPosition.EMPTY;
        if ((near || jump) && board[ny * SIZE + nx] == colour) {
          return true;
        }
      }
    }
    return false;
  }

  /** Empty points beyond the sample's count at which a position is full enough to record. */
  static final int FULL_SLACK = 3;

  static int emptyIn(byte[] board, boolean[] region) {
    int n = 0;
    for (int p = 0; p < board.length; p++) {
      if (region[p] && board[p] == TsumegoPosition.EMPTY) {
        n++;
      }
    }
    return n;
  }

  static int count(byte[] board, byte colour, boolean[] within) {
    int n = 0;
    for (int p = 0; p < board.length; p++) {
      if (board[p] == colour && (within == null || within[p])) {
        n++;
      }
    }
    return n;
  }
}
