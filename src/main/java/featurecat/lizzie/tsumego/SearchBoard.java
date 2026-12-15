package featurecat.lizzie.tsumego;

import java.util.Arrays;

/**
 * The mutable board the solver searches on. Points outside the problem's region are a wall that
 * belongs to the attacker: it gives no liberties and can never be captured. Attacker stones next to
 * the wall are anchored (connected to the outside) and can never be captured either.
 *
 * <p>Every change goes on an undo log, so {@link #undo()} restores the board exactly.
 */
final class SearchBoard {
  static final byte EMPTY = 0;
  static final byte BLACK = 1;
  static final byte WHITE = 2;
  static final byte WALL = 3;
  static final byte OFF = 4;

  /** Size of the cropped box; loop over it with {@link #point(int, int)} in box coordinates. */
  final int width;

  final int height;
  final int stride;
  private final int originX;
  private final int originY;
  final byte attacker;
  final byte defender;
  private final byte[] cell;
  private final boolean[] anchored;

  /** Defender stones the problem is about; the attacker wins once none of them is left. */
  private final boolean[] target;

  private final int[] dirs;
  private final long[] zobrist;
  private long hash;
  private int koPoint = -1;
  private int targetsLeft;

  private int[] logPoint = new int[1024];
  private byte[] logCell = new byte[1024];
  private byte[] logFlags = new byte[1024];
  private int logTop;
  private int[] frameLog = new int[256];
  private long[] frameHash = new long[256];
  private int[] frameKo = new int[256];
  private int[] frameTargets = new int[256];
  private int frameTop;

  private final int[] mark;
  private int markGeneration;
  private final int[] stack;
  private final int[] captureBuffer;

  /**
   * Builds the board cropped to the region's bounding box: the search never looks at the rest of
   * the board, which is all wall. Coordinates given to and returned by {@link #x}/{@link #y} are
   * those of the whole board.
   */
  SearchBoard(TsumegoPosition position) {
    int minX = position.width(), minY = position.height(), maxX = -1, maxY = -1;
    for (int y = 0; y < position.height(); y++) {
      for (int x = 0; x < position.width(); x++) {
        if (position.inRegion(x, y)) {
          minX = Math.min(minX, x);
          maxX = Math.max(maxX, x);
          minY = Math.min(minY, y);
          maxY = Math.max(maxY, y);
        }
      }
    }
    if (maxX < 0) {
      minX = minY = 0;
      maxX = maxY = 0;
    }
    originX = minX;
    originY = minY;
    width = maxX - minX + 1;
    height = maxY - minY + 1;
    stride = width + 2;
    attacker = position.attacker();
    defender = (byte) (3 - attacker);
    int size = stride * (height + 2);
    cell = new byte[size];
    anchored = new boolean[size];
    target = new boolean[size];
    mark = new int[size];
    stack = new int[size];
    captureBuffer = new int[size];
    dirs = new int[] {-1, 1, -stride, stride};
    zobrist = new long[size * 3];
    long seed = 0x9E3779B97F4A7C15L;
    for (int i = 0; i < zobrist.length; i++) {
      seed = mix(seed + 0x9E3779B97F4A7C15L);
      zobrist[i] = seed;
    }
    Arrays.fill(cell, OFF);
    // The ring around the box is the board edge where the box reaches it, wall elsewhere.
    for (int x = -1; x <= width; x++) {
      if (minY > 0) {
        cell[x + 1] = WALL;
      }
      if (maxY < position.height() - 1) {
        cell[(height + 1) * stride + x + 1] = WALL;
      }
    }
    for (int y = -1; y <= height; y++) {
      if (minX > 0) {
        cell[(y + 1) * stride] = WALL;
      }
      if (maxX < position.width() - 1) {
        cell[(y + 1) * stride + width + 1] = WALL;
      }
    }
    for (int ly = 0; ly < height; ly++) {
      for (int lx = 0; lx < width; lx++) {
        int x = lx + originX;
        int y = ly + originY;
        int p = point(lx, ly);
        if (!position.inRegion(x, y)) {
          cell[p] = WALL;
          continue;
        }
        byte stone = position.stoneAt(x, y);
        cell[p] = stone;
        if (stone != EMPTY) {
          hash ^= zobrist[p * 3 + stone];
        }
        if (stone == defender && position.isTarget(x, y)) {
          target[p] = true;
          targetsLeft++;
        }
      }
    }
    for (int ly = 0; ly < height; ly++) {
      for (int lx = 0; lx < width; lx++) {
        int p = point(lx, ly);
        if (cell[p] == attacker
            && (position.isSafe(lx + originX, ly + originY) || touches(p, WALL))) {
          anchored[p] = true;
        }
      }
    }
  }

