package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Judges life and death with KataGo on the whole board, exactly as the problem is drawn: the board
 * is filled only from {@link #MARGIN} empty lines beyond the problem's stones, so the engine sees
 * every hole in the problem's own wall. Used where the exact solver cannot go (shapes of 25 to 66
 * empty points), with batches so that many shapes cost little more than one.
 */
public final class TsumegoJudge {
  /** Empty lines kept between the problem's stones and the filled rest of the board. */
  public static final int MARGIN = 2;

  /** A problem on the whole board: stones (EMPTY, BLACK, WHITE) row by row, and the attacker. */
  public static final class Problem {
    final byte[] stones;
    final int width;
    final int height;
    final byte attacker;
    final int margin;

    /** The side given ko threats in the frame ({@link TsumegoFrame#build}), 0 for none. */
    final byte threatsFor;

    /** How many ko threats {@link #threatsFor} gets at most. */
    final int threats;

    private TsumegoFrame.Framed framed;

    public Problem(byte[] stones, int width, int height, byte attacker) {
      this(stones, width, height, attacker, MARGIN);
    }

    /**
     * A problem whose frame starts {@code margin} empty lines beyond its stones: a wider margin
     * than {@link #MARGIN} checks that the verdict does not depend on where the frame stands.
     */
    public Problem(byte[] stones, int width, int height, byte attacker, int margin) {
      this(stones, width, height, attacker, margin, (byte) 0);
    }

    /**
     * A problem whose frame gives {@code threatsFor} ko threats: then a result counts only if it
     * holds cleanly, not by ko ({@link #life}).
     */
    public Problem(
        byte[] stones, int width, int height, byte attacker, int margin, byte threatsFor) {
      this(stones, width, height, attacker, margin, threatsFor, TsumegoFrame.THREATS);
    }

    /** As {@link #Problem(byte[], int, int, byte, int, byte)} with at most {@code threats}. */
    public Problem(
        byte[] stones,
        int width,
        int height,
        byte attacker,
        int margin,
        byte threatsFor,
        int threats) {
      this.threats = threats;
      this.stones = stones;
      this.width = width;
      this.height = height;
      this.attacker = attacker;
      this.margin = margin;
      this.threatsFor = threatsFor;
    }

    /**
     * The problem as it is saved, judged strictly: the frame {@code margin} lines away so that a
     * gap in the drawn wall lets the defender out, and ko threats for the side the goal is reached
     * against, so that a ko or approach ko does not count as reaching it.
     */
    public static Problem strict(
        byte[] stones, int width, int height, byte attacker, int margin, boolean kill) {
      return strict(stones, width, height, attacker, margin, kill, TsumegoFrame.THREATS);
    }

    /**
     * As {@link #strict(byte[], int, int, byte, int, boolean)} with {@code threats} ko threats: the
     * fewest that make the goal fail tell a ko (one) from an approach ko (more).
     */
    public static Problem strict(
        byte[] stones,
        int width,
        int height,
        byte attacker,
        int margin,
        boolean kill,
        int threats) {
      return new Problem(
          stones,
          width,
          height,
          attacker,
          margin,
          kill ? (byte) (3 - attacker) : attacker,
          threats);
    }

    byte defender() {
      return (byte) (3 - attacker);
    }

    /** The whole board for the engine: the problem, empty margin, then the frame. */
    TsumegoFrame.Framed framed() {
      if (framed == null) {
        framed = TsumegoFrame.build(region(), width, height, attacker, threatsFor, threats);
      }
      return framed;
    }

