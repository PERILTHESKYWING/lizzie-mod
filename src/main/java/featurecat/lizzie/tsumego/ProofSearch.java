package featurecat.lizzie.tsumego;

import java.util.Arrays;

/**
 * Depth-first proof-number search (df-pn) over a {@link SearchBoard}: proves or disproves that the
 * attacker wins.
 *
 * <p>Ko is played out instead of decided by a fixed rule. Each side has a count of ko threats
 * (outside the region, always answered). A side whose recapture is banned may spend one threat to
 * retake at once; with none left it must play elsewhere in the region or pass. {@link #MANY} stands
 * for threats without end: more than any searched balance needs, but still counted down, so a line
 * of ko fights ends. Sweeping these counts is what tells a clean kill from a ko and a direct ko
 * from an approach ko (see {@link TsumegoSolver}).
 *
 * <p>The attacker wins once every target stone has been captured. The defender wins once one of its
 * blocks is unconditionally alive (Benson), or when both sides pass in a row: then seki counts as
 * the defender's unless {@code sekiCountsForAttacker} is set, in which case only unconditional life
 * does.
 *
 * <p>Positional superko is checked along the search path (threat counts are part of the position,
 * since threats change the board outside the region). Results stored in the transposition table
 * ignore the path (the usual graph-history simplification).
 */
final class ProofSearch {
  static final int INF = 1 << 28;

  /**
   * Ko threats that stand for "without end". A true endless supply made every retake repeat the
   * position with the same counts, so superko stopped the side with threats from retaking (a ko was
   * scored as a clean kill); a large count that runs down keeps each retake a new position. A shape
   * that needs more than 6 retakes by one side (long multi-step kos) could be misjudged; the
   * creator's room limit keeps problems far smaller than that.
   */
  static final int MANY = 6;

  static final int PASS = -1;

  enum Verdict {
    ATTACKER_WINS,
    DEFENDER_WINS,
    UNKNOWN
  }

  private final SearchBoard board;
  private final TranspositionTable table;
  private final boolean sekiCountsForAttacker;
  private final long maxNodes;
  private final long[] keySalt;
  private final boolean[] relevant;
  private final java.util.function.BooleanSupplier stop;
  private long nodes;
  private boolean aborted;
  private boolean koSeen;
  private long[] path = new long[256];
  private int pathTop;
  private Children[] childBuffers = new Children[64];

  ProofSearch(
      SearchBoard board, TranspositionTable table, boolean sekiCountsForAttacker, long maxNodes) {
    this(board, table, sekiCountsForAttacker, maxNodes, () -> false);
  }

  ProofSearch(
      SearchBoard board,
      TranspositionTable table,
      boolean sekiCountsForAttacker,
      long maxNodes,
      java.util.function.BooleanSupplier stop) {
    this.stop = stop;
    this.board = board;
    this.table = table;
    this.sekiCountsForAttacker = sekiCountsForAttacker;
    this.maxNodes = maxNodes;
    relevant = new boolean[board.size()];
    keySalt = new long[board.size() + 64];
    long seed = 0xD1B54A32D192ED03L;
    for (int i = 0; i < keySalt.length; i++) {
      seed = SearchBoard.mix(seed + 0x9E3779B97F4A7C15L);
      keySalt[i] = seed;
    }
  }

  long nodes() {
    return nodes;
  }

  /**
   * Whether any searched position had a ko retake that the ban or the threat counts decided, or the
   * search used a result proven by an earlier search (whose kos it cannot see). When neither
   * happened, the verdict holds for every threat count.
   */
  boolean koSeen() {
    return koSeen;
  }

  /** Runs the search from the current board. */
  Verdict prove(byte toMove, int attackerThreats, int defenderThreats, boolean afterPass) {
    aborted = false;
    koSeen = false;
    table.nextEpoch();
    pathTop = 0;
    State root = new State(toMove, attackerThreats, defenderThreats, afterPass);
    int[] result = mid(root, INF - 1, INF - 1, 0);
    if (result[0] == 0) {
      return Verdict.ATTACKER_WINS;
    }
    if (result[1] == 0) {
      return Verdict.DEFENDER_WINS;
    }
    return Verdict.UNKNOWN;
  }