  static long mix(long z) {
    z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
    z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
    return z ^ (z >>> 31);
  }

  /** The point at box coordinates (0..width-1, 0..height-1). */
  int point(int x, int y) {
    return (y + 1) * stride + x + 1;
  }

  /** The point at whole-board coordinates, which must lie inside the region's box. */
  int pointAt(int wholeX, int wholeY) {
    return point(wholeX - originX, wholeY - originY);
  }

  /** The whole-board x coordinate of a point. */
  int x(int point) {
    return point % stride - 1 + originX;
  }

  /** The whole-board y coordinate of a point. */
  int y(int point) {
    return point / stride - 1 + originY;
  }

  int size() {
    return cell.length;
  }

  byte at(int point) {
    return cell[point];
  }

  long hash() {
    return hash;
  }

  int koPoint() {
    return koPoint;
  }

  int targetsLeft() {
    return targetsLeft;
  }

  boolean isAnchored(int point) {
    return anchored[point];
  }

  int[] dirs() {
    return dirs;
  }

  private boolean touchesAnchored(int p) {
    for (int d : dirs) {
      if (anchored[p + d]) {
        return true;
      }
    }
    return false;
  }

  private boolean touches(int p, byte what) {
    for (int d : dirs) {
      if (cell[p + d] == what) {
        return true;
      }
    }
    return false;
  }

  /**
   * Plays a stone. Returns false and leaves the board unchanged when the move is illegal: occupied,
   * outside the region, suicide, or a recapture banned by ko (unless {@code ignoreKoBan}).
   */
  boolean play(int p, byte color, boolean ignoreKoBan) {
    if (cell[p] != EMPTY) {
      return false;
    }
    if (p == koPoint && !ignoreKoBan) {
      return false;
    }
    pushFrame();
    set(p, color, color == attacker && (touches(p, WALL) || touchesAnchored(p)), false);
    byte other = (byte) (3 - color);
    int captured = 0;
    int lastCaptured = -1;
    for (int d : dirs) {
      int q = p + d;
      if (cell[q] == other && !blockHasLibertyOrAnchor(q)) {
        int n = collectBlock(q, captureBuffer);
        for (int i = 0; i < n; i++) {
          int s = captureBuffer[i];
          set(s, EMPTY, false, false);
          lastCaptured = s;
        }
        captured += n;
      }
    }
    if (!blockHasLibertyOrAnchor(p)) {
      undo();
      return false;
    }
    koPoint = -1;
    if (captured == 1 && isLoneStoneWithOneLiberty(p)) {
      koPoint = lastCaptured;
    }
    return true;
  }

  void pass() {
    pushFrame();
    koPoint = -1;
  }

  void undo() {
    frameTop--;
    int base = frameLog[frameTop];
    while (logTop > base) {
      logTop--;
      int p = logPoint[logTop];
      byte old = logCell[logTop];
      byte flags = logFlags[logTop];
      cell[p] = old;
      anchored[p] = (flags & 1) != 0;
      target[p] = (flags & 2) != 0;
    }
    hash = frameHash[frameTop];
    koPoint = frameKo[frameTop];
    targetsLeft = frameTargets[frameTop];
  }

  private void pushFrame() {
    if (frameTop == frameLog.length) {
      int n = frameLog.length * 2;
      frameLog = Arrays.copyOf(frameLog, n);
      frameHash = Arrays.copyOf(frameHash, n);
      frameKo = Arrays.copyOf(frameKo, n);
      frameTargets = Arrays.copyOf(frameTargets, n);
    }
    frameLog[frameTop] = logTop;
    frameHash[frameTop] = hash;
    frameKo[frameTop] = koPoint;
    frameTargets[frameTop] = targetsLeft;
    frameTop++;
  }

  private void set(int p, byte value, boolean anchor, boolean isTarget) {
    if (logTop == logPoint.length) {
      int n = logPoint.length * 2;
      logPoint = Arrays.copyOf(logPoint, n);
      logCell = Arrays.copyOf(logCell, n);
      logFlags = Arrays.copyOf(logFlags, n);
    }
    logPoint[logTop] = p;
    logCell[logTop] = cell[p];
    logFlags[logTop] = (byte) ((anchored[p] ? 1 : 0) | (target[p] ? 2 : 0));
    logTop++;
    byte old = cell[p];
    if (old == BLACK || old == WHITE) {
      hash ^= zobrist[p * 3 + old];
    }
    if (target[p] && !isTarget) {
      targetsLeft--;
    }
    cell[p] = value;
    anchored[p] = anchor;
    target[p] = isTarget;
    if (value == BLACK || value == WHITE) {
      hash ^= zobrist[p * 3 + value];
    }
  }

