package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Compares the proof search with a plain minimax over every legal move on thousands of random small
 * corners. The reference knows nothing about eyes, dead zones, Benson or pass pruning, so any
 * shortcut in the search that changes a result shows up here (a skipped false eye did).
 */
class TsumegoReferenceTest {
  private static final byte B = TsumegoPosition.BLACK;
  private static final byte W = TsumegoPosition.WHITE;

  @Test
  void searchAgreesWithPlainMinimaxOnSmallCorners() {
    List<String> mismatches = new ArrayList<>();
    int compared = compare(new Random(11), 3, 3, 1500, 3_000_000, mismatches);
    compared += compare(new Random(12), 4, 3, 120, 300_000, mismatches);
    compared += compare(new Random(13), 3, 4, 120, 300_000, mismatches);
    assertEquals(List.of(), mismatches);
    assertTrue(compared > 2000, "only " + compared + " positions compared");
  }

  /**
   * {@link TsumegoSolver#solve} shares one table across the first moves and reuses a verdict that
   * no ko decided for every threat balance. Its best outcome, and the outcome after each move it
   * calls correct or wrong, must match plain searches at every balance with a fresh table each.
   */
  @Test
  void solveMatchesFreshSearchesAtEveryThreatBalance() {
    Random random = new Random(21);
    List<String> mismatches = new ArrayList<>();
    int checked = 0;
    int kos = 0;
    for (int i = 0; i < 300; i++) {
      String[] rows = koCorner(random, KO_SHAPES[i % KO_SHAPES.length]);
      if (rows == null) {
        continue;
      }
      TsumegoPosition position = TsumegoPosition.parse(B, rows);
      for (byte toMove = B; toMove <= W; toMove++) {
        TsumegoSolution s = new TsumegoSolver(300_000, 14).solve(position, toMove);
        TsumegoOutcome expected = plainOutcome(position, null, toMove);
        if (!s.complete() || expected == null) {
          continue;
        }
        String where = String.join("/", rows) + (toMove == B ? " B" : " W");
        if (!expected.equals(s.best())) {
          mismatches.add(where + " best " + s.best() + " expected " + expected);
          continue;
        }
        kos += s.best().kind() == TsumegoOutcome.Kind.KO ? 1 : 0;
        boolean failedOutright =
            toMove == B
                ? s.best().kind() == TsumegoOutcome.Kind.CLEAN_LIFE
                : s.best().kind() == TsumegoOutcome.Kind.CLEAN_KILL;
        for (int[] m : s.correctMoves()) {
          TsumegoOutcome after = plainOutcome(position, m, toMove);
          checked++;
          if (after != null && !after.equals(s.best())) {
            mismatches.add(where + " correct " + m[0] + "," + m[1] + " is " + after);
          }
        }
        for (int[] m : s.wrongMoves()) {
          TsumegoOutcome after = plainOutcome(position, m, toMove);
          checked++;
          if (after != null && after.equals(s.best()) && !failedOutright) {
            mismatches.add(where + " wrong " + m[0] + "," + m[1] + " is " + after);
          }
        }
      }
    }
    assertEquals(List.of(), mismatches);
    assertTrue(checked > 500, "only " + checked + " moves checked");
    assertTrue(kos > 10, "only " + kos + " ko results");
  }

  /** Corners with kos (Black attacks); random edits of them give many more. */
  private static final String[][] KO_SHAPES = {
    {".O.OX#", "OOOXX#", "XXXXX#", "######"},
    {".OX.X#", "OOOXX#", "XXXXX#", "######"},
    {".XXX.OX#", "OOOOOOX#", "XXXXXXX#", "########"},
    {"..O.OX#", ".OOOXX#", "OOXXX.#", "XX....#", "#######"},
  };

  /** {@code shape} with one or two random points changed; null when a stone has no liberty. */
  private static String[] koCorner(Random random, String[] shape) {
    String[] rows = shape.clone();
    int edits = 1 + random.nextInt(2);
    for (int e = 0; e < edits; e++) {
      int y = random.nextInt(rows.length - 1);
      StringBuilder row = new StringBuilder(rows[y]);
      row.setCharAt(random.nextInt(row.length() - 1), ".XO".charAt(random.nextInt(3)));
      rows[y] = row.toString();
    }
    Reference check = new Reference(rows, 0);
    for (int p = 0; p < check.cells.length; p++) {
      if ((check.cells[p] == B || check.cells[p] == W) && !check.hasLiberty(p)) {
        return null;
      }
    }
    return String.join("", rows).contains("O") ? rows : null;
  }

