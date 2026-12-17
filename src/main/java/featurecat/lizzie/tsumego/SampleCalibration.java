package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Measures the hunt's rules on real problems. XIAO's samples come from 101weiqi's 5D-7D lists, so
 * what the hunt says about them (whether who moves first decides, how many first moves work, how
 * long the main line of key moves is and why it ends, the HumanSL rank, whether a 5-dan's instinct
 * finds the answer) shows how far its thresholds sit from real problems of the level it hunts for.
 * The GPU runs dropped nearly every confirmed problem for a short main line; this tells whether
 * real 5-dan problems would pass that rule at all.
 */
public final class SampleCalibration {
  /** What the hunt makes of one sample. */
  public static final class Row {
    final int index;
    final byte attacker;

    /** "kill" or "live" for the side to move with the fewest working moves; why not otherwise. */
    String goal;

    /** First moves that work when the attacker moves first (to kill), -1 when not searched. */
    int killWorking = -1;

    /** First moves that work when the defender moves first (to live), -1 when not searched. */
    int liveWorking = -1;

    /**
     * Other first moves the hunt counts as answers next to {@link #answer} ({@link
     * TrapHunt#secondAnswers}: read deeper, and a move that only wins a ko does not count against a
     * clean answer), -1 when not searched.
     */
    int secondAnswers = -1;

    int answer = -1;

    /** The raw network's prior for the answer. */
    float prior = -1;

    /** The answer's share of each HumanSL profile's first look, {@link TrapHunt#RANKS} order. */
    float[] shares;

    int humanRank = TrapHunt.NOT_RATED;
    boolean instinctFinds;
    int mainLine;

    /**
     * Moves of the main line that were the only one working at their step ({@link
     * TrapHunt.LineEnd#keys}).
     */
    int keyMoves;

    /** {@link TrapHunt#laterRank} of the main line's later key moves, as {@link #humanRank}. */
    int laterRank = TrapHunt.NOT_RATED;

    String lineEnd = "";
    int readingDepth = -1;

    Row(int index, byte attacker, String goal) {
      this.index = index;
      this.attacker = attacker;
      this.goal = goal;
    }

    static String rankName(int rank) {
      return rank == TrapHunt.NOT_RATED
          ? ""
          : rank == TrapHunt.UNNATURAL
              ? "unnatural"
              : rank >= TrapHunt.RANKS.length ? "none" : TrapHunt.RANKS[rank];
    }

    static final String HEADER =
        "sample,attacker,goal,kill_working,live_working,second_answers,answer,human_rank,"
            + "instinct_5d_finds,"
            + "main_line,key_moves,later_rank,line_end,reading_depth,prior,"
            + String.join(",", shareColumns());

    private static List<String> shareColumns() {
      List<String> out = new ArrayList<>();
      for (String rank : TrapHunt.RANKS) {
        out.add("share_" + rank.substring("rank_".length()));
      }
      return out;
    }

    String csv() {
      String rank = rankName(humanRank);
      List<String> cells = new ArrayList<>();
      cells.add(prior < 0 ? "" : String.format(Locale.ROOT, "%.4f", prior));
      for (int i = 0; i < TrapHunt.RANKS.length; i++) {
        cells.add(shares == null ? "" : String.format(Locale.ROOT, "%.4f", shares[i]));
      }
      return String.join(
          ",",
          Integer.toString(index),
          attacker == TsumegoPosition.BLACK ? "B" : attacker == TsumegoPosition.WHITE ? "W" : "",
          goal,
          Integer.toString(killWorking),
          Integer.toString(liveWorking),
          Integer.toString(secondAnswers),
          answer < 0 ? "" : KataGoJudge.coordinate(answer % SIZE, answer / SIZE, SIZE),
          rank,
          answer < 0 ? "" : Boolean.toString(instinctFinds),
          Integer.toString(mainLine),
          Integer.toString(keyMoves),
          rankName(laterRank),
          lineEnd,
          Integer.toString(readingDepth),
          String.join(",", cells));
    }
  }

  static final int SIZE = TrapHunt.SIZE;

  private final TrapHunt hunt;
  private final int visits;

  public SampleCalibration(TrapHunt hunt, int visits) {
    this.hunt = hunt;
    this.visits = visits;
  }

  /** The defender of a sample: the one colour shut in, or 0 when neither or both are. */
  static byte defender(byte[] board) {
    boolean black = ShapeMiner.shutIn(board, TsumegoPosition.BLACK) != null;
    boolean white = ShapeMiner.shutIn(board, TsumegoPosition.WHITE) != null;
    return black == white ? 0 : black ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
  }