  private int nextMark() {
    markGeneration++;
    if (markGeneration == Integer.MAX_VALUE) {
      Arrays.fill(mark, 0);
      markGeneration = 1;
    }
    return markGeneration;
  }

  /** True when the block at {@code p} has a liberty or contains an anchored stone. */
  boolean blockHasLibertyOrAnchor(int p) {
    byte color = cell[p];
    int gen = nextMark();
    int top = 0;
    stack[top++] = p;
    mark[p] = gen;
    while (top > 0) {
      int s = stack[--top];
      if (anchored[s]) {
        return true;
      }
      for (int d : dirs) {
        int q = s + d;
        byte c = cell[q];
        if (c == EMPTY) {
          return true;
        }
        if (c == color && mark[q] != gen) {
          mark[q] = gen;
          stack[top++] = q;
        }
      }
    }
    return false;
  }

  /** Writes the stones of the block at {@code p} into {@code out}; returns how many. */
  int collectBlock(int p, int[] out) {
    byte color = cell[p];
    int gen = nextMark();
    int n = 0;
    int top = 0;
    stack[top++] = p;
    mark[p] = gen;
    while (top > 0) {
      int s = stack[--top];
      out[n++] = s;
      for (int d : dirs) {
        int q = s + d;
        if (cell[q] == color && mark[q] != gen) {
          mark[q] = gen;
          stack[top++] = q;
        }
      }
    }
    return n;
  }

  /**
   * Counts the liberties of the block at {@code p}, stopping at {@code limit}. Anchored blocks
   * count as having {@code limit} liberties.
   */
  int liberties(int p, int limit) {
    byte color = cell[p];
    int gen = nextMark();
    int libs = 0;
    int top = 0;
    stack[top++] = p;
    mark[p] = gen;
    while (top > 0) {
      int s = stack[--top];
      if (anchored[s]) {
        return limit;
      }
      for (int d : dirs) {
        int q = s + d;
        if (mark[q] == gen) {
          continue;
        }
        byte c = cell[q];
        if (c == EMPTY) {
          mark[q] = gen;
          if (++libs >= limit) {
            return libs;
          }
        } else if (c == color) {
          mark[q] = gen;
          stack[top++] = q;
        }
      }
    }
    return libs;
  }

  private boolean isLoneStoneWithOneLiberty(int p) {
    byte color = cell[p];
    int libs = 0;
    for (int d : dirs) {
      byte c = cell[p + d];
      if (c == color) {
        return false;
      }
      if (c == EMPTY) {
        libs++;
      }
    }
    return libs == 1;
  }

  /**
   * True when filling the empty point {@code p} can only hurt {@code color}, so the search may skip
   * it: every neighbour is that colour (the wall counts as the attacker's), the neighbouring stones
   * are one block (or blocks that can never be captured), and that block is not in atari.
   *
   * <p>Anything less is not an eye for search purposes. A point between two of one's own blocks
   * connects them, a point next to the wall connects a weak attacker block to it, and a point that
   * is the last liberty of a block is where the opponent captures: in each of these cases filling
   * it may be the only move.
   */
  boolean isOwnEyeLike(int p, byte color) {
    boolean wall = false;
    int own = 0;
    for (int d : dirs) {
      byte c = cell[p + d];
      if (c == OFF) {
        continue;
      }
      if (c == WALL && color == attacker) {
        wall = true;
        continue;
      }
      if (c != color) {
        return false;
      }
      eyeNeighbours[own++] = p + d;
    }
    if (own == 0) {
      return true;
    }
    int gen = markBlock(eyeNeighbours[0]);
    boolean oneBlock = true;
    for (int i = 1; i < own; i++) {
      oneBlock &= mark[eyeNeighbours[i]] == gen;
    }
    if (oneBlock && !wall) {
      return liberties(eyeNeighbours[0], 2) >= 2;
    }
    if (color != attacker) {
      return false;
    }
    for (int i = 0; i < own; i++) {
      if (!blockAnchored(eyeNeighbours[i])) {
        return false;
      }
    }
    return true;
  }

  private final int[] eyeNeighbours = new int[4];

  /** Marks the block at {@code p} with a fresh generation and returns it. */
  private int markBlock(int p) {
    byte color = cell[p];
    int gen = nextMark();
    int top = 0;
    stack[top++] = p;
    mark[p] = gen;
    while (top > 0) {
      int s = stack[--top];
      for (int d : dirs) {
        int q = s + d;
        if (cell[q] == color && mark[q] != gen) {
          mark[q] = gen;
          stack[top++] = q;
        }
      }
    }
    return gen;
  }

