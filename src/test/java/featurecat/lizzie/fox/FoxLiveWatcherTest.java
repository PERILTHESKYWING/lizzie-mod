package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** The watch conversation, step by step, against a fake connection. */
class FoxLiveWatcherTest {
  private final List<byte[]> sent = new ArrayList<>();
  private final List<FoxLiveWatcher.State> states = Collections.synchronizedList(new ArrayList<>());
  private final List<String> sgfs = new ArrayList<>();
  private Consumer<byte[]> deliver;
  private Runnable drop;
  private int connections;
  private boolean closed;

  /** A timer that runs work handed to execute() at once, on the calling thread. */
  private static ScheduledThreadPoolExecutor inlineTimer() {
    return new ScheduledThreadPoolExecutor(1) {
      @Override
      public void execute(Runnable command) {
        command.run();
      }
    };
  }

  private FoxLiveWatcher watcher() {
    return watcher(inlineTimer());
  }

  private FoxLiveWatcher.Listener listener() {
    return new FoxLiveWatcher.Listener() {
      @Override
      public void state(FoxLiveWatcher.State state) {
        states.add(state);
      }

      @Override
      public void game(FoxWatchedGame game) {
        sgfs.add(game.toSgf());
      }
    };
  }

  private FoxLiveWatcher watcher(ScheduledThreadPoolExecutor timer) {
    FoxLiveWatcher.Connector connector =
        (onMessage, onClosed) -> {
          deliver = onMessage;
          drop = onClosed;
          connections++;
          return new FoxLiveWatcher.Socket() {
            @Override
            public void send(byte[] frame) {
              sent.add(frame);
            }

            @Override
            public void close() {
              closed = true;
            }
          };
        };
    return new FoxLiveWatcher(FoxWatchProtocolTest.ROOM, connector, listener(), timer);
  }

  private static byte[] reply(int messageId, int serverType, String fixture) throws Exception {
    return FoxWatchProtocol.packet(
        messageId, serverType, null, null, FoxWatchProtocolTest.fixture(fixture));
  }

  @Test
  void findsTheServerEntersAsTouristAndFollowsMoves() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    assertArrayEquals(FoxWatchProtocolTest.fixture("sharePacket"), sent.get(0));

    deliver.accept(reply(102, FoxWatchProtocol.BROADCAST_MANAGER, "shareResponse"));
    FoxWatchProtocol.Packet tempId = FoxWatchProtocol.unpack(sent.get(1));
    assertEquals(FoxWatchProtocol.GET_TEMP_ID, tempId.messageId());
    assertEquals(30017, tempId.serverType());

    deliver.accept(reply(109, 30017, "tempIdResponse"));
    assertArrayEquals(FoxWatchProtocolTest.fixture("enterPacket"), sent.get(2));

    deliver.accept(reply(108, 30017, "enterResponse"));
    assertEquals(FoxLiveWatcher.State.WATCHING, states.get(states.size() - 1));
    assertTrue(sgfs.get(0).endsWith(";B[pd];W[dp];B[pp])"));
    assertTrue(sgfs.get(0).contains("GN[第3届 野狐杯 决赛]"), "title from the manager");

