package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Positions close to the user's own sample problems: a sample as drawn, with one to {@link
 * #MAX_EDITS} small changes inside the defender's room (a stone added, taken away or moved one
 * point). That is XIAO's own way of making a problem: a tsumego-looking shape, then changes until
 * one tesuji is the only answer (the hunt's guided edits do that part). Shapes the miner played
 * anew inside a sample's wall came out sparse, with one-move answers (on the second GPU run 11 of
 * 12 confirmed problems had a main line under five moves, and the one find had five scattered
 * stones); a real problem's shape keeps its density and its long fights. A find whose answer also
 * solves its sample is the sample's own problem, and the hunt drops it ({@link TrapHunt}).
 *
 * <p>Boards are 19x19, row by row, with the corner at the top left.
 */
public final class ShapeRemix {
  static final int SIZE = ShapeMiner.SIZE;

  /** Changes per variant at most. */
  static final int MAX_EDITS = 3;

  /** Variants drawn per wanted position at most (most edits break the enclosure or the shape). */
  static final int TRIES = 8;

  /** Fewest defender stones a variant keeps: a group, not a lone stone. */
  static final int MIN_DEFENDER_STONES = 3;

  /** A sample with exactly one colour shut in, room enough, and its walls closed. */
  public static final class Seed {
    final byte[] stones;
    final byte attacker;

    /** Where the defender reaches: the points the changes may touch. */
    final boolean[] room;

    Seed(byte[] stones, byte attacker, boolean[] room) {
      this.stones = stones;
      this.attacker = attacker;
      this.room = room;
    }
  }

  /**
   * The samples with exactly one colour shut in ({@link ShapeMiner#shutIn}), at least {@code
   * minRoom} empty points inside and the defender visibly shut in ({@link TrapHunt#enclosed}).
   */
  public static List<Seed> seeds(List<byte[]> samples, int minRoom) {
    List<Seed> out = new ArrayList<>();
    for (byte[] b : samples) {
      boolean[] blackRoom = ShapeMiner.shutIn(b, TsumegoPosition.BLACK);
      boolean[] whiteRoom = ShapeMiner.shutIn(b, TsumegoPosition.WHITE);
      if ((blackRoom == null) == (whiteRoom == null)) {
        continue;
      }
      byte defender = blackRoom != null ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
      boolean[] room = blackRoom != null ? blackRoom : whiteRoom;
      if (ShapeMiner.count(b, TsumegoPosition.EMPTY, room) >= minRoom
          && ShapeMiner.count(b, defender, null) >= MIN_DEFENDER_STONES
          && TrapHunt.enclosed(b, defender)) {
        out.add(new Seed(b.clone(), (byte) (3 - defender), room));
      }
    }
    return out;
  }

  private final KataGoJudge engine;
  private final Random random;

  public ShapeRemix(KataGoJudge engine, Random random) {
    this.engine = engine;
    this.random = random;
  }

