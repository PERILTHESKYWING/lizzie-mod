package featurecat.lizzie.tsumego;

import static featurecat.lizzie.tsumego.TrapHunt.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The reading after a problem's first move, for {@link TrapHunt}: the answer's main line, move by
 * move, and the edits that make a line too shallow deeper ({@link #deepen}).
 */
final class MainLines {
  private final TrapHunt hunt;
  private final TsumegoJudge judge;
  private final TrapHunt.Settings settings;
  private final Random random;

  MainLines(TrapHunt hunt, TsumegoJudge judge, TrapHunt.Settings settings, Random random) {
    this.hunt = hunt;
    this.judge = judge;
    this.settings = settings;
    this.random = random;
  }

  /** See {@link TrapHunt#mainLine(byte[], byte, boolean, int, int)}. */
  int[] mainLine(byte[] stones, byte attacker, boolean kill, int answer, int visits, LineEnd end)
      throws IOException {
    byte toPlay = kill ? attacker : (byte) (3 - attacker);
    TsumegoJudge.Problem p = problem(stones, attacker);
    byte[] region = p.region();
    int[] box = box(stones);
    List<Integer> line = new ArrayList<>(List.of(answer));
    byte[] board = stones.clone();
    ShapeMiner.place(board, answer, toPlay);
    while (line.size() + 2 <= MAX_LINE) {
      // The reply is searched among the problem's own points: with the group lost, the engine
      // would rather play the biggest move elsewhere than resist.
      byte[] now = current(region, board);
      int[] local = empties(now);
      end.at = ints(line);
      if (local.length == 0) {
        end.reason = LineEnd.LEFT;
        break;
      }
      int reply = judge.statusAt(p, toPlay, ints(line), local, visits).bestMove();
      if (reply < 0 || board[reply] != TsumegoPosition.EMPTY || !near(box, reply)) {
        end.reason = LineEnd.LEFT;
        break;
      }
      line.add(reply);
      end.at = ints(line);
      int[] passed = ints(line, KataGoJudge.PASS);
      if (works(kill, judge.statusAt(p, toPlay, passed, visits).life)) {
        // The reply changes nothing: the problem was over with the solver's last move.
        line.remove(line.size() - 1);
        end.reason = LineEnd.OVER;
        break;
      }
      ShapeMiner.place(board, reply, (byte) (3 - toPlay));
      TsumegoJudge.Status root = judge.statusAt(p, toPlay, ints(line), visits);
      Set<Integer> set = new LinkedHashSet<>();
      if (root.bestMove() >= 0 && board[root.bestMove()] == TsumegoPosition.EMPTY) {
        set.add(root.bestMove());
      }
      now = current(region, board);
      for (int move : topMoves(now, root.answer.policy, settings.candidates)) {
        set.add(move);
      }
      int[] moves = set.stream().mapToInt(Integer::intValue).toArray();
      List<TsumegoJudge.Status> after =
          new ArrayList<>(judge.statusAfter(p, toPlay, ints(line), moves, visits));
      settleLine(p, toPlay, ints(line), moves, after, kill, visits * LINE_SETTLE_FACTOR);
      int only = -1;
      int working = 0;
      boolean unclear = false;
      for (int i = 0; i < moves.length; i++) {
        if (works(kill, after.get(i).life)) {
          working++;
          only = moves[i];
        } else if (!fails(kill, after.get(i).life)) {
          unclear = true;
        }
      }
      if (working == 0 && !unclear) {
        return null;
      }
      if (working == 0) {
        line.remove(line.size() - 1);
        end.reason = LineEnd.UNCLEAR;
        end.choice = byPolicy(moves, after, kill, root.answer.policy);
        break;
      }
      if (working == 1 && !unclear) {
        end.keys.add(line.size());
      } else {
        // A choice: on XIAO's real problems the line stopped here at the second move more often
        // than not (another order, a second way to capture). It goes on with the engine's move.
        if (end.choiceAt.length == 0) {
          end.choiceAt = ints(line);
          end.firstChoice = byPolicy(moves, after, kill, root.answer.policy);
        }
        only = -1;
        for (int i = 0; i < moves.length && only < 0; i++) {
          if (works(kill, after.get(i).life)) {
            only = moves[i];
          }
        }
      }
      line.add(only);
      ShapeMiner.place(board, only, toPlay);
    }
    return ints(line);
  }

  /**
   * XIAO's own method (change the shape until the tesuji is the only answer) at the step where the
   * main line ended too soon: because the solver could choose between moves there, or because the
   * answer settled everything and the reply needed no answer. Each edit adds a stone for the other
   * side or takes one of the solver's away, where the line ended, so that one choice fails or the
   * reply becomes a threat. An edit is kept when the shape stays shut in and unsettled, the answer
   * still works and is still the only first move, and the main line grows; edits go on until the
   * line is long enough or none helps. Null when no edit made the line longer. On the GPU runs the
   * short line stopped nearly every confirmed problem (24 of 26, then 11 of 12, then 5 of 5).
   */
  Deepened deepen(byte[] stones, byte attacker, boolean kill, int answer, int[] main, LineEnd end)
      throws IOException {
    int visits = settings.visits * CONFIRM_FACTOR;
    byte defender = (byte) (3 - attacker);
    byte toPlay = kill ? attacker : defender;
    byte adds = kill ? defender : attacker;
    byte removes = kill ? attacker : defender;
    Deepened best = null;
    List<String> names = new ArrayList<>();
    byte[] now = stones;
    int[] line = main;
    LineEnd stop = end;
    for (int round = 0; round < settings.editRounds && !deepEnough(line, stop); round++) {
      Deepened grown = null;
      int triedEdits = 0;
      for (int q : deepenPoints(now, attacker, toPlay, stop, removes, visits)) {
        if (triedEdits >= settings.editsPerRound) {
          break;
        }
        byte[] e = now.clone();
        String name;
        if (now[q] == TsumegoPosition.EMPTY) {
          ShapeMiner.place(e, q, adds);
          if (e[q] != adds) {
            continue;
          }
          name = "+" + (adds == TsumegoPosition.BLACK ? "B" : "W") + "@" + q;
        } else if (now[q] == removes) {
          e[q] = TsumegoPosition.EMPTY;
          name = "-@" + q;
        } else {
          continue;
        }
        if (e[answer] != TsumegoPosition.EMPTY
            || !enclosed(e, defender)
            || !ShapeMiner.compact(e, defender)) {
          continue;
        }
        triedEdits++;
        if (!hunt.unsettled(e, attacker, TsumegoJudge.MARGIN)) {
          continue;
        }
        Tried t = hunt.tryMoves(e, attacker, toPlay, answer);
        int a = t.indexOf(answer);
        if (a < 0
            || !works(kill, t.life[a])
            || !hunt.secondAnswers(e, attacker, kill, answer, t, settings.visits).isEmpty()) {
          continue;
        }
        LineEnd after = new LineEnd();
        int[] longer = mainLine(e, attacker, kill, answer, visits, after);
        if (longer != null && deeper(longer, after, line, stop)) {
          List<String> all = new ArrayList<>(names);
          all.add(name);
          grown = new Deepened(e, longer, after, all);
          break;
        }
      }
      if (grown == null) {
        break;
      }
      best = grown;
      names = grown.names;
      now = grown.stones;
      line = grown.main;
      stop = grown.end;
    }
    return best;
  }

  /**
   * Where {@link #deepen} tries an edit: with a choice, first where the other choice's line needs a
   * point that the kept one's does not (as {@link TrapHunt#removeAlternative} does for the first
   * move; the least likely choice is kept, the harder problem); then next to the line's last moves.
   * Points of the line itself stay open.
   */
  private List<Integer> deepenPoints(
      byte[] stones, byte attacker, byte toPlay, LineEnd stop, byte removes, int visits)
      throws IOException {
    // The first step with a choice makes the next key move; with none, where the line ended.
    boolean choice = stop.firstChoice.length >= 2;
    int[] at = choice ? stop.choiceAt : stop.at;
    if (!choice && !stop.reason.equals(LineEnd.OVER) || at.length == 0) {
      return List.of();
    }
    Set<Integer> line = new LinkedHashSet<>();
    for (int q : at) {
      line.add(q);
    }
    Set<Integer> guided = new LinkedHashSet<>();
    if (choice) {
      int keep = stop.firstChoice[0];
      int other = stop.firstChoice[1];
      line.add(keep);
      line.add(other);
      List<TsumegoJudge.Status> lines =
          judge.statusAfter(problem(stones, attacker), toPlay, at, new int[] {other, keep}, visits);
      Set<Integer> kept = new LinkedHashSet<>(pv(lines.get(1), keep));
      for (int q : pv(lines.get(0), other)) {
        if (kept.contains(q)) {
          continue;
        }
        guided.add(q);
        for (int n : ShapeMiner.neighbours(q)) {
          if (stones[n] == removes && !kept.contains(n)) {
            guided.add(n);
          }
        }
      }
    }
    // Stones added next to the line come before stones taken away: taking one away opens the wall.
    List<Integer> next = new ArrayList<>();
    List<Integer> away = new ArrayList<>();
    int last = at[at.length - 1];
    int before = at.length > 1 ? at[at.length - 2] : last;
    for (int q = 0; q < stones.length; q++) {
      int d = Math.min(distance(q, last), distance(q, before));
      if (guided.contains(q)) {
        continue;
      }
      if (stones[q] == TsumegoPosition.EMPTY && d <= 1) {
        next.add(q);
      } else if (stones[q] == removes && d <= 2) {
        away.add(q);
      }
    }
    Collections.shuffle(next, random);
    Collections.shuffle(away, random);
    List<Integer> points = new ArrayList<>(guided);
    points.addAll(next);
    points.addAll(away);
    points.removeIf(line::contains);
    return points;
  }

  /** How many times the main line's visits a move it found unclear is searched again with. */
  static final int LINE_SETTLE_FACTOR = 2;

  /**
   * Searches again, with {@code visits}, the moves of a main-line step that the first search left
   * between working and failing, as {@link TrapHunt#settle} does for first moves. On real 5D-7D
   * problems (XIAO's samples) most main lines ended at their first reply on such an unclear move.
   */
  private void settleLine(
      TsumegoJudge.Problem p,
      byte toPlay,
      int[] line,
      int[] moves,
      List<TsumegoJudge.Status> after,
      boolean kill,
      int visits)
      throws IOException {
    List<Integer> unclear = new ArrayList<>();
    for (int i = 0; i < moves.length; i++) {
      if (!works(kill, after.get(i).life) && !fails(kill, after.get(i).life)) {
        unclear.add(i);
      }
    }
    if (unclear.isEmpty()) {
      return;
    }
    int[] again = new int[unclear.size()];
    for (int i = 0; i < again.length; i++) {
      again[i] = moves[unclear.get(i)];
    }
    List<TsumegoJudge.Status> deeper = judge.statusAfter(p, toPlay, line, again, visits);
    for (int i = 0; i < again.length; i++) {
      after.set(unclear.get(i), deeper.get(i));
    }
  }

  /** The moves that work after {@code after}, the least likely by {@code policy} first. */
  private static int[] byPolicy(
      int[] moves, List<TsumegoJudge.Status> after, boolean kill, float[] policy) {
    List<Integer> working = new ArrayList<>();
    for (int i = 0; i < moves.length; i++) {
      if (works(kill, after.get(i).life)) {
        working.add(moves[i]);
      }
    }
    if (policy != null) {
      working.sort(Comparator.comparingDouble(q -> policy[q]));
    }
    return working.stream().mapToInt(Integer::intValue).toArray();
  }
}