    deliver.accept(reply(103, 30017, "moveNotify"));
    assertTrue(sgfs.get(1).endsWith(";W[cd])"));
    deliver.accept(reply(103, 30017, "resultNotify"));
    assertEquals(FoxLiveWatcher.State.FINISHED, states.get(states.size() - 1));
    assertTrue(closed, "a finished game closes the connection");
  }

  @Test
  void aMissingRoomIsReportedAndOtherServersAreIgnored() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    deliver.accept(reply(109, 30017, "tempIdResponse")); // before any server is known
    assertEquals(1, sent.size());
    byte[] notFound =
        FoxWatchProtocol.packet(
            102,
            FoxWatchProtocol.BROADCAST_MANAGER,
            null,
            null,
            new FoxProto.Writer().varint(1, FoxWatchProtocol.ROOM_NOT_FOUND).toByteArray());
    deliver.accept(notFound);
    assertEquals(FoxLiveWatcher.State.NOT_FOUND, states.get(states.size() - 1));
  }

  @Test
  void aServerThatNeverLetsInIsAskedOverANewConnection() throws Exception {
    ScheduledThreadPoolExecutor timer = inlineTimer();
    timer.setRemoveOnCancelPolicy(true);
    FoxLiveWatcher w = watcher(timer);
    w.start();
    deliver.accept(reply(102, FoxWatchProtocol.BROADCAST_MANAGER, "shareResponse"));
    assertEquals(1, timer.getQueue().size(), "it does not wait for ever");

    w.enterAnew(); // what the timer does

    assertTrue(closed);
    assertEquals(FoxLiveWatcher.State.RECONNECTING, states.get(states.size() - 1));
    assertEquals(1, timer.getQueue().size(), "the next connection is scheduled");
    w.stop();
  }

  @Test
  void stoppingLeavesTheRoom() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    deliver.accept(reply(102, FoxWatchProtocol.BROADCAST_MANAGER, "shareResponse"));
    deliver.accept(reply(109, 30017, "tempIdResponse"));
    deliver.accept(reply(108, 30017, "enterResponse"));
    w.stop();
    assertEquals(
        FoxWatchProtocol.LEAVE_ROOM,
        FoxWatchProtocol.unpack(sent.get(sent.size() - 1)).messageId());
    assertEquals(FoxLiveWatcher.State.STOPPED, states.get(states.size() - 1));
    assertTrue(closed);
    assertEquals(1, connections);
  }

  @Test
  void startingLeavesConnectingToTheWatcherThread() throws Exception {
    List<Runnable> queued = new ArrayList<>();
    FoxLiveWatcher w =
        watcher(
            new ScheduledThreadPoolExecutor(1) {
              @Override
              public void execute(Runnable command) {
                queued.add(command);
              }
            });
    w.start();
    assertEquals(0, connections, "the caller (the event thread) does not wait for the network");
    assertEquals(1, queued.size());
    queued.get(0).run();
    assertEquals(1, connections);
    assertArrayEquals(FoxWatchProtocolTest.fixture("sharePacket"), sent.get(0));
  }

  @Test
  void stoppingWhileConnectingDoesNotWaitAndClosesTheLateConnection() throws Exception {
    CountDownLatch connecting = new CountDownLatch(1);
    CompletableFuture<Void> network = new CompletableFuture<>();
    CountDownLatch lateClosed = new CountDownLatch(1);
    List<byte[]> lateSent = Collections.synchronizedList(new ArrayList<>());
    FoxLiveWatcher.Connector slow =
        (onMessage, onClosed) -> {
          connecting.countDown();
          network.join(); // an uninterruptible wait, like a slow TLS handshake
          return new FoxLiveWatcher.Socket() {
            @Override
            public void send(byte[] frame) {
              lateSent.add(frame);
            }

            @Override
            public void close() {
              lateClosed.countDown();
            }
          };
        };
    FoxLiveWatcher w =
        new FoxLiveWatcher(
            FoxWatchProtocolTest.ROOM, slow, listener(), new ScheduledThreadPoolExecutor(1));
    try {
      assertTimeoutPreemptively(Duration.ofSeconds(5), w::start, "start waited for the network");
      assertTrue(connecting.await(5, TimeUnit.SECONDS));
      assertTimeoutPreemptively(Duration.ofSeconds(5), w::stop, "stop waited for the network");
    } finally {
      network.complete(null);
    }
    assertTrue(lateClosed.await(5, TimeUnit.SECONDS), "a connection opened after stop is closed");
    assertTrue(lateSent.isEmpty(), "nothing is sent on it");
  }

  @Test
  void aConnectionThatClosesWhileOpeningIsOpenedAgain() throws Exception {
    boolean[] lateClosed = {false};
    FoxLiveWatcher.Connector dropsAtOnce =
        (onMessage, onClosed) -> {
          connections++;
          onClosed.run();
          return new FoxLiveWatcher.Socket() {
            @Override
            public void send(byte[] frame) {
              sent.add(frame);
            }

            @Override
            public void close() {
              lateClosed[0] = true;
            }
          };
        };
    ScheduledThreadPoolExecutor timer = inlineTimer();
    FoxLiveWatcher w =
        new FoxLiveWatcher(FoxWatchProtocolTest.ROOM, dropsAtOnce, listener(), timer);
    w.start();
    assertTrue(sent.isEmpty(), "nothing is sent on a closed connection");
    assertTrue(lateClosed[0]);
    assertEquals(FoxLiveWatcher.State.RECONNECTING, states.get(states.size() - 1));
    assertEquals(1, timer.getQueue().size(), "one reconnect is scheduled");
    w.stop();
  }

  @Test
  void aConnectionThatOpensAfterTheTimeoutIsDropped() {
    List<String> calls = new ArrayList<>();
    java.net.http.WebSocket late =
        (java.net.http.WebSocket)
            java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {java.net.http.WebSocket.class},
                (proxy, method, args) -> {
                  calls.add(method.getName());
                  return null;
                });
    CompletableFuture<java.net.http.WebSocket> opening = new CompletableFuture<>();

    org.junit.jupiter.api.Assertions.assertThrows(
        java.util.concurrent.TimeoutException.class,
        () -> FoxLiveWatcher.inTime(opening, 1, TimeUnit.MILLISECONDS));
    opening.complete(late);

    assertEquals(List.of("abort"), calls);
  }
}
