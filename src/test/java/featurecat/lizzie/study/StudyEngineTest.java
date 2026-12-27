package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class StudyEngineTest {
  private static final StudyQuery QUERY = StudyQueryTest.game("Q16");

  @Test
  void startsAtTheFirstQuestionAndNumbersEachOne() {
    FakeEngine link = new FakeEngine(q -> FakeEngine.lead(3));
    AtomicInteger starts = new AtomicInteger();
    try (StudyEngine engine =
        new StudyEngine(
            () -> {
              starts.incrementAndGet();
              return link;
            })) {
      assertEquals(0, starts.get());
      StudyEngine.Job job = new StudyEngine.Job();
      assertEquals(3, engine.ask(QUERY, job).join().lead());
      engine.ask(QUERY, job).join();
      assertEquals(1, starts.get());
      assertEquals(2, link.asked.stream().map(q -> q.getString("id")).distinct().count());
    }
    assertTrue(link.closed);
  }

  @Test
  void aCancelledJobGetsNoAnswerAndIsNoFailure() throws Exception {
    CountDownLatch asked = new CountDownLatch(1);
    CountDownLatch go = new CountDownLatch(1);
    FakeEngine link =
        new FakeEngine(
            q -> {
              asked.countDown();
              try {
                go.await(10, TimeUnit.SECONDS);
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
              return FakeEngine.lead(1);
            });
    try (StudyEngine engine = new StudyEngine(() -> link)) {
      StudyEngine.Job job = new StudyEngine.Job();
      var answer = engine.ask(QUERY, job);
      assertTrue(asked.await(10, TimeUnit.SECONDS));
      job.cancel();
      go.countDown();
      Throwable failure = assertThrows(RuntimeException.class, answer::join);
      assertTrue(GameStudy.isCancelled(failure));
    }
  }

  @Test
  void passesOnWhatTheEngineRefuses() {
    try (StudyEngine engine =
        new StudyEngine(() -> new FakeEngine(q -> new JSONObject().put("error", "no such move")))) {
      Throwable failure =
          assertThrows(
              CompletionException.class, () -> engine.ask(QUERY, new StudyEngine.Job()).join());
      assertTrue(failure.getCause().getMessage().contains("no such move"));
      assertFalse(GameStudy.isCancelled(failure));
    }
  }

  @Test
  void aFailedStartIsTriedAgainAtTheNextQuestion() {
    List<String> starts = new ArrayList<>();
    try (StudyEngine engine =
        new StudyEngine(
            () -> {
              starts.add("start");
              if (starts.size() == 1) throw new java.io.IOException("no engine");
              return new FakeEngine(q -> FakeEngine.lead(2));
            })) {
      StudyEngine.Job job = new StudyEngine.Job();
      assertThrows(CompletionException.class, () -> engine.ask(QUERY, job).join());
      assertEquals(2, engine.ask(QUERY, job).join().lead());
    }
  }

  @Test
  void stopsWhenNobodyAsksAndStartsAgain() throws Exception {
    CountDownLatch closed = new CountDownLatch(1);
    AtomicInteger starts = new AtomicInteger();
    StudyEngine.Starter starter =
        () -> {
          starts.incrementAndGet();
          return new StudyEngine.Link() {
            @Override
            public JSONObject request(JSONObject query, Duration timeout) {
              return FakeEngine.lead(0);
            }

            @Override
            public void close() {
              closed.countDown();
            }
          };
        };
    try (StudyEngine engine = new StudyEngine(starter, Duration.ofMillis(20))) {
      StudyEngine.Job job = new StudyEngine.Job();
      engine.ask(QUERY, job).join();
      assertTrue(closed.await(10, TimeUnit.SECONDS));
      engine.ask(QUERY, job).join();
      assertEquals(2, starts.get());
    }
  }

  @Test
  void anEngineThatNeverAnswersIsReplacedAtTheNextQuestion() {
    List<String> events = Collections.synchronizedList(new ArrayList<>());
    StudyEngine.Starter starter =
        () -> {
          int number = (int) events.stream().filter("start"::equals).count();
          events.add("start");
          return link(
              () -> {
                if (number == 0) throw new TimeoutException("no answer");
                return FakeEngine.lead(4);
              },
              () -> events.add("close"));
        };
    try (StudyEngine engine = new StudyEngine(starter)) {
      StudyEngine.Job job = new StudyEngine.Job();
      assertThrows(CompletionException.class, () -> engine.ask(QUERY, job).join());
      assertEquals(List.of("start", "close"), events);
      assertEquals(4, engine.ask(QUERY, job).join().lead());
      assertEquals(List.of("start", "close", "start"), events);
    }
  }

  @Test
  void anEngineThatIsOnlyBusyIsKept() throws Exception {
    AtomicInteger starts = new AtomicInteger();
    AtomicInteger asked = new AtomicInteger();
    CountDownLatch waits = new CountDownLatch(1);
    CountDownLatch late = new CountDownLatch(1);
    StudyEngine.Starter starter =
        () -> {
          starts.incrementAndGet();
          return link(
              () -> {
                if (asked.getAndIncrement() > 0) return FakeEngine.lead(4);
                waits.countDown();
                late.await(10, TimeUnit.SECONDS);
                throw new TimeoutException("too much to do");
              },
              () -> {});
        };
    try (StudyEngine engine = new StudyEngine(starter)) {
      StudyEngine.Job job = new StudyEngine.Job();
      var slow = engine.ask(QUERY, job);
      assertTrue(waits.await(10, TimeUnit.SECONDS));
      engine.ask(QUERY, job).join();
      late.countDown();
      assertThrows(CompletionException.class, slow::join);
      engine.ask(QUERY, job).join();
      assertEquals(1, starts.get());
    }
  }

  private static StudyEngine.Link link(Callable<JSONObject> answers, Runnable closing) {
    return new StudyEngine.Link() {
      @Override
      public JSONObject request(JSONObject query, Duration timeout) throws Exception {
        return answers.call();
      }

      @Override
      public void close() {
        closing.run();
      }
    };
  }

  @Test
  void restartingUsesANewEngineAtTheNextQuestion() {
    List<FakeEngine> links = new ArrayList<>();
    try (StudyEngine engine =
        new StudyEngine(
            () -> {
              links.add(new FakeEngine(q -> FakeEngine.lead(links.size())));
              return links.get(links.size() - 1);
            })) {
      StudyEngine.Job job = new StudyEngine.Job();
      engine.ask(QUERY, job).join();
      engine.restart();
      assertTrue(links.get(0).closed);
      engine.ask(QUERY, job).join();
      assertEquals(2, links.size());
      assertTrue(engine.isRunning());
    }
  }
}