  /** The proven value of a child of the current position, or null when not known. */
  Verdict lookup(byte toMove, int attackerThreats, int defenderThreats, boolean afterPass) {
    long key = key(new State(toMove, attackerThreats, defenderThreats, afterPass));
    long e = table.get(key);
    if (e == TranspositionTable.MISSING) {
      return null;
    }
    if (TranspositionTable.pn(e) == 0) {
      return Verdict.ATTACKER_WINS;
    }
    if (TranspositionTable.dn(e) == 0) {
      return Verdict.DEFENDER_WINS;
    }
    return null;
  }

  static final class State {
    final byte toMove;
    final int attackerThreats;
    final int defenderThreats;
    final boolean afterPass;

    State(byte toMove, int attackerThreats, int defenderThreats, boolean afterPass) {
      this.toMove = toMove;
      this.attackerThreats = attackerThreats;
      this.defenderThreats = defenderThreats;
      this.afterPass = afterPass;
    }
  }

  long key(State s) {
    long k = board.hash();
    k ^= keySalt[board.size() + s.toMove];
    k ^= keySalt[board.size() + 4 + s.attackerThreats];
    k ^= keySalt[board.size() + 20 + s.defenderThreats];
    if (s.afterPass) {
      k ^= keySalt[board.size() + 40];
    }
    if (sekiCountsForAttacker) {
      k ^= keySalt[board.size() + 41];
    }
    int ko = board.koPoint();
    if (ko >= 0) {
      k ^= keySalt[ko];
    }
    return k;
  }

  private long positionKey(int attackerThreats, int defenderThreats) {
    return board.hash()
        ^ keySalt[board.size() + 4 + attackerThreats]
        ^ keySalt[board.size() + 20 + defenderThreats] * 31;
  }

  /** Terminal value for the attacker: 1 win, -1 loss, 0 not terminal. */
  private int terminal() {
    if (board.targetsLeft() == 0) {
      return 1;
    }
    if (board.defenderUnconditionallyAlive()) {
      return -1;
    }
    return 0;
  }

  private static final class Children {
    int count;
    int[] move = new int[400];
    boolean[] threat = new boolean[400];
    long[] key = new long[400];

    /** Known value for terminal children: 1 attacker wins, -1 defender wins, 0 unknown. */
    int[] fixed = new int[400];

    int[] score = new int[400];
    int[] initPn = new int[400];
    int[] initDn = new int[400];
  }

  /** Cheap move-ordering score from the board before the move: contact with the defender. */
  private int moveScoreBefore(int p, byte me) {
    int score = 0;
    byte defender = board.defender;
    for (int d : board.dirs()) {
      int q = p + d;
      byte c = board.at(q);
      if (c == defender) {
        score += 2;
      } else if (c == (byte) (3 - me) && board.liberties(q, 3) <= 2) {
        score += 3;
      } else if (c == SearchBoard.EMPTY) {
        for (int e : board.dirs()) {
          if (board.at(q + e) == defender) {
            score++;
            break;
          }
        }
      }
    }
    return score;
  }

  /** Score from the board after the move: captures are urgent, self-ataris less likely. */
  private int moveScoreAfter(int p, byte me) {
    int score = 0;
    byte other = (byte) (3 - me);
    for (int d : board.dirs()) {
      if (board.at(p + d) == other && board.liberties(p + d, 2) == 1) {
        score += 2;
      }
    }
    int libs = board.liberties(p, 2);
    if (libs == 1) {
      score -= 2;
    }
    return score;
  }