  /**
   * Up to {@code count} different variants of randomly chosen seeds, those the raw network thinks
   * are unsettled (who moves first decides the defender's fate), each with its sample as origin.
   */
  public List<ShapeMiner.Position> remix(List<Seed> seeds, int count) throws IOException {
    List<byte[]> boards = new ArrayList<>();
    List<Seed> from = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < count * TRIES && boards.size() < count && !seeds.isEmpty(); i++) {
      Seed s = seeds.get(random.nextInt(seeds.size()));
      byte[] b = variant(s, 1 + random.nextInt(MAX_EDITS));
      if (b != null && seen.add(Arrays.toString(b))) {
        boards.add(b);
        from.add(s);
      }
    }
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (int i = 0; i < boards.size(); i++) {
      TsumegoJudge.Problem p =
          new TsumegoJudge.Problem(boards.get(i), SIZE, SIZE, from.get(i).attacker);
      queries.add(TsumegoJudge.query(p, from.get(i).attacker, 1));
      queries.add(TsumegoJudge.query(p, (byte) (3 - from.get(i).attacker), 1));
    }
    List<KataGoJudge.Answer> answers = queries.isEmpty() ? List.of() : engine.ask(queries);
    List<ShapeMiner.Position> out = new ArrayList<>();
    for (int i = 0; i < boards.size(); i++) {
      Seed s = from.get(i);
      TsumegoJudge.Problem p = new TsumegoJudge.Problem(boards.get(i), SIZE, SIZE, s.attacker);
      double attackerFirst = TsumegoJudge.life(p, answers.get(2 * i));
      double defenderFirst = TsumegoJudge.life(p, answers.get(2 * i + 1));
      if (attackerFirst < -ShapeMiner.RAW_MARGIN && defenderFirst > ShapeMiner.RAW_MARGIN) {
        out.add(new ShapeMiner.Position(boards.get(i), s.attacker, s.stones));
      }
    }
    return out;
  }

  /**
   * The seed with {@code edits} changes, or null when one was impossible or the result no longer
   * looks like a problem: the defender must stay shut in, linked ({@link ShapeMiner#compact}) and a
   * group of at least {@link #MIN_DEFENDER_STONES}.
   */
  byte[] variant(Seed s, int edits) {
    byte[] b = s.stones.clone();
    for (int e = 0; e < edits; e++) {
      if (!edit(b, s)) {
        return null;
      }
    }
    byte defender = (byte) (3 - s.attacker);
    if (Arrays.equals(b, s.stones)
        || ShapeMiner.count(b, defender, null) < MIN_DEFENDER_STONES
        || !ShapeMiner.compact(b, defender)
        || !TrapHunt.enclosed(b, defender)) {
      return null;
    }
    return b;
  }

  /** One change: add a stone of either colour next to others, take one away, or move one. */
  private boolean edit(byte[] b, Seed s) {
    switch (random.nextInt(4)) {
      case 0:
        return add(b, s, (byte) (3 - s.attacker));
      case 1:
        return add(b, s, s.attacker);
      case 2:
        {
          int p = pick(stones(b, s));
          if (p < 0) {
            return false;
          }
          b[p] = TsumegoPosition.EMPTY;
          return true;
        }
      default:
        return move(b, s);
    }
  }

  private boolean add(byte[] b, Seed s, byte colour) {
    List<Integer> points = new ArrayList<>();
    for (int p = 0; p < b.length; p++) {
      if (s.room[p] && b[p] == TsumegoPosition.EMPTY && ShapeMiner.touchesStone(b, p)) {
        points.add(p);
      }
    }
    int p = pick(points);
    return p >= 0 && quietly(b, p, colour);
  }

  private boolean move(byte[] b, Seed s) {
    int from = pick(stones(b, s));
    if (from < 0) {
      return false;
    }
    List<Integer> to = new ArrayList<>();
    for (int n : ShapeMiner.neighbours(from)) {
      if (b[n] == TsumegoPosition.EMPTY && (s.room[n] || s.room[from])) {
        to.add(n);
      }
    }
    int p = pick(to);
    if (p < 0) {
      return false;
    }
    byte colour = b[from];
    b[from] = TsumegoPosition.EMPTY;
    if (!quietly(b, p, colour)) {
      b[from] = colour;
      return false;
    }
    return true;
  }

  /**
   * The stones a change may take or move: the defender's, and the attacker's that face the room
   * (inside stones and the wall's inner side; opening the wall is caught by the enclosure check).
   */
  private static List<Integer> stones(byte[] b, Seed s) {
    List<Integer> out = new ArrayList<>();
    for (int p = 0; p < b.length; p++) {
      if (b[p] == TsumegoPosition.EMPTY) {
        continue;
      }
      boolean facesRoom = s.room[p];
      for (int n : ShapeMiner.neighbours(p)) {
        facesRoom |= s.room[n];
      }
      if (facesRoom) {
        out.add(p);
      }
    }
    return out;
  }

  /** Puts a stone that captures nothing and has a liberty; false (board unchanged) otherwise. */
  static boolean quietly(byte[] b, int p, byte colour) {
    byte[] trial = b.clone();
    ShapeMiner.place(trial, p, colour);
    int before = ShapeMiner.count(b, TsumegoPosition.EMPTY, null);
    if (ShapeMiner.count(trial, TsumegoPosition.EMPTY, null) != before - 1) {
      return false;
    }
    b[p] = colour;
    return true;
  }

  private int pick(List<Integer> points) {
    return points.isEmpty() ? -1 : points.get(random.nextInt(points.size()));
  }
}
