package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.util.NetworkProxy;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where a phone can leave a note for this computer without anyone letting it in: public MQTT
 * brokers that both of them call from inside. No firewall, router or question of Windows has a say
 * in that. This computer listens at all of them, as each may be away for a day; what they carry is
 * closed ({@link Seal}) and its topic tells nobody whose it is.
 *
 * <p>One thread owns all connections. An idle one costs a packet of two bytes every 40 seconds.
 */
final class MeetingPoints implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** The phone's app knows the same ones ({@code mobile/web/js/meeting.js}). */
  static final List<URI> PUBLIC =
      List.of(
          URI.create("wss://broker.emqx.io:8084/mqtt"),
          URI.create("wss://broker.hivemq.com:8884/mqtt"),
          URI.create("wss://test.mosquitto.org:8081/mqtt"));

  /** What a computer listens to, and what a phone does while it calls. */
  static String toComputer(String topic) {
    return topic + "/c";
  }

  static String toPhone(String topic, String call) {
    return topic + "/" + call;
  }

  /** How long things take, in milliseconds. */
  record Pace(long beat, long patience, List<Long> waits) {
    static final Pace USUAL = new Pace(40_000, 15_000, List.of(3_000L, 10_000L, 30_000L, 60_000L));
  }

  /** Opens the meeting points for one computer. */
  @FunctionalInterface
  interface Opener {
    /**
     * @param changed called on the points' thread when {@link #isOpen} may have changed
     */
    MeetingPoints open(String topic, Meeting.Guest guest, Runnable changed);
  }

  private static final int MOST_WAITING = 256;
  private static final long LAST_WORDS = 100;

  private final HttpClient http;
  private final String topic;
  private final Meeting.Guest guest;
  private final Runnable changed;
  private final Pace pace;
  private final List<Point> points;
  private final ScheduledExecutorService owner =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread thread = new Thread(r, "phone-meeting");
            thread.setDaemon(true);
            return thread;
          });
  private volatile int open;

  MeetingPoints(
      List<URI> where,
      HttpClient http,
      String topic,
      Meeting.Guest guest,
      Runnable changed,
      Pace pace) {
    this.http = http;
    this.topic = topic;
    this.guest = guest;
    this.changed = changed;
    this.pace = pace;
    this.points = where.stream().map(Point::new).toList();
    points.forEach(point -> does(point::visit));
    long beat = pace.beat();
    owner.scheduleWithFixedDelay(
        guarded(() -> points.forEach(Point::beat)), beat, beat, TimeUnit.MILLISECONDS);
  }

  /** The public ones, through the proxy of the settings if there is one. */
  static MeetingPoints open(String topic, Meeting.Guest guest, Runnable changed) {
    try {
      HttpClient http = NetworkProxy.configure(HttpClient.newBuilder()).build();
      return new MeetingPoints(PUBLIC, http, topic, guest, changed, Pace.USUAL);
    } catch (IOException e) {
      LOG.warn("The proxy settings cannot be used, so a phone finds no meeting point", e);
      return none(topic, guest, changed);
    }
  }

  /** No meeting points at all. */
  static MeetingPoints none(String topic, Meeting.Guest guest, Runnable changed) {
    return new MeetingPoints(List.of(), null, topic, guest, changed, Pace.USUAL);
  }

  /** Whether a phone can leave a note anywhere now. */
  boolean isOpen() {
    return open > 0;
  }

  /** Goes everywhere anew, as after the computer changed networks. */
  void again() {
    does(() -> points.forEach(Point::again));
  }

  /** One meeting point; its connection may change. */
  private final class Point implements Meeting {
    final URI where;
    final Queue<byte[]> waiting = new ArrayDeque<>();
    Visit visit;
    boolean sending;
    int failures;

    Point(URI where) {
      this.where = where;
    }

    void visit() {
      if (visit != null) return;
      Visit now = new Visit(this);
      visit = now;
      owner.schedule(
          guarded(() -> now.isListeningIn(pace.patience())),
          pace.patience(),
          TimeUnit.MILLISECONDS);
      http.newWebSocketBuilder()
          .subprotocols("mqtt")
          .connectTimeout(Duration.ofMillis(pace.patience()))
          .buildAsync(where, now)
          .whenComplete(
              (socket, trouble) ->
                  does(() -> now.opened(socket, trouble == null ? null : trouble.toString())));
    }

    void again() {
      failures = 0;
      if (visit != null) visit.leave();
      visit();
    }

    void beat() {
      if (visit != null && visit.listening) visit.beat();
    }

    @Override
    public void leave(String to, byte[] note) {
      does(
          () -> {
            if (visit != null && visit.listening) send(Mqtt.publish(to, note));
          });
    }

    void send(byte[] packet) {
      if (waiting.size() >= MOST_WAITING) {
        visit.lost("It takes nothing any more.");
        return;
      }
      waiting.add(packet);
      next();
    }

    /** A socket takes one message after another. */
    void next() {
      if (sending || waiting.isEmpty() || visit == null || visit.socket == null) return;
      Visit now = visit;
      sending = true;
      now.socket
          .sendBinary(ByteBuffer.wrap(waiting.remove()), true)
          .whenComplete(
              (socket, trouble) ->
                  does(
                      () -> {
                        if (visit != now) return;
                        sending = false;
                        if (trouble == null) next();
                        else now.lost(trouble.toString());
                      }));
    }
  }

  /** One connection to a meeting point. */
  private final class Visit implements WebSocket.Listener {
    final Point point;
    final Mqtt.Reader reader = new Mqtt.Reader();
    WebSocket socket;
    boolean listening;
    long heard;

    Visit(Point point) {
      this.point = point;
    }

    void opened(WebSocket socket, String trouble) {
      if (point.visit != this) {
        if (socket != null) socket.abort();
        return;
      }
      if (socket == null) {
        lost(trouble);
        return;
      }
      this.socket = socket;
      String name = UUID.randomUUID().toString().replace("-", "").substring(0, 20);
      point.send(Mqtt.hello(name, (int) Math.max(1, 3 * pace.beat() / 2000)));
    }

    void isListeningIn(long patience) {
      if (point.visit == this && !listening) lost("No answer in " + patience + " ms.");
    }

    void beat() {
      if (now() - heard > pace.beat() * 3 / 2) lost("It is silent.");
      else point.send(Mqtt.stillThere());
    }

    void read(ByteBuffer data) {
      if (point.visit != this) return;
      heard = now();
      List<Mqtt.Packet> packets;
      try {
        packets = reader.read(data);
      } catch (IOException e) {
        lost(e.getMessage());
        return;
      }
      for (Mqtt.Packet packet : packets) {
        if (point.visit != this) return;
        take(packet);
      }
    }

    private void take(Mqtt.Packet packet) {
      switch (packet.kind()) {
        case Mqtt.WELCOME -> {
          if (packet.isGranted()) point.send(Mqtt.listen(toComputer(topic)));
          else lost("It does not let us in.");
        }
        case Mqtt.LISTENING -> {
          if (!packet.isGranted()) {
            lost("It does not let us listen.");
            return;
          }
          listening = true;
          point.failures = 0;
          LOG.info("A phone can leave a note at {}", point.where.getHost());
          count();
        }
        case Mqtt.NOTE -> {
          byte[] note = packet.note();
          if (note != null && note.length > 0) guest.take(point, note);
        }
        default -> {
          // that it is still there says enough
        }
      }
    }

    /** Ends this connection; there is a new one after a while. */
    void lost(String why) {
      if (point.visit != this) return;
      LOG.debug("No meeting at {}: {}", point.where.getHost(), why);
      leave();
      List<Long> waits = pace.waits();
      long wait = waits.get(Math.min(point.failures++, waits.size() - 1));
      try {
        owner.schedule(guarded(point::visit), wait, TimeUnit.MILLISECONDS);
      } catch (RejectedExecutionException closed) {
        LOG.debug("The meeting points are closed already");
      }
    }

    void leave() {
      point.visit = null;
      point.waiting.clear();
      point.sending = false;
      if (socket != null) socket.abort();
      if (listening) count();
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket from, ByteBuffer data, boolean last) {
      ByteBuffer copy = ByteBuffer.allocate(data.remaining()).put(data).flip();
      does(() -> read(copy));
      from.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket from, int status, String reason) {
      does(() -> lost("It closed: " + status + " " + reason));
      return null;
    }

    @Override
    public void onError(WebSocket from, Throwable trouble) {
      does(() -> lost(trouble.toString()));
    }
  }

  private void count() {
    int now = (int) points.stream().filter(p -> p.visit != null && p.visit.listening).count();
    if (now == open) return;
    open = now;
    changed.run();
  }

  private static long now() {
    return System.nanoTime() / 1_000_000;
  }

  private void does(Runnable task) {
    try {
      owner.execute(guarded(task));
    } catch (RejectedExecutionException closed) {
      LOG.debug("The meeting points are closed already");
    }
  }

  private static Runnable guarded(Runnable task) {
    return () -> {
      try {
        task.run();
      } catch (RuntimeException e) {
        LOG.error("A meeting point failed", e);
      }
    };
  }

  /** What was left before still goes out, for which this waits a moment. */
  @Override
  public void close() {
    try {
      owner.schedule(
          () -> {
            for (Point point : points) if (point.visit != null) point.visit.leave();
            owner.shutdownNow();
          },
          LAST_WORDS,
          TimeUnit.MILLISECONDS);
      owner.awaitTermination(5 * LAST_WORDS, TimeUnit.MILLISECONDS);
    } catch (RejectedExecutionException closed) {
      LOG.debug("The meeting points are closed already");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