  private static void sortByScore(Children ch) {
    for (int i = 1; i < ch.count; i++) {
      int m = ch.move[i];
      boolean t = ch.threat[i];
      long k = ch.key[i];
      int f = ch.fixed[i];
      int sc = ch.score[i];
      int ip = ch.initPn[i];
      int id = ch.initDn[i];
      int j = i - 1;
      while (j >= 0 && ch.score[j] < sc) {
        ch.move[j + 1] = ch.move[j];
        ch.threat[j + 1] = ch.threat[j];
        ch.key[j + 1] = ch.key[j];
        ch.fixed[j + 1] = ch.fixed[j];
        ch.score[j + 1] = ch.score[j];
        ch.initPn[j + 1] = ch.initPn[j];
        ch.initDn[j + 1] = ch.initDn[j];
        j--;
      }
      ch.move[j + 1] = m;
      ch.threat[j + 1] = t;
      ch.key[j + 1] = k;
      ch.fixed[j + 1] = f;
      ch.score[j + 1] = sc;
      ch.initPn[j + 1] = ip;
      ch.initDn[j + 1] = id;
    }
  }

  private Children buffer(int depth) {
    if (depth >= childBuffers.length) {
      childBuffers = Arrays.copyOf(childBuffers, depth * 2);
    }
    Children c = childBuffers[depth];
    if (c == null) {
      c = new Children();
      childBuffers[depth] = c;
    }
    return c;
  }

  private int[] mid(State s, int thPn, int thDn, int depth) {
    long startNodes = nodes;
    nodes++;
    long key = key(s);
    int t = terminal();
    if (t != 0) {
      int[] v = t > 0 ? new int[] {0, INF} : new int[] {INF, 0};
      table.put(key, v[0], v[1], 1);
      return v;
    }
    Children ch = buffer(depth);
    generate(s, ch);
    boolean orNode = s.toMove == board.attacker;
    // Child values are read from the table once, then kept here: a later table replacement must
    // not make the loop forget what a child search just returned.
    int[] pnOf = new int[ch.count];
    int[] dnOf = new int[ch.count];
    for (int i = 0; i < ch.count; i++) {
      if (ch.fixed[i] != 0) {
        pnOf[i] = ch.fixed[i] > 0 ? 0 : INF;
        dnOf[i] = ch.fixed[i] > 0 ? INF : 0;
      } else {
        long e = table.get(ch.key[i]);
        pnOf[i] = e == TranspositionTable.MISSING ? ch.initPn[i] : TranspositionTable.pn(e);
        dnOf[i] = e == TranspositionTable.MISSING ? ch.initDn[i] : TranspositionTable.dn(e);
        if ((pnOf[i] == 0 || dnOf[i] == 0)
            && e != TranspositionTable.MISSING
            && table.older(ch.key[i])) {
          koSeen = true;
        }
      }
    }
    int pn = 0;
    int dn = 0;
    while (true) {
      int best = -1;
      int bestValue = INF + 1;
      int second = INF + 1;
      // Weak proof numbers (max plus the count of other open children) instead of plain sums:
      // Go positions transpose a lot and sums count shared subtrees many times over.
      int maxOther = 0;
      int openOther = 0;
      for (int i = 0; i < ch.count; i++) {
        int cp = pnOf[i];
        int cd = dnOf[i];
        int v = orNode ? cp : cd;
        if (v < bestValue) {
          second = bestValue;
          bestValue = v;
          best = i;
        } else if (v < second) {
          second = v;
        }
        int o = orNode ? cd : cp;
        if (o >= INF) {
          maxOther = INF;
        } else if (o > 0) {
          maxOther = Math.max(maxOther, o);
          openOther++;
        }
      }
      int sum = maxOther >= INF ? INF : (int) Math.min(INF - 1, (long) maxOther + openOther - 1);
      if (openOther == 0 && maxOther < INF) {
        sum = 0;
      }
      if (orNode) {
        pn = bestValue;
        dn = sum;
      } else {
        dn = bestValue;
        pn = sum;
      }
      if (pn >= thPn || dn >= thDn || aborted) {
        break;
      }
      if (nodes >= maxNodes || ((nodes & 1023) == 0 && stop.getAsBoolean())) {
        aborted = true;
        break;
      }
      int childThPn;
      int childThDn;
      if (orNode) {
        childThPn = Math.min(thPn, second >= INF ? INF : epsilon(second));
        childThDn = (int) Math.min(INF, (long) thDn - dn + dnOf[best]);
      } else {
        childThDn = Math.min(thDn, second >= INF ? INF : epsilon(second));
        childThPn = (int) Math.min(INF, (long) thPn - pn + pnOf[best]);
      }
      State next = apply(s, ch, best);
      int[] r = mid(next, childThPn, childThDn, depth + 1);
      unapply(ch, best);
      pnOf[best] = r[0];
      dnOf[best] = r[1];
    }
    table.put(key, pn, dn, nodes - startNodes);
    return new int[] {pn, dn};
  }