    /** The problem with {@link TsumegoFrame#OUTSIDE} beyond its stones' box and the margin. */
    byte[] region() {
      int minX = width, minY = height, maxX = -1, maxY = -1;
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          if (stones[y * width + x] != TsumegoPosition.EMPTY) {
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
          }
        }
      }
      byte[] out = new byte[width * height];
      for (int y = 0; y < height; y++) {
        for (int x = 0; x < width; x++) {
          boolean inside =
              x >= minX - margin && x <= maxX + margin && y >= minY - margin && y <= maxY + margin;
          out[y * width + x] = inside ? stones[y * width + x] : TsumegoFrame.OUTSIDE;
        }
      }
      return out;
    }
  }

  /** How the defender fares: +1 surely alive, -1 surely dead (mean ownership of its stones). */
  public static final class Status {
    public final double life;
    public final KataGoJudge.Answer answer;

    Status(double life, KataGoJudge.Answer answer) {
      this.life = life;
      this.answer = answer;
    }

    /** The engine's preferred move, or {@link KataGoJudge#PASS} when it has none. */
    public int bestMove() {
      return answer.moves.isEmpty() ? KataGoJudge.PASS : answer.moves.get(0).point;
    }
  }

  private final KataGoJudge engine;

  public TsumegoJudge(KataGoJudge engine) {
    this.engine = engine;
  }

  /** The defender's status in each problem with {@code toMove} to play, one batch. */
  public List<Status> status(List<Problem> problems, byte toMove, int visits) throws IOException {
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (Problem p : problems) {
      queries.add(query(p, toMove, visits));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    List<Status> out = new ArrayList<>();
    for (int i = 0; i < problems.size(); i++) {
      out.add(new Status(life(problems.get(i), answers.get(i)), answers.get(i)));
    }
    return out;
  }

  /** The defender's status after each first move of {@code toMove} in {@code moves}, one batch. */
  public List<Status> statusAfter(Problem p, byte toMove, int[] moves, int visits)
      throws IOException {
    return statusAfter(p, toMove, new int[0], moves, visits);
  }

  /**
   * The defender's status once {@code line} is played (alternately from {@code toMove}, {@link
   * KataGoJudge#PASS} for a pass), with the search for the side whose turn it then is.
   */
  public Status statusAt(Problem p, byte toMove, int[] line, int visits) throws IOException {
    return statusAt(p, toMove, line, null, visits);
  }

  /** As {@link #statusAt(Problem, byte, int[], int)}, the next move one of {@code only}. */
  public Status statusAt(Problem p, byte toMove, int[] line, int[] only, int visits)
      throws IOException {
    KataGoJudge.Query q = query(p, toMove, visits).after(line);
    if (only != null) {
      q.onlyFirstMoves(only);
    }
    KataGoJudge.Answer a = engine.ask(List.of(q)).get(0);
    return new Status(life(p, a), a);
  }

  /** The defender's status after {@code line} and then each move in {@code moves}, one batch. */
  public List<Status> statusAfter(Problem p, byte toMove, int[] line, int[] moves, int visits)
      throws IOException {
    List<KataGoJudge.Query> queries = new ArrayList<>();
    for (int move : moves) {
      queries.add(query(p, toMove, visits).after(line).onlyFirstMoves(move));
    }
    List<KataGoJudge.Answer> answers = engine.ask(queries);
    List<Status> out = new ArrayList<>();
    for (KataGoJudge.Answer a : answers) {
      out.add(new Status(life(p, a), a));
    }
    return out;
  }

  static KataGoJudge.Query query(Problem p, byte toMove, int visits) {
    TsumegoFrame.Framed f = p.framed();
    return new KataGoJudge.Query(f.stones, p.width, p.height, f.komi, toMove, visits).withPolicy();
  }

  /**
   * Mean ownership of the problem's defender stones, from the defender's side. With ko threats in
   * the frame, a threat block that does not clearly live counts against the side it belongs to: a
   * kill that gives up a block to win a ko is no clean kill, nor is such a life.
   */
  static double life(Problem p, KataGoJudge.Answer a) {
    double sum = 0;
    int n = 0;
    for (int i = 0; i < p.stones.length; i++) {
      if (p.stones[i] == p.defender()) {
        sum += a.ownership[i];
        n++;
      }
    }
    if (n == 0) {
      return 0;
    }
    double mean = sum / n;
    double life = p.defender() == TsumegoPosition.BLACK ? mean : -mean;
    if (p.threatsFor == 0) {
      return life;
    }
    // The blocks belong to the side without threats; their weakest one, from that side.
    byte owner = (byte) (3 - p.threatsFor);
    double weakest = 1;
    for (int[] block : p.framed().threatBlocks) {
      double own = 0;
      for (int q : block) {
        own += a.ownership[q];
      }
      own /= block.length;
      weakest = Math.min(weakest, owner == TsumegoPosition.BLACK ? own : -own);
    }
    return owner == p.defender() ? Math.min(life, weakest) : Math.max(life, -weakest);
  }
}
