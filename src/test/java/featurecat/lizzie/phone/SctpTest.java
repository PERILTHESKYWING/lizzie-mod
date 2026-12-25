package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SctpTest {
  /** A way between both ends that loses packets and mixes up their order; time is a number. */
  private static final class Way {
    final Random random = new Random(7);
    final double lost;
    final Deque<byte[]> toPhone = new ArrayDeque<>();
    final Deque<byte[]> toHome = new ArrayDeque<>();
    final List<String> heard = new ArrayList<>();
    final Sctp home;
    final SctpPhone phone;
    long now;

    Way(double lost) {
      this.lost = lost;
      home = new Sctp(packet -> put(toPhone, packet), heard::add, new SecureRandom());
      phone = new SctpPhone(packet -> put(toHome, packet));
    }

    private void put(Deque<byte[]> way, byte[] packet) {
      if (random.nextDouble() < lost) return;
      if (random.nextDouble() < lost) way.addFirst(packet);
      else way.addLast(packet);
    }

    /** Lets time pass, a hundredth of a second at a time. */
    void run(long millis) {
      for (long end = now + millis; now < end; now += 10) {
        for (int i = 0; i < 40 && !toHome.isEmpty(); i++) home.receive(toHome.poll(), now);
        for (int i = 0; i < 40 && !toPhone.isEmpty(); i++) phone.receive(toPhone.poll());
        home.tick(now);
        if (now % 300 == 0) phone.tick();
      }
    }
  }

  private static String text(int length) {
    StringBuilder text = new StringBuilder();
    while (text.length() < length) text.append(text.length()).append(" \u56f4\u68cb ");
    return text.substring(0, length);
  }

  @Test
  void messagesArriveWholeAndInOrder() {
    Way way = new Way(0);
    way.run(400);
    assertTrue(way.phone.open);
    assertTrue(way.home.isOpen());
    way.phone.send("{\"id\":1}");
    way.phone.send(text(5000));
    way.home.send(text(70_000), way.now);
    way.home.send("after", way.now);
    way.run(2000);
    assertEquals(List.of("{\"id\":1}", text(5000)), way.heard);
    assertEquals(List.of(text(70_000), "after"), way.phone.heard);
    assertFalse(way.home.isBusy());
  }

  @Test
  void nothingIsMissingWhenAFifthOfThePacketsIsLost() {
    Way way = new Way(0.2);
    way.run(3000);
    assertTrue(way.phone.open);
    List<String> asked = new ArrayList<>();
    List<String> answered = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      asked.add(i + text(3000));
      answered.add(i + text(9000));
      way.phone.send(asked.get(i));
      way.home.send(answered.get(i), way.now);
    }
    way.run(60_000);
    assertEquals(asked, way.heard);
    assertEquals(answered, way.phone.heard);
    assertFalse(way.home.isClosed());
  }

  @Test
  void aPhoneThatNeverConfirmsIsGivenUp() {
    Way way = new Way(0);
    way.run(400);
    way.home.send("is anyone there", way.now);
    for (int i = 0; i < 4000 && !way.home.isClosed(); i++) way.home.tick(way.now += 10);
    assertTrue(way.home.isClosed());
  }

  @Test
  void aPacketOfSomeoneElseChangesNothing() {
    Way way = new Way(0);
    way.run(400);
    List<byte[]> strange = new ArrayList<>();
    SctpPhone other = new SctpPhone(strange::add);
    other.send("hello");
    other.tick();
    byte[] broken = strange.get(0).clone();
    broken[broken.length - 1] ^= 1;
    way.home.receive(broken, way.now);
    way.home.receive(new byte[] {1, 2, 3}, way.now);
    way.phone.send("still here");
    way.run(100);
    assertEquals(List.of("still here"), way.heard);
  }
}
