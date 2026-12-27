package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MeetingPointsTest {
  private final FakeBroker broker = new FakeBroker();
  private final BlockingQueue<byte[]> phone = new LinkedBlockingQueue<>();
  private final BlockingQueue<byte[]> computer = new LinkedBlockingQueue<>();
  private MeetingPoints points;
  private MeetingPoints other;

  @AfterEach
  void close() {
    if (points != null) points.close();
    if (other != null) other.close();
    broker.close();
  }

  private static void until(BooleanSupplier done) throws InterruptedException {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (!done.getAsBoolean()) {
      assertTrue(System.nanoTime() < end, "waited in vain");
      Thread.sleep(5);
    }
  }

  private void open() throws InterruptedException {
    points =
        broker.meetings(
            "home",
            (at, note) -> {
              computer.add(note);
              at.leave("phone/c", new byte[] {(byte) (note[0] + 1)});
            },
            () -> {});
    until(points::isOpen);
  }

  @Test
  void aNoteArrivesAndSoDoesTheAnswer() throws Exception {
    open();
    other = broker.meetings("phone", (at, note) -> phone.add(note), () -> {});
    until(other::isOpen);
    broker.leave("home/c", new byte[] {4});
    assertArrayEquals(new byte[] {4}, computer.poll(20, TimeUnit.SECONDS));
    assertArrayEquals(new byte[] {5}, phone.poll(20, TimeUnit.SECONDS));
  }

  @Test
  void theLastWordsBeforeClosingArrive() throws Exception {
    List<Meeting> met = new CopyOnWriteArrayList<>();
    points = broker.meetings("home", (at, note) -> met.add(at), () -> {});
    other = broker.meetings("phone", (at, note) -> phone.add(note), () -> {});
    until(() -> points.isOpen() && other.isOpen());
    broker.leave("home/c", new byte[] {4});
    until(() -> !met.isEmpty());
    met.get(0).leave("phone/c", new byte[] {9});
    points.close();
    assertArrayEquals(new byte[] {9}, phone.poll(20, TimeUnit.SECONDS));
  }

  @Test
  void itComesBackAfterEveryLoss() throws Exception {
    open();
    int hellos = broker.hellos;
    broker.hangUp();
    until(() -> broker.hellos > hellos && points.isOpen());
    points.again();
    until(() -> broker.hellos > hellos + 1 && points.isOpen());
    broker.leave("home/c", new byte[] {1});
    assertArrayEquals(new byte[] {1}, computer.poll(20, TimeUnit.SECONDS));
  }

  @Test
  void aSilentConnectionIsGivenUp() throws Exception {
    open();
    int hellos = broker.hellos;
    broker.silent = true;
    until(() -> !points.isOpen());
    broker.silent = false;
    until(points::isOpen);
    assertTrue(broker.hellos > hellos);
  }

  @Test
  void whereNobodyLetsUsInItTriesAgainLater() throws Exception {
    broker.closed = true;
    points = broker.meetings("home", (at, note) -> computer.add(note), () -> {});
    until(() -> broker.hellos > 2);
    assertFalse(points.isOpen());
    broker.closed = false;
    until(points::isOpen);
    points.close();
    int hellos = broker.hellos;
    until(() -> broker.getConnections().isEmpty());
    assertEquals(hellos, broker.hellos);
  }
}
