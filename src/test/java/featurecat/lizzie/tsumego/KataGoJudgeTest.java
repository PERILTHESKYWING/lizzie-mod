package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class KataGoJudgeTest {
  /** Answers each query with its komi as the win rate, in random order, and counts what waits. */
  private static final class Shuffling implements KataGoJudge.Link {
    private final List<String> replies = new ArrayList<>();
    private final Random random = new Random(7);
    int waiting;
    int mostWaiting;
    int sent;

    @Override
    public synchronized void send(String line) {
      JSONObject q = new JSONObject(line);
      replies.add(
          new JSONObject()
              .put("id", q.getString("id"))
              .put("rootInfo", new JSONObject().put("winrate", q.getDouble("komi")))
              .toString());
      waiting++;
      sent++;
      mostWaiting = Math.max(mostWaiting, waiting);
      notifyAll();
    }

    @Override
    public synchronized String receive() throws IOException {
      while (replies.isEmpty()) {
        try {
          wait();
        } catch (InterruptedException e) {
          throw new IOException(e);
        }
      }
      waiting--;
      return replies.remove(random.nextInt(replies.size()));
    }

    @Override
    public void close() {}
  }

  @Test
  @Timeout(30)
  void callersAskingAtOnceEachGetTheirOwnAnswers() throws Exception {
    Shuffling link = new Shuffling();
    KataGoJudge judge = new KataGoJudge(link);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    List<Future<List<KataGoJudge.Answer>>> results = new ArrayList<>();
    for (int t = 0; t < 4; t++) {
      List<KataGoJudge.Query> queries = new ArrayList<>();
      for (int i = 0; i < 50; i++) {
        queries.add(new KataGoJudge.Query(new byte[19 * 19], 19, 19, t * 100 + i, (byte) 1, 1));
      }
      results.add(pool.submit(() -> judge.ask(queries)));
    }
    for (int t = 0; t < 4; t++) {
      List<KataGoJudge.Answer> answers = results.get(t).get();
      assertEquals(50, answers.size());
      for (int i = 0; i < 50; i++) {
        assertEquals(t * 100 + i, answers.get(i).blackWinrate, 1e-9);
      }
    }
    pool.shutdown();
    assertTrue(
        link.mostWaiting <= KataGoJudge.IN_FLIGHT,
        "at most " + KataGoJudge.IN_FLIGHT + " queries in the engine, was " + link.mostWaiting);
  }

  @Test
  @Timeout(30)
  void aQuestionAskedBeforeIsAnsweredWithoutTheEngine() throws Exception {
    Shuffling link = new Shuffling();
    KataGoJudge judge = new KataGoJudge(link);
    KataGoJudge.Query q = new KataGoJudge.Query(new byte[19 * 19], 19, 19, 7, (byte) 1, 100);
    KataGoJudge.Query same = new KataGoJudge.Query(new byte[19 * 19], 19, 19, 7, (byte) 1, 100);
    KataGoJudge.Query deeper = new KataGoJudge.Query(new byte[19 * 19], 19, 19, 7, (byte) 1, 400);
    judge.ask(List.of(q));
    assertEquals(1, link.sent);
    assertEquals(7, judge.ask(List.of(same)).get(0).blackWinrate, 1e-9);
    assertEquals(1, link.sent, "the same search is not asked again");
    assertEquals(1, judge.cacheHits());
    judge.ask(List.of(deeper));
    assertEquals(2, link.sent, "more visits are a different search");
  }
}
