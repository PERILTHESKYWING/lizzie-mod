package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class GameEngineTest {
  /** An engine whose answers the test writes. */
  private static final class Scripted implements GameEngine.Link {
    static final String GONE = "\u0000gone";
    final List<String> sent = new ArrayList<>();
    final BlockingQueue<String> out = new LinkedBlockingQueue<>();

    @Override
    public void send(String line) {
      sent.add(line);
    }

    @Override
    public String receive() throws IOException {
      try {
        String line = out.take();
        return line.equals(GONE) ? null : line;
      } catch (InterruptedException e) {
        throw new IOException(e);
      }
    }

    @Override
    public String lastWords() {
      return "CUDA error";
    }

    @Override
    public void close() {
      out.add(GONE);
    }

    void answer(String id, int turn) {
      out.add(new JSONObject().put("id", id).put("turnNumber", turn).toString());
    }
  }

  @Test
  void gamesInTheEngineAtOnceEachGetTheirOwnAnswers() throws IOException {
    Scripted link = new Scripted();
    GameEngine engine = new GameEngine(link);
    Future<JSONObject[]> a = engine.submit(new JSONObject(), 1);
    Future<JSONObject[]> b = engine.submit(new JSONObject(), 2);
    assertEquals(2, link.sent.size()); // both sent before any answer came

    link.answer("r1", 2);
    link.answer("r0", 1);
    link.out.add("not json");
    link.out.add("{\"id\":\"r1\",\"warning\":\"unused field\"}");
    link.answer("r1", 0);
    link.answer("r0", 0);
    link.answer("r1", 1);

    JSONObject[] first = GameEngine.await(a);
    JSONObject[] second = GameEngine.await(b);
    assertEquals(2, first.length);
    assertEquals(3, second.length);
    for (int t = 0; t < first.length; t++) assertEquals("r0", first[t].getString("id"));
    for (int t = 0; t < second.length; t++) assertEquals(t, second[t].getInt("turnNumber"));
    engine.close();
  }

  @Test
  void everyTurnThatComesInIsTold() throws IOException {
    Scripted link = new Scripted();
    GameEngine engine = new GameEngine(link);
    java.util.concurrent.atomic.AtomicInteger told =
        new java.util.concurrent.atomic.AtomicInteger();
    Future<JSONObject[]> a = engine.submit(new JSONObject(), 1, told::incrementAndGet);
    link.answer("r0", 1);
    link.answer("r0", 1); // the same turn again
    link.out.add("{\"id\":\"r0\",\"warning\":\"unused field\"}");
    link.answer("r0", 0);
    GameEngine.await(a);
    assertEquals(2, told.get());
    engine.close();
  }

  @Test
  void aRefusedGameFailsAloneAndAnEngineThatStopsFailsEveryGameStillWaiting() throws IOException {
    Scripted link = new Scripted();
    GameEngine engine = new GameEngine(link);
    Future<JSONObject[]> a = engine.submit(new JSONObject(), 0);
    Future<JSONObject[]> b = engine.submit(new JSONObject(), 0);
    Future<JSONObject[]> c = engine.submit(new JSONObject(), 0);

    link.out.add(new JSONObject().put("id", "r1").put("error", "Illegal move").toString());
    assertThrows(GameEngine.Rejected.class, () -> GameEngine.await(b));

    link.close();
    IOException stopped = assertThrows(IOException.class, () -> GameEngine.await(a));
    assertTrue(stopped.getMessage().contains("CUDA error"), stopped.getMessage());
    assertThrows(IOException.class, () -> GameEngine.await(c));
    assertThrows(IOException.class, () -> engine.submit(new JSONObject(), 0));
  }
}