  /**
   * The outcome from plain searches at each threat balance, a fresh table every time: of the
   * position with {@code toMove} to play, or (when {@code move} is set) after {@code toMove} plays
   * it, the ko ban included. Null when a search ran out of budget.
   */
  private static TsumegoOutcome plainOutcome(TsumegoPosition position, int[] move, byte toMove) {
    Integer kill = plainThreshold(position, move, toMove, false);
    if (kill == null) {
      return null;
    }
    if (kill != TsumegoOutcome.NEVER) {
      return new TsumegoOutcome(kill, kill, true);
    }
    Integer seki = plainThreshold(position, move, toMove, true);
    return seki == null ? null : new TsumegoOutcome(TsumegoOutcome.NEVER, seki, true);
  }

  private static Integer plainThreshold(
      TsumegoPosition position, int[] move, byte toMove, boolean seki) {
    int r = TsumegoOutcome.RANGE;
    Boolean always = plainWins(position, move, toMove, seki, 0, ProofSearch.MANY);
    if (always == null || always) {
      return always == null ? null : TsumegoOutcome.ALWAYS;
    }
    Boolean ever = plainWins(position, move, toMove, seki, ProofSearch.MANY, 0);
    if (ever == null || !ever) {
      return ever == null ? null : TsumegoOutcome.NEVER;
    }
    for (int s = -r; s <= r; s++) {
      Boolean w = plainWins(position, move, toMove, seki, Math.max(s, 0), Math.max(-s, 0));
      if (w == null) {
        return null;
      }
      if (w) {
        return s;
      }
    }
    return r + 1;
  }

  private static Boolean plainWins(
      TsumegoPosition position, int[] move, byte toMove, boolean seki, int attacker, int defender) {
    SearchBoard board = new SearchBoard(position);
    byte side = toMove;
    if (move != null) {
      if (!board.play(board.pointAt(move[0], move[1]), toMove, false)) {
        return null;
      }
      side = (byte) (3 - toMove);
    }
    ProofSearch search = new ProofSearch(board, new TranspositionTable(14), seki, 300_000);
    ProofSearch.Verdict v = search.prove(side, attacker, defender, false);
    return v == ProofSearch.Verdict.UNKNOWN ? null : v == ProofSearch.Verdict.ATTACKER_WINS;
  }

  private static int compare(
      Random random, int width, int height, int count, long referenceLimit, List<String> out) {
    int compared = 0;
    for (int i = 0; i < count; i++) {
      String[] rows = randomCorner(random, width, height);
      if (rows == null) {
        continue;
      }
      for (byte toMove = B; toMove <= W; toMove++) {
        Boolean expected = new Reference(rows, referenceLimit).attackerWins(toMove);
        if (expected == null) {
          continue;
        }
        TsumegoPosition position = TsumegoPosition.parse(B, rows);
        ProofSearch search =
            new ProofSearch(
                new SearchBoard(position), new TranspositionTable(16), false, 2_000_000);
        ProofSearch.Verdict verdict = search.prove(toMove, 0, 0, false);
        if (verdict == ProofSearch.Verdict.UNKNOWN) {
          continue;
        }
        compared++;
        if ((verdict == ProofSearch.Verdict.ATTACKER_WINS) != expected) {
          out.add(
              String.join("/", rows) + " to move " + (toMove == B ? "B" : "W") + ": " + verdict);
        }
      }
    }
    return compared;
  }

  /**
   * A corner of random stones against the bottom and right wall (attacker's), or null when a stone
   * starts without liberties or there is no defender stone.
   */
  private static String[] randomCorner(Random random, int width, int height) {
    String[] rows = new String[height + 1];
    boolean defender = false;
    for (int y = 0; y < height; y++) {
      StringBuilder row = new StringBuilder();
      for (int x = 0; x < width; x++) {
        int v = random.nextInt(10);
        char c = v < 3 ? 'X' : v < 6 ? 'O' : '.';
        defender |= c == 'O';
        row.append(c);
      }
      rows[y] = row.append('#').toString();
    }
    rows[height] = "#".repeat(width + 1);
    if (!defender) {
      return null;
    }
    Reference check = new Reference(rows, 0);
    for (int p = 0; p < check.cells.length; p++) {
      if ((check.cells[p] == B || check.cells[p] == W) && !check.hasLiberty(p)) {
        return null;
      }
    }
    return rows;
  }

