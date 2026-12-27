package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps this computer reachable for the user's phone while the app is open: who it is ({@link
 * PhoneIdentity}), its line ({@link PhoneLink}), where a phone can call it ({@link MeetingPoints}),
 * and the way in from outside the home ({@link Door}). One thread does all of it; the window only
 * reads the {@link State}.
 */
public final class PhoneHost implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** Where the identity is kept between two starts of the app. */
  public interface Vault {
    /** The identity kept, or null when there is none yet. */
    String read() throws IOException;

    void write(String identity) throws IOException;
  }

  /** Makes a host; see its constructor. */
  @FunctionalInterface
  public interface Maker {
    PhoneHost make(
        Vault vault,
        int port,
        Function<Supplier<JSONObject>, PhoneLink.Questions> questions,
        Runnable changed);
  }

  /** Whether the phone finds this computer from outside the home. */
  public enum Away {
    OFF,
    LOOKING,
    /** The router lets the phone in, or this computer is on the internet by itself. */
    WORKS,
    /** Through a private network between the user's devices (Tailscale). */
    TAILNET,
    /** No door is open, but the phone can leave a note, and then this computer calls it. */
    CALLS,
    /** The router did not answer or refused. */
    NO_DOOR,
    /** The provider gives several homes one address between them. */
    SHARED
  }

  /**
   * What the window shows.
   *
   * @param code what the picture says after the app's address, or null while the line is closed
   * @param failure why the line could not be opened, or null
   * @param taken another program, most likely a second Lizzie, has the port
   * @param lasting false when the identity could not be stored, so it ends with the app
   */
  public record State(
      boolean on,
      String code,
      int phones,
      String failure,
      boolean taken,
      boolean lasting,
      Away away) {
    static final State CLOSED = new State(false, null, 0, null, false, true, Away.OFF);
  }

  private static final Duration LOOK = Duration.ofMinutes(1);
  private static final long OPEN_AGAIN = TimeUnit.SECONDS.toMillis(HomeRouter.LEASE / 2);
  private static final long TRY_AGAIN = TimeUnit.MINUTES.toMillis(10);

  private final Vault vault;
  private final int port;
  private final Function<Supplier<JSONObject>, PhoneLink.Questions> questions;
  private final Supplier<List<InetAddress>> network;
  private final Door.Finder doors;
  private final MeetingPoints.Opener meetings;
  private final Runnable changed;
  private final Supplier<Long> clock;
  private final ScheduledExecutorService worker =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread thread = new Thread(r, "phone-host");
            thread.setDaemon(true);
            return thread;
          });

  private volatile State state = State.CLOSED;

  /** What a phone is told at every greeting, so it still finds the way tomorrow. */
  private volatile JSONObject about = new JSONObject();

  // the worker's thread only
  private PhoneIdentity identity;
  private PhoneLink link;
  private MeetingPoints points;
  private boolean wanted;
  private boolean lasting = true;
  private boolean outside;
  private String name;
  private String failure;
  private boolean taken;
  private List<InetAddress> addresses = List.of();
  private Away away = Away.OFF;
  private Door door;
  private InetAddress front;
  private long doorTried;

  /**
   * @param port the port the line is on; a paired phone remembers it, so it must stay the same
   * @param questions makes what answers the phone, given what it is told about this computer
   * @param changed called on any thread when {@link #state} has changed
   */
  public PhoneHost(
      Vault vault,
      int port,
      Function<Supplier<JSONObject>, PhoneLink.Questions> questions,
      Runnable changed) {
    this(
        vault,
        port,
        questions,
        PhoneLink::addresses,
        HomeRouter::find,
        MeetingPoints::open,
        changed,
        () -> System.nanoTime() / 1_000_000);
  }

  /** A host that asks no router and goes to no meeting point, for tests of what is around it. */
  public static PhoneHost alone(
      Vault vault,
      int port,
      Function<Supplier<JSONObject>, PhoneLink.Questions> questions,
      Runnable changed) {
    return new PhoneHost(
        vault,
        port,
        questions,
        PhoneLink::addresses,
        self -> null,
        MeetingPoints::none,
        changed,
        () -> System.nanoTime() / 1_000_000);
  }

  PhoneHost(
      Vault vault,
      int port,
      Function<Supplier<JSONObject>, PhoneLink.Questions> questions,
      Supplier<List<InetAddress>> network,
      Door.Finder doors,
      MeetingPoints.Opener meetings,
      Runnable changed,
      Supplier<Long> clock) {
    this.vault = vault;
    this.port = port;
    this.questions = questions;
    this.network = network;
    this.doors = doors;
    this.meetings = meetings;
    this.changed = changed;
    this.clock = clock;
    long minute = LOOK.toMillis();
    worker.scheduleWithFixedDelay(guarded(this::look), minute, minute, TimeUnit.MILLISECONDS);
  }

  public State state() {
    return state;
  }

  /** Opens the line or closes it; {@code outside} also asks the router to let the phone in. */
  public void turn(boolean on, boolean outside) {
    does(
        () -> {
          wanted = on;
          this.outside = outside;
          if (!on) {
            shut();
            failure = null;
            taken = false;
          } else if (link == null) {
            open();
          }
          if (!outside) closeDoor(Away.OFF);
          else if (link != null) findDoor();
          publish();
        });
  }

  /** Makes a new identity. Phones that know the old one are shut out and need the new code. */
  public void renew() {
    does(
        () -> {
          identity = PhoneIdentity.create();
          store();
          leave();
          if (wanted) open();
          publish();
        });
  }

  /** What happens every minute: laptops change networks, and routers forget. */
  void look() {
    if (!wanted) return;
    if (link != null && !link.isOpen()) shut();
    if (link == null) open();
    if (link == null) {
      publish();
      return;
    }
    List<InetAddress> now = network.get();
    boolean moved = !now.equals(addresses);
    addresses = now;
    if (moved) points.again();
    if (moved || away == Away.OFF) {
      door = null;
      front = null;
    }
    boolean works = away == Away.WORKS || away == Away.TAILNET;
    if (outside
        && (moved
            || away == Away.OFF
            || clock.get() - doorTried > (works ? OPEN_AGAIN : TRY_AGAIN))) {
      findDoor();
    }
    publish();
  }

  private void open() {
    failure = null;
    taken = false;
    if (identity == null) identity = kept();
    addresses = network.get();
    try {
      PhoneLink now =
          new PhoneLink(identity, port, questions.apply(this::about), () -> does(this::publish));
      link = now;
      points = meetings.open(identity.topic(), now::take, () -> does(this::publish));
    } catch (BindException e) {
      LOG.info("The port for the phone is taken: {}", e.getMessage());
      taken = true;
      failure = e.getMessage();
    } catch (IOException | GeneralSecurityException e) {
      LOG.warn("No line for the phone", e);
      failure = String.valueOf(e.getMessage());
    }
  }

  /** A copy, as every answer adds the number of its question. */
  private JSONObject about() {
    return new JSONObject(about.toString());
  }

  private PhoneIdentity kept() {
    try {
      String saved = vault.read();
      if (saved != null) return PhoneIdentity.load(saved);
    } catch (GeneralSecurityException e) {
      LOG.warn("The phone's code is damaged, so there is a new one", e);
    } catch (IOException e) {
      LOG.warn("The phone's code cannot be read now", e);
      lasting = false; // it may be there again at the next start, so nothing is written over it
      return PhoneIdentity.create();
    }
    identity = PhoneIdentity.create();
    store();
    return identity;
  }

  private void store() {
    try {
      vault.write(identity.save());
      lasting = true;
    } catch (IOException e) {
      LOG.warn("The phone's code cannot be kept", e);
      lasting = false;
    }
  }

  private void shut() {
    if (link == null) return;
    closeDoor(Away.OFF);
    leave();
  }

  private void leave() {
    if (link == null) return;
    link.close(); // it says goodbye to those it talks to through the points
    points.close();
    link = null;
    points = null;
  }

  /** Asks the router. It may take some seconds, so the window first hears that it goes on. */
  private void findDoor() {
    doorTried = clock.get();
    if (door == null) {
      away = Away.LOOKING;
      publish();
    }
    // only the first: some networks between gamers' computers borrow addresses of the internet
    boolean alone = !addresses.isEmpty() && HomeRouter.isPublic(addresses.get(0));
    Away found = alone ? Away.WORKS : knock();
    boolean tailnet = addresses.stream().anyMatch(LocalAddresses::isTailnet);
    away = tailnet && found != Away.WORKS ? Away.TAILNET : found;
  }

  private Away knock() {
    if (door != null) {
      Away known = through(door);
      if (known != Away.NO_DOOR) return known;
    }
    door = null;
    front = null;
    for (InetAddress self : addresses) {
      if (LocalAddresses.isTailnet(self)) continue;
      try {
        Door next = doors.find(self);
        if (next == null) continue;
        Away found = through(next);
        if (found == Away.NO_DOOR) continue;
        door = next;
        return found;
      } catch (IOException e) {
        LOG.info("No router answers on {}: {}", self.getHostAddress(), e.toString());
      }
    }
    return Away.NO_DOOR;
  }

  private Away through(Door way) {
    try {
      InetAddress address = way.address();
      if (address == null || !HomeRouter.isPublic(address)) return Away.SHARED;
      way.open(port());
      front = address;
      return Away.WORKS;
    } catch (IOException e) {
      LOG.info("The router does not let the phone in: {}", e.toString());
      return Away.NO_DOOR;
    }
  }

  private void closeDoor(Away then) {
    if (door != null && front != null) {
      try {
        door.close(port());
      } catch (IOException e) {
        LOG.debug("The router keeps the port open until its hour is over", e);
      }
    }
    door = null;
    front = null;
    away = then;
  }

  private int port() {
    return link == null ? port : link.port();
  }

  private void publish() {
    String code = null;
    int phones = 0;
    Away way = away;
    if (link != null) {
      List<InetAddress> known = new ArrayList<>(addresses);
      if (front != null && !known.contains(front)) known.add(front);
      if (name == null) name = computer();
      code = identity.code(link.port(), known, name);
      phones = link.phones();
      link.place(
          new Reception.Place(
              known.stream().map(one -> new InetSocketAddress(one, link.port())).toList(),
              outside));
      boolean shut = away == Away.NO_DOOR || away == Away.SHARED || away == Away.LOOKING;
      if (shut && points.isOpen()) way = Away.CALLS;
      about =
          new JSONObject()
              .put("name", name)
              .put("port", link.port())
              .put(
                  "addresses",
                  new JSONArray(known.stream().map(InetAddress::getHostAddress).toList()));
    }
    State now = new State(wanted, code, phones, failure, taken, lasting, way);
    if (now.equals(state)) return;
    state = now;
    changed.run();
  }

  private static String computer() {
    String name = System.getenv("COMPUTERNAME");
    if (name != null && !name.isBlank()) return name;
    try {
      name = InetAddress.getLocalHost().getHostName();
      int dot = name.indexOf('.');
      return dot > 0 ? name.substring(0, dot) : name;
    } catch (UnknownHostException e) {
      return "PC";
    }
  }

  private void does(Runnable task) {
    try {
      worker.execute(guarded(task));
    } catch (RejectedExecutionException closed) {
      LOG.debug("The line for the phone is closed already");
    }
  }

  private static Runnable guarded(Runnable task) {
    return () -> {
      try {
        task.run();
      } catch (RuntimeException e) {
        LOG.error("The line for the phone failed", e);
      }
    };
  }

  /** Closes the line and gives the router a moment to close the way in. */
  @Override
  public void close() {
    does(
        () -> {
          wanted = false;
          shut();
        });
    worker.shutdown();
    try {
      worker.awaitTermination(1, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