  /** The 1+ε trick: let the best child work until it is clearly worse than the second best. */
  private static int epsilon(int second) {
    return (int) Math.min(INF, second + 1L + second / 4);
  }

  private State apply(State s, Children ch, int i) {
    int move = ch.move[i];
    byte other = (byte) (3 - s.toMove);
    if (move == PASS) {
      board.pass();
      return new State(other, s.attackerThreats, s.defenderThreats, true);
    }
    board.play(move, s.toMove, ch.threat[i]);
    int a = s.attackerThreats;
    int d = s.defenderThreats;
    if (ch.threat[i]) {
      if (s.toMove == board.attacker) {
        a--;
      } else {
        d--;
      }
    }
    pushPath(positionKey(a, d));
    return new State(other, a, d, false);
  }

  private void unapply(Children ch, int i) {
    if (ch.move[i] != PASS) {
      pathTop--;
    }
    board.undo();
  }

  private void pushPath(long k) {
    if (pathTop == path.length) {
      path = Arrays.copyOf(path, path.length * 2);
    }
    path[pathTop++] = k;
  }

  private boolean onPath(long k) {
    for (int i = 0; i < pathTop; i++) {
      if (path[i] == k) {
        return true;
      }
    }
    return false;
  }

  /** Fills {@code ch} with the legal moves of the side to move, pass last. */
  void generate(State s, Children ch) {
    ch.count = 0;
    byte me = s.toMove;
    byte other = (byte) (3 - me);
    int myThreats = me == board.attacker ? s.attackerThreats : s.defenderThreats;
    int ko = board.koPoint();
    board.relevantPoints(relevant);
    for (int y = 0; y < board.height; y++) {
      for (int x = 0; x < board.width; x++) {
        int p = board.point(x, y);
        if (!relevant[p] || board.isOwnEyeLike(p, me)) {
          continue;
        }
        boolean threat = false;
        if (p == ko) {
          koSeen = true;
          if (myThreats <= 0) {
            continue;
          }
          threat = true;
        }
        int before = moveScoreBefore(p, me);
        if (!board.play(p, me, threat)) {
          continue;
        }
        int a = s.attackerThreats;
        int d = s.defenderThreats;
        if (threat) {
          if (me == board.attacker) {
            a--;
          } else {
            d--;
          }
        }
        if (!onPath(positionKey(a, d))) {
          int n = ch.count++;
          ensure(ch, n);
          ch.move[n] = p;
          ch.threat[n] = threat;
          ch.key[n] = key(new State(other, a, d, false));
          ch.score[n] = before + moveScoreAfter(p, me);
          ch.fixed[n] = board.targetsLeft() == 0 ? 1 : 0;
          ch.initPn[n] = 1;
          ch.initDn[n] = 1;
        }
        board.undo();
      }
    }
    sortByScore(ch);
    // df-pn+ style start values: moves further down the ordering look more expensive for the
    // side choosing among them, so the search tries the likely moves first.
    boolean attackerChooses = me == board.attacker;
    for (int i = 0; i < ch.count; i++) {
      int cost = 1 + i / 3;
      ch.initPn[i] = attackerChooses ? cost : 1;
      ch.initDn[i] = attackerChooses ? 1 : cost;
    }
    // A pass by the side that a double pass would hand the win to the other side only loses:
    // the other side passes back. So the attacker never passes when seki is the defender's, and
    // the defender never passes when seki is the attacker's.
    boolean passLoses = (me == board.attacker) != sekiCountsForAttacker;
    if (passLoses && ch.count > 0) {
      return;
    }
    int n = ch.count++;
    ensure(ch, n);
    ch.move[n] = PASS;
    ch.threat[n] = false;
    ch.score[n] = Integer.MIN_VALUE;
    if (s.afterPass) {
      // Two passes in a row end the fight with the targets still on the board.
      ch.fixed[n] = sekiCountsForAttacker ? 1 : -1;
      ch.key[n] = 0;
    } else {
      board.pass();
      ch.key[n] = key(new State(other, s.attackerThreats, s.defenderThreats, true));
      board.undo();
      ch.fixed[n] = 0;
      ch.initPn[n] = 1;
      ch.initDn[n] = 1;
    }
  }