  /** True when the block at {@code p} holds an anchored stone, so it can never be captured. */
  private boolean blockAnchored(int p) {
    byte color = cell[p];
    int gen = nextMark();
    int top = 0;
    stack[top++] = p;
    mark[p] = gen;
    while (top > 0) {
      int s = stack[--top];
      if (anchored[s]) {
        return true;
      }
      for (int d : dirs) {
        int q = s + d;
        if (cell[q] == color && mark[q] != gen) {
          mark[q] = gen;
          stack[top++] = q;
        }
      }
    }
    return false;
  }

  private int[] safeMark;
  private int safeGeneration;

  /**
   * Marks every attacker stone whose block holds an anchored stone (so the whole block can never be
   * captured); afterwards {@code isSafeStone(p)} answers for any point.
   */
  private void markSafeBlocks() {
    if (safeMark == null) {
      safeMark = new int[cell.length];
    }
    safeGeneration++;
    int top = 0;
    for (int p = 0; p < cell.length; p++) {
      if (anchored[p] && cell[p] == attacker && safeMark[p] != safeGeneration) {
        safeMark[p] = safeGeneration;
        stack[top++] = p;
        while (top > 0) {
          int s = stack[--top];
          for (int d : dirs) {
            int q = s + d;
            if (cell[q] == attacker && safeMark[q] != safeGeneration) {
              safeMark[q] = safeGeneration;
              stack[top++] = q;
            }
          }
        }
      }
    }
  }

  private boolean isSafeStone(int p) {
    return safeMark[p] == safeGeneration;
  }

  private int[] zoneId;
  private int[] zoneSize;
  private boolean[] zoneTouchesDefender;

  /**
   * Empty points in zones of fewer than this many points that no defender stone touches are dead.
   */
  static final int LIVING_SPACE = 7;

  /**
   * Marks in {@code relevant} the empty points worth playing: those in a zone (empty points and
   * attacker stones that are not anchored, connected) that touches a defender stone, or that is big
   * enough for the defender to live in. Other zones are walled in by the attacker's living stones;
   * nothing played there changes the fight.
   */
  void relevantPoints(boolean[] relevant) {
    int size = cell.length;
    if (zoneId == null) {
      zoneId = new int[size];
      zoneSize = new int[size];
      zoneTouchesDefender = new boolean[size];
    }
    markSafeBlocks();
    Arrays.fill(zoneId, -1);
    int zones = 0;
    for (int p = 0; p < size; p++) {
      if (cell[p] != EMPTY || zoneId[p] >= 0) {
        continue;
      }
      int z = zones++;
      int count = 0;
      boolean touches = false;
      int top = 0;
      stack[top++] = p;
      zoneId[p] = z;
      while (top > 0) {
        int s = stack[--top];
        if (cell[s] == EMPTY) {
          count++;
        }
        for (int d : dirs) {
          int q = s + d;
          byte c = cell[q];
          if (c == defender) {
            touches = true;
          } else if (zoneId[q] < 0 && (c == EMPTY || (c == attacker && !isSafeStone(q)))) {
            zoneId[q] = z;
            stack[top++] = q;
          }
        }
      }
      zoneSize[z] = count;
      zoneTouchesDefender[z] = touches;
    }
    for (int p = 0; p < size; p++) {
      int z = zoneId[p];
      relevant[p] =
          cell[p] == EMPTY && z >= 0 && (zoneTouchesDefender[z] || zoneSize[z] >= LIVING_SPACE);
    }
  }

  private int lastEyeCandidates;

  /**
   * Regions that could be eyes (closed, no living attacker stone, every empty point next to a
   * defender stone) as counted by the last {@link #defenderUnconditionallyAlive()} call.
   */
  int lastEyeCandidates() {
    return lastEyeCandidates;
  }

  private int[] bensonBlock;
  private int[] bensonRegion;
  private int[] regionStart;
  private int[] regionPoints;
  private boolean[] regionBad;
  private boolean[] regionAlive;
  private boolean[] blockAlive;
  private int[] healthy;