  /**
   * What the hunt makes of sample {@code index}. The lists show no side to move, so both are
   * searched: a problem is the side whose working first move is the only one.
   */
  public Row measure(int index, byte[] board) throws IOException {
    byte defender = defender(board);
    if (defender == 0) {
      return new Row(index, (byte) 0, "no shut-in colour");
    }
    byte attacker = (byte) (3 - defender);
    if (!hunt.unsettled(board, attacker, TsumegoJudge.MARGIN)) {
      return new Row(index, attacker, "settled");
    }
    Row r = new Row(index, attacker, "");
    TrapHunt.Tried kill = hunt.tryMoves(board, attacker, attacker, -1);
    TrapHunt.Tried live = hunt.tryMoves(board, attacker, defender, -1);
    List<Integer> killing = working(kill, true);
    List<Integer> living = working(live, false);
    r.killWorking = killing.size();
    r.liveWorking = living.size();
    boolean toKill = !killing.isEmpty() && (living.isEmpty() || killing.size() <= living.size());
    List<Integer> moves = toKill ? killing : living;
    if (moves.isEmpty()) {
      r.goal = "no working move";
      return r;
    }
    r.goal = toKill ? "kill" : "live";
    byte toPlay = toKill ? attacker : defender;
    r.answer = moves.get(0);
    TrapHunt.Tried tried = toKill ? kill : live;
    r.prior = tried.prior[tried.indexOf(r.answer)];
    r.secondAnswers = hunt.secondAnswers(board, attacker, toKill, r.answer, tried, visits).size();
    r.humanRank = hunt.humanRank(board, attacker, toPlay, r.answer);
    r.shares = hunt.humanShares(board, toPlay, r.answer);
    r.instinctFinds = hunt.instinct(board, attacker, toPlay) == r.answer;
    TrapHunt.LineEnd end = new TrapHunt.LineEnd();
    int[] line = hunt.mainLine(board, attacker, toKill, r.answer, visits, end);
    if (line == null) {
      r.lineEnd = "refuted later";
    } else {
      r.mainLine = line.length;
      r.keyMoves = end.keys.size();
      r.lineEnd = end.reason;
      if (r.humanRank != TrapHunt.NOT_RATED && r.keyMoves > 1) {
        r.laterRank = hunt.laterRank(board, attacker, toPlay, line, end.keys);
      }
    }
    r.readingDepth =
        hunt.readingDepth(board, attacker, toKill, hunt.line(board, attacker, toPlay, r.answer));
    return r;
  }

  /** The tried first moves that work, the most clearly working first. */
  private static List<Integer> working(TrapHunt.Tried t, boolean kill) {
    List<int[]> order = new ArrayList<>();
    for (int i = 0; i < t.moves.length; i++) {
      if (TrapHunt.works(kill, t.life[i])) {
        order.add(new int[] {t.moves[i], i});
      }
    }
    order.sort(
        (a, b) ->
            Double.compare(
                kill ? t.life[a[1]] : -t.life[a[1]], kill ? t.life[b[1]] : -t.life[b[1]]));
    List<Integer> out = new ArrayList<>();
    for (int[] o : order) {
      out.add(o[0]);
    }
    return out;
  }

  /** The median share of the answer in each profile's first look, over rows with an answer. */
  static String medianShares(List<Row> rows) {
    StringBuilder sb = new StringBuilder("median answer share");
    for (int i = 0; i < TrapHunt.RANKS.length; i++) {
      List<Float> v = new ArrayList<>();
      for (Row r : rows) {
        if (r.shares != null) {
          v.add(r.shares[i]);
        }
      }
      if (v.isEmpty()) {
        return sb.append(": no human model").toString();
      }
      v.sort(null);
      sb.append(String.format(Locale.ROOT, " %s %.3f", TrapHunt.RANKS[i], v.get(v.size() / 2)));
    }
    return sb.toString();
  }

  /** Counts over the rows, one line each, for the end of a run. */
  public static List<String> summary(List<Row> rows) {
    Map<String, Integer> goals = new TreeMap<>();
    Map<Integer, Integer> lines = new TreeMap<>();
    Map<Integer, Integer> keys = new TreeMap<>();
    Map<String, Integer> ends = new TreeMap<>();
    Map<String, Integer> ranks = new TreeMap<>();
    int answered = 0;
    int unique = 0;
    int instinct = 0;
    int longEnough = 0;
    int hiddenSomewhere = 0;
    int passes = 0;
    for (Row r : rows) {
      goals.merge(r.goal, 1, Integer::sum);
      if (r.answer < 0) {
        continue;
      }
      answered++;
      int working = r.goal.equals("kill") ? r.killWorking : r.liveWorking;
      boolean alone = r.secondAnswers >= 0 ? r.secondAnswers == 0 : working == 1;
      if (alone) {
        unique++;
      }
      if (r.instinctFinds) {
        instinct++;
      }
      lines.merge(r.mainLine, 1, Integer::sum);
      keys.merge(r.keyMoves, 1, Integer::sum);
      ends.merge(r.lineEnd, 1, Integer::sum);
      String rank = Row.rankName(r.humanRank);
      ranks.merge(rank.isEmpty() ? "not rated" : rank, 1, Integer::sum);
      boolean deep = r.mainLine >= TrapHunt.MIN_MAIN_LINE && r.keyMoves >= TrapHunt.MIN_KEY_MOVES;
      if (deep) {
        longEnough++;
      }
      int fived = TrapHunt.rankIndex(TrapHunt.INSTINCT_PROFILE);
      boolean hidden = !r.instinctFinds || r.laterRank != TrapHunt.NOT_RATED && r.laterRank > fived;
      if (hidden) {
        hiddenSomewhere++;
      }
      if (deep && hidden && alone) {
        passes++;
      }
    }
    List<String> out = new ArrayList<>();
    out.add(String.format(Locale.ROOT, "samples %d: %s", rows.size(), goals));
    out.add(
        String.format(
            Locale.ROOT,
            "with an answer %d: one answer (no second the hunt counts) %d, the 5d instinct finds"
                + " it %d,"
                + " main line of %d+ moves with %d+ key moves %d",
            answered,
            unique,
            instinct,
            TrapHunt.MIN_MAIN_LINE,
            TrapHunt.MIN_KEY_MOVES,
            longEnough));
    out.add(
        String.format(
            Locale.ROOT,
            "a key move the 5d instinct misses %d; one first move, deep enough and such a move %d",
            hiddenSomewhere,
            passes));
    out.add(medianShares(rows));
    out.add("main line lengths " + lines);
    out.add("key moves " + keys);
    out.add("why lines end " + ends);
    out.add("human ranks " + ranks);
    return out;
  }
}