  private static void ensure(Children ch, int n) {
    if (n >= ch.move.length) {
      int size = ch.move.length * 2;
      ch.move = Arrays.copyOf(ch.move, size);
      ch.threat = Arrays.copyOf(ch.threat, size);
      ch.key = Arrays.copyOf(ch.key, size);
      ch.fixed = Arrays.copyOf(ch.fixed, size);
      ch.score = Arrays.copyOf(ch.score, size);
      ch.initPn = Arrays.copyOf(ch.initPn, size);
      ch.initDn = Arrays.copyOf(ch.initDn, size);
    }
  }

  /**
   * Walks the proven tree from the current board: the winner plays its proven move that needed the
   * least search, the loser the proven reply that took the most search to refute (its toughest
   * resistance). Stops at the end of the proof or after {@code maxPlies}. The board is restored.
   */
  java.util.List<int[]> mainLine(State root, int maxPlies) {
    java.util.List<int[]> line = new java.util.ArrayList<>();
    State s = root;
    int applied = 0;
    java.util.List<Children> used = new java.util.ArrayList<>();
    java.util.List<Integer> usedIndex = new java.util.ArrayList<>();
    pathTop = 0;
    while (line.size() < maxPlies && terminal() == 0) {
      long here = table.get(key(s));
      if (here == TranspositionTable.MISSING) {
        break;
      }
      boolean attackerWins = TranspositionTable.pn(here) == 0;
      if (!attackerWins && TranspositionTable.dn(here) != 0) {
        break;
      }
      Children ch = new Children();
      generate(s, ch);
      boolean winnerToMove = (s.toMove == board.attacker) == attackerWins;
      int pick = -1;
      long pickWork = winnerToMove ? Long.MAX_VALUE : -1;
      for (int i = 0; i < ch.count; i++) {
        int value = ch.fixed[i];
        long work = 0;
        if (value == 0) {
          long e = table.get(ch.key[i]);
          if (e == TranspositionTable.MISSING) {
            continue;
          }
          value = TranspositionTable.pn(e) == 0 ? 1 : TranspositionTable.dn(e) == 0 ? -1 : 0;
          work = table.work(ch.key[i]);
        }
        if (value != (attackerWins ? 1 : -1)) {
          continue;
        }
        if (winnerToMove ? work < pickWork : work > pickWork) {
          pick = i;
          pickWork = work;
        }
      }
      if (pick < 0) {
        break;
      }
      line.add(new int[] {ch.move[pick], ch.threat[pick] ? 1 : 0});
      if (ch.fixed[pick] != 0 && ch.move[pick] == PASS && s.afterPass) {
        break;
      }
      s = apply(s, ch, pick);
      used.add(ch);
      usedIndex.add(pick);
      applied++;
    }
    for (int i = applied - 1; i >= 0; i--) {
      unapply(used.get(i), usedIndex.get(i));
    }
    return line;
  }

  /** Moves of the side to move whose proven result is a win for that side. */
  int[] winningMoves(State s) {
    Children ch = new Children();
    generate(s, ch);
    boolean attackerToMove = s.toMove == board.attacker;
    int[] out = new int[ch.count];
    int n = 0;
    for (int i = 0; i < ch.count; i++) {
      int value = ch.fixed[i];
      if (value == 0) {
        long e = table.get(ch.key[i]);
        if (e != TranspositionTable.MISSING) {
          value = TranspositionTable.pn(e) == 0 ? 1 : TranspositionTable.dn(e) == 0 ? -1 : 0;
        }
      }
      if ((attackerToMove && value > 0) || (!attackerToMove && value < 0)) {
        out[n++] = ch.move[i];
      }
    }
    return Arrays.copyOf(out, n);
  }
}