  /**
   * Benson's algorithm for the defender: true when some defender block is unconditionally alive, so
   * no sequence of attacker moves can capture it. Regions touching the wall or holding an anchored
   * attacker stone never count as eyes.
   */
  boolean defenderUnconditionallyAlive() {
    int size = cell.length;
    if (bensonBlock == null) {
      bensonBlock = new int[size];
      bensonRegion = new int[size];
      regionStart = new int[size + 1];
      regionPoints = new int[size];
      regionBad = new boolean[size];
      regionAlive = new boolean[size];
      blockAlive = new boolean[size];
      healthy = new int[size];
    }
    int[] blockId = bensonBlock;
    int[] regionId = bensonRegion;
    markSafeBlocks();
    Arrays.fill(regionId, -1);
    // Regions: connected empty and attacker points, not crossing the wall.
    int regions = 0;
    int written = 0;
    int candidates = 0;
    for (int p = 0; p < size; p++) {
      byte c = cell[p];
      if ((c != EMPTY && c != attacker) || regionId[p] >= 0) {
        continue;
      }
      regionStart[regions] = written;
      boolean bad = false;
      boolean allEmptyTouchDefender = true;
      int top = 0;
      stack[top++] = p;
      regionId[p] = regions;
      while (top > 0) {
        int s = stack[--top];
        regionPoints[written++] = s;
        byte sc = cell[s];
        if (sc == attacker && isSafeStone(s)) {
          bad = true;
        }
        boolean touchesDefender = false;
        for (int d : dirs) {
          int q = s + d;
          byte qc = cell[q];
          if (qc == WALL) {
            bad = true;
          } else if (qc == defender) {
            touchesDefender = true;
          } else if ((qc == EMPTY || qc == attacker) && regionId[q] < 0) {
            regionId[q] = regions;
            stack[top++] = q;
          }
        }
        if (sc == EMPTY && !touchesDefender) {
          allEmptyTouchDefender = false;
        }
      }
      regionBad[regions] = bad || !allEmptyTouchDefender;
      if (!regionBad[regions]) {
        candidates++;
      }
      regions++;
    }
    regionStart[regions] = written;
    lastEyeCandidates = candidates;
    if (candidates < 2) {
      return false;
    }
    Arrays.fill(blockId, -1);
    int blocks = 0;
    for (int p = 0; p < size; p++) {
      if (cell[p] == defender && blockId[p] < 0) {
        int n = collectBlock(p, captureBuffer);
        for (int i = 0; i < n; i++) {
          blockId[captureBuffer[i]] = blocks;
        }
        blocks++;
      }
    }
    for (int r = 0; r < regions; r++) {
      regionAlive[r] = !regionBad[r];
    }
    Arrays.fill(blockAlive, 0, blocks, true);
    boolean changed = true;
    while (changed) {
      changed = false;
      healthyMarkRegion = -1;
      Arrays.fill(healthy, 0, blocks, 0);
      for (int r = 0; r < regions; r++) {
        if (!regionAlive[r]) {
          continue;
        }
        int from = regionStart[r];
        int to = regionStart[r + 1];
        boolean bordersDead = false;
        for (int i = from; i < to && !bordersDead; i++) {
          int s = regionPoints[i];
          for (int d : dirs) {
            int b = blockId[s + d];
            if (b >= 0 && !blockAlive[b]) {
              bordersDead = true;
              break;
            }
          }
        }
        if (bordersDead) {
          regionAlive[r] = false;
          changed = true;
          continue;
        }
        // Healthy for block b: every empty point of the region is a liberty of b.
        for (int i = from; i < to; i++) {
          int s = regionPoints[i];
          for (int d : dirs) {
            int b = blockId[s + d];
            if (b >= 0 && isHealthyFor(r, b, from, to)) {
              healthy[b] = healthy[b] + 1;
            }
          }
        }
      }
      for (int b = 0; b < blocks; b++) {
        if (blockAlive[b] && healthy[b] < 2) {
          blockAlive[b] = false;
          changed = true;
        }
      }
    }
    for (int b = 0; b < blocks; b++) {
      if (blockAlive[b]) {
        return true;
      }
    }
    return false;
  }

  private int healthyMarkRegion = -1;
  private final java.util.BitSet healthyCounted = new java.util.BitSet();

  private boolean isHealthyFor(int r, int b, int from, int to) {
    if (healthyMarkRegion != r) {
      healthyMarkRegion = r;
      healthyCounted.clear();
    }
    if (healthyCounted.get(b)) {
      return false;
    }
    healthyCounted.set(b);
    for (int i = from; i < to; i++) {
      int s = regionPoints[i];
      if (cell[s] != EMPTY) {
        continue;
      }
      boolean adjacent = false;
      for (int d : dirs) {
        if (bensonBlock[s + d] == b) {
          adjacent = true;
          break;
        }
      }
      if (!adjacent) {
        return false;
      }
    }
    return true;
  }
}