  /**
   * Minimax over all legal moves: positional superko along the line, either side may pass, two
   * passes in a row end the game as the defender's win, and the attacker wins once every white
   * stone of the start is captured. Black attacks; '#' is wall that keeps black stones alive.
   */
  private static final class Reference {
    private static final byte WALL = 3;
    private final int width;
    private final int height;
    private byte[] cells;
    private final boolean[] target;
    private final Map<String, Boolean> memo = new HashMap<>();
    private final Set<String> line = new HashSet<>();
    private boolean repetitionSeen;
    private final long limit;
    private long nodes;

    Reference(String[] rows, long limit) {
      this.limit = limit;
      height = rows.length;
      width = rows[0].length();
      cells = new byte[width * height];
      target = new boolean[width * height];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          char c = rows[y].charAt(x);
          int p = y * width + x;
          cells[p] = c == 'X' ? B : c == 'O' ? W : c == '#' ? WALL : 0;
          target[p] = c == 'O';
        }
      }
    }

    /** True or false, or null when the line count ran over the limit. */
    Boolean attackerWins(byte toMove) {
      line.add(key());
      try {
        return solve(toMove, false);
      } catch (IllegalStateException overLimit) {
        return null;
      }
    }

    private int at(int x, int y) {
      return x < 0 || y < 0 || x >= width || y >= height ? -1 : cells[y * width + x];
    }

    boolean hasLiberty(int start) {
      byte color = cells[start];
      boolean[] seen = new boolean[cells.length];
      ArrayList<Integer> stack = new ArrayList<>(List.of(start));
      seen[start] = true;
      while (!stack.isEmpty()) {
        int p = stack.remove(stack.size() - 1);
        int x = p % width;
        int y = p / width;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
          int v = at(x + d[0], y + d[1]);
          if (v == 0 || (v == WALL && color == B)) {
            return true;
          }
          int q = (y + d[1]) * width + x + d[0];
          if (v == color && !seen[q]) {
            seen[q] = true;
            stack.add(q);
          }
        }
      }
      return false;
    }

    private void removeBlock(int start) {
      byte color = cells[start];
      ArrayList<Integer> stack = new ArrayList<>(List.of(start));
      cells[start] = 0;
      while (!stack.isEmpty()) {
        int p = stack.remove(stack.size() - 1);
        int x = p % width;
        int y = p / width;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
          if (at(x + d[0], y + d[1]) == color) {
            int q = (y + d[1]) * width + x + d[0];
            cells[q] = 0;
            stack.add(q);
          }
        }
      }
    }

    private boolean targetsCaptured() {
      for (int p = 0; p < cells.length; p++) {
        if (target[p] && cells[p] == W) {
          return false;
        }
      }
      return true;
    }

    private String key() {
      return new String(cells, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private boolean solve(byte toMove, boolean afterPass) {
      if (++nodes > limit) {
        throw new IllegalStateException("over limit");
      }
      if (targetsCaptured()) {
        return true;
      }
      String memoKey = key() + toMove + afterPass;
      Boolean known = memo.get(memoKey);
      if (known != null) {
        return known;
      }
      boolean attacker = toMove == B;
      byte other = (byte) (3 - toMove);
      boolean result = !attacker;
      search:
      for (int p = 0; p < cells.length; p++) {
        if (cells[p] != 0) {
          continue;
        }
        byte[] saved = cells.clone();
        cells[p] = toMove;
        int x = p % width;
        int y = p / width;
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
          int q = (y + d[1]) * width + x + d[0];
          if (at(x + d[0], y + d[1]) == other && !hasLiberty(q)) {
            removeBlock(q);
          }
        }
        if (!hasLiberty(p)) {
          cells = saved;
          continue;
        }
        String position = key();
        if (line.contains(position)) {
          repetitionSeen = true;
          cells = saved;
          continue;
        }
        line.add(position);
        boolean value = solve(other, false);
        line.remove(position);
        cells = saved;
        if (value == attacker) {
          result = attacker;
          break search;
        }
      }
      if (result != attacker) {
        // A pass right after a pass ends the game, which the defender wins.
        boolean passValue = !afterPass && solve(other, true);
        if (passValue == attacker) {
          result = attacker;
        }
      }
      if (!repetitionSeen) {
        memo.put(memoKey, result);
      }
      return result;
    }
  }
}
