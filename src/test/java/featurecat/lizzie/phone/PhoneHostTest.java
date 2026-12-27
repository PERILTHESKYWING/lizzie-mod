package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.phone.PhoneHost.Away;
import featurecat.lizzie.phone.PhoneHost.State;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PhoneHostTest {
  private static final class Vault implements PhoneHost.Vault {
    volatile String kept;
    volatile boolean locked;

    @Override
    public String read() throws IOException {
      if (locked) throw new IOException("locked");
      return kept;
    }

    @Override
    public void write(String identity) throws IOException {
      if (locked) throw new IOException("locked");
      kept = identity;
    }
  }

  private static final class Router implements Door {
    final List<String> done = new CopyOnWriteArrayList<>();
    volatile String front = "81.2.69.7";
    volatile boolean refuses;

    @Override
    public void open(int port) throws IOException {
      if (refuses) throw new IOException("no");
      done.add("open");
    }

    @Override
    public void close(int port) {
      done.add("close");
    }

    @Override
    public InetAddress address() throws IOException {
      return InetAddress.getByName(front);
    }
  }

  private final Vault vault = new Vault();
  private final Router router = new Router();
  private final AtomicLong clock = new AtomicLong(1_000_000);
  private final List<PhoneHost> hosts = new ArrayList<>();
  private volatile List<InetAddress> network = List.of(address("192.168.1.20"));
  private volatile Door.Finder doors = self -> router;
  private volatile Supplier<JSONObject> about;
  private MeetingPoints.Opener meetings = MeetingPoints::none;

  private static InetAddress address(String name) {
    try {
      return InetAddress.getByName(name);
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  private PhoneHost host(int port) {
    PhoneHost host =
        new PhoneHost(
            vault,
            port,
            about -> {
              this.about = about;
              return (question, phone) -> {};
            },
            () -> network,
            self -> doors.find(self),
            meetings,
            this::changed,
            clock::get);
    hosts.add(host);
    return host;
  }

  private synchronized void changed() {
    notifyAll();
  }

  private synchronized State await(PhoneHost host, Predicate<State> wanted) throws Exception {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (!wanted.test(host.state())) {
      long left = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime());
      assertTrue(left > 0, () -> "still " + host.state());
      wait(Math.min(left, 50)); // the state may change between the test and the wait
    }
    return host.state();
  }

  @AfterEach
  void close() {
    hosts.forEach(PhoneHost::close);
  }

  private static int addresses(String code) {
    return Base64.getUrlDecoder().decode(code)[51];
  }

  @Test
  void theCodeLeadsInFromOutsideOnceTheRouterAgreed() throws Exception {
    PhoneHost host = host(0);
    host.turn(true, true);
    State state = await(host, s -> s.away() == Away.WORKS);
    assertEquals(2, addresses(state.code()));
    assertTrue(state.lasting());
    assertEquals(
        List.of("192.168.1.20", "81.2.69.7"), about.get().getJSONArray("addresses").toList());
    about.get().put("id", 7);
    assertFalse(about.get().has("id"), "every phone gets a copy of its own");
    host.turn(false, true);
    state = await(host, s -> !s.on());
    assertNull(state.code());
    assertEquals(List.of("open", "close"), router.done);
  }

  @Test
  void theWindowHearsWhyThereIsNoWayInFromOutside() throws Exception {
    router.front = "100.70.1.1";
    PhoneHost shared = host(0);
    shared.turn(true, true);
    assertEquals(1, addresses(await(shared, s -> s.away() == Away.SHARED).code()));

    router.front = "81.2.69.7";
    router.refuses = true;
    PhoneHost refused = host(0);
    refused.turn(true, true);
    assertEquals(1, addresses(await(refused, s -> s.away() == Away.NO_DOOR).code()));

    network = List.of(address("192.168.1.20"), address("100.101.102.103"));
    PhoneHost tailnet = host(0);
    tailnet.turn(true, true);
    assertEquals(2, addresses(await(tailnet, s -> s.away() == Away.TAILNET).code()));
    assertTrue(router.done.isEmpty());
  }

  @Test
  void noDoorIsNeededWhereThePhoneCanLeaveANote() throws Exception {
    router.refuses = true;
    try (FakeBroker broker = new FakeBroker()) {
      meetings = broker::meetings;
      PhoneHost host = host(0);
      host.turn(true, true);
      await(host, s -> s.away() == Away.CALLS);
      broker.close();
      await(host, s -> s.away() == Away.NO_DOOR);
    }
  }

  @Test
  void theRouterIsOnlyAskedWhenTheUserWantsThat() throws Exception {
    PhoneHost host = host(0);
    host.turn(true, false);
    State state = await(host, s -> s.code() != null);
    assertEquals(Away.OFF, state.away());
    host.look();
    assertTrue(router.done.isEmpty());
  }

  @Test
  void theRouterIsAskedAgainBeforeItForgetsAndInANewNetwork() throws Exception {
    PhoneHost host = host(0);
    host.turn(true, true);
    await(host, s -> s.away() == Away.WORKS);
    host.look();
    assertEquals(1, router.done.size());
    clock.addAndGet(TimeUnit.MINUTES.toMillis(31));
    host.look();
    assertEquals(2, router.done.size());
    network = List.of(address("192.168.43.9"));
    host.look();
    assertEquals(3, router.done.size());
    network = List.of(address("10.0.0.4"));
    doors = self -> null;
    host.look();
    assertEquals(Away.NO_DOOR, host.state().away());
    assertEquals(1, addresses(host.state().code()));
  }

  @Test
  void aPairedPhoneStillFitsAfterARestartUntilThereIsANewCode() throws Exception {
    PhoneHost first = host(0);
    first.turn(true, false);
    byte[] code = key(await(first, s -> s.code() != null).code());
    PhoneHost second = host(0);
    second.turn(true, false);
    String again = await(second, s -> s.code() != null).code();
    org.junit.jupiter.api.Assertions.assertArrayEquals(code, key(again));
    second.renew();
    String fresh = await(second, s -> s.code() != null && !s.code().equals(again)).code();
    assertNotEquals(java.util.Arrays.toString(code), java.util.Arrays.toString(key(fresh)));
  }

  /** The certificate's fingerprint and the secret inside a code. */
  private static byte[] key(String code) {
    return java.util.Arrays.copyOfRange(Base64.getUrlDecoder().decode(code), 3, 51);
  }

  @Test
  void aLockedVaultIsNotWrittenOver() throws Exception {
    vault.kept = PhoneIdentity.create().save();
    String before = vault.kept;
    vault.locked = true;
    PhoneHost host = host(0);
    host.turn(true, false);
    assertFalse(await(host, s -> s.code() != null).lasting());
    assertEquals(before, vault.kept);
  }

  @Test
  void aSecondLizzieSaysThatTheFirstOneAnswers() throws Exception {
    try (DatagramSocket other = new DatagramSocket(0)) {
      PhoneHost host = host(other.getLocalPort());
      host.turn(true, true);
      State state = await(host, s -> s.taken());
      assertNull(state.code());
      assertNotNull(state.failure());
      other.close();
      host.look();
      assertFalse(host.state().taken());
      assertNotNull(host.state().code());
      assertEquals(Away.WORKS, host.state().away());
    }
  }
}
