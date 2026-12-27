package featurecat.lizzie.phone;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.java_websocket.WebSocket;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.extensions.IExtension;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.protocols.Protocol;
import org.java_websocket.server.WebSocketServer;

/** A meeting point of our own: an MQTT broker that knows as much as the link needs. */
final class FakeBroker extends WebSocketServer implements AutoCloseable {
  private static final class Guest {
    final Mqtt.Reader reader = new Mqtt.Reader();
    volatile String topic;
  }

  private final Map<WebSocket, Guest> guests = new ConcurrentHashMap<>();
  private final CountDownLatch ready = new CountDownLatch(1);

  /** Whether it lets anyone in. */
  volatile boolean closed;

  /** How many said hello so far. */
  volatile int hellos;

  /** Turned on, it hears everything and says nothing. */
  volatile boolean silent;

  FakeBroker() {
    this(0);
  }

  FakeBroker(int port) {
    super(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), port),
        1,
        List.of(new Draft_6455(List.<IExtension>of(), List.of(new Protocol("mqtt")))));
    setReuseAddr(true);
    setDaemon(true);
    start();
    try {
      if (!ready.await(20, TimeUnit.SECONDS)) throw new AssertionError("no broker");
    } catch (InterruptedException e) {
      throw new AssertionError(e);
    }
  }

  URI address() {
    return URI.create("ws://127.0.0.1:" + getPort() + "/mqtt");
  }

  /** The meeting points of a computer that knows only this one. */
  MeetingPoints meetings(String topic, Meeting.Guest guest, Runnable changed) {
    MeetingPoints.Pace pace = new MeetingPoints.Pace(200, 5000, List.of(20L, 50L));
    HttpClient http = HttpClient.newHttpClient();
    return new MeetingPoints(List.of(address()), http, topic, guest, changed, pace);
  }

  /** Leaves a note for whoever listens to a topic. */
  void leave(String topic, byte[] note) {
    guests.forEach(
        (socket, guest) -> {
          if (topic.equals(guest.topic)) socket.send(Mqtt.publish(topic, note));
        });
  }

  /** Hangs up on everyone. */
  void hangUp() {
    getConnections().forEach(WebSocket::close);
  }

  @Override
  public void onStart() {
    ready.countDown();
  }

  @Override
  public void onOpen(WebSocket from, ClientHandshake hello) {
    guests.put(from, new Guest());
  }

  @Override
  public void onClose(WebSocket from, int code, String reason, boolean remote) {
    guests.remove(from);
  }

  @Override
  public void onMessage(WebSocket from, String text) {}

  @Override
  public void onMessage(WebSocket from, ByteBuffer data) {
    Guest guest = guests.get(from);
    if (guest == null) return;
    try {
      for (Mqtt.Packet packet : guest.reader.read(data)) take(from, guest, packet);
    } catch (java.io.IOException e) {
      from.close();
    }
  }

  private void take(WebSocket from, Guest guest, Mqtt.Packet packet) {
    byte[] body = packet.body();
    if (silent) return;
    switch (packet.kind()) {
      case 1 -> {
        hellos++;
        from.send(new byte[] {0x20, 2, 0, (byte) (closed ? 5 : 0)});
      }
      case 8 -> {
        guest.topic = new String(body, 4, body.length - 5, StandardCharsets.UTF_8);
        from.send(new byte[] {(byte) 0x90, 3, body[0], body[1], 0});
      }
      case 3 -> {
        int length = ByteBuffer.wrap(body).getShort();
        String topic = new String(body, 2, length, StandardCharsets.UTF_8);
        leave(topic, packet.note());
      }
      case 12 -> from.send(new byte[] {(byte) 0xD0, 0});
      default -> from.close();
    }
  }

  @Override
  public void onError(WebSocket from, Exception trouble) {}

  @Override
  public void close() {
    try {
      stop(500);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
