package featurecat.lizzie.fox;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Follows one Fox game anonymously, the way Fox's share page does: ask the broadcast manager which
 * server holds the room, get a tourist id there, enter the room without logging in (the answer
 * holds every operation so far), then apply the operations as they are announced, with a heartbeat
 * every 20 seconds. A dropped connection is opened again; entering again brings the whole game, so
 * nothing is missed. Only one connection is used and nothing is sent but these requests.
 */
public final class FoxLiveWatcher {
  private static final Logger LOGGER = LoggerFactory.getLogger(FoxLiveWatcher.class);
  static final long HEARTBEAT_SECONDS = 20;
  private static final long CONNECT_SECONDS = 20;
  static final long RETRY_SECONDS = 20;
  static final long FIRST_RECONNECT_SECONDS = 3;

  /** What the watcher is doing, for the window's status line. */
  public enum State {
    CONNECTING,
    WATCHING,
    FINISHED,
    NOT_FOUND,
    RECONNECTING,
    STOPPED
  }

  public interface Listener {
    void state(State state);

    /** The game changed: {@code game} is the watcher's own copy, read it right away. */
    void game(FoxWatchedGame game);
  }

  /** An open connection. */
  interface Socket {
    void send(byte[] frame);

    void close();
  }

  /** Opens a connection that delivers whole binary messages and reports when it closes. */
  interface Connector {
    Socket connect(Consumer<byte[]> onMessage, Runnable onClosed) throws Exception;
  }

  private final FoxWatchProtocol.RoomKey room;
  private final Connector connector;
  private final Listener listener;
  private final ScheduledExecutorService timer;
  private final FoxWatchedGame game = new FoxWatchedGame();

  // Guarded by this.
  private Socket socket;
  private FoxWatchProtocol.Server server;
  private long touristId = -1;
  private int heartbeatSeq;
  private boolean stopped;
  private int reconnects;
  private boolean connecting;

  /** Numbers the connections: callbacks of an older connection are ignored. */
  private int attempt;

  private ScheduledFuture<?> heartbeat;
  private ScheduledFuture<?> retry;

  public FoxLiveWatcher(FoxShareLink link, Listener listener) {
    this(link.room(), jdkConnector(), listener, defaultTimer());
    game.title(link.title());
  }

  FoxLiveWatcher(
      FoxWatchProtocol.RoomKey room,
      Connector connector,
      Listener listener,
      ScheduledExecutorService timer) {
    this.room = room;
    this.connector = connector;
    this.listener = listener;
    this.timer = timer;
  }

  public FoxWatchedGame gameForTest() {
    return game;
  }

  /** Starts watching. The connection is opened on the watcher's own thread, never the caller's. */
  public synchronized void start() {
    stopped = false;
    timer.execute(this::connect);
  }

  /** Leaves the room and closes the connection for good. */
  public synchronized void stop() {
    if (stopped) return;
    stopped = true;
    cancelTimers();
    if (socket != null) {
      if (server != null && touristId >= 0) {
        socket.send(FoxWatchProtocol.leaveRoom(server, touristId));
      }
      socket.close();
      socket = null;
    }
    listener.state(State.STOPPED);
    timer.shutdownNow();
  }

  /**
   * Opens a connection, on the watcher's thread. Connecting can take up to 20 seconds, so the lock
   * is not held meanwhile: {@link #stop} (called on the event thread) never waits for the network.
   */
  private void connect() {
    int mine;
    synchronized (this) {
      if (stopped || socket != null || connecting) return;
      connecting = true;
      mine = ++attempt;
      listener.state(reconnects == 0 ? State.CONNECTING : State.RECONNECTING);
      server = null;
      touristId = -1;
    }
    Socket opened = null;
    try {
      opened = connector.connect(frame -> received(mine, frame), () -> closed(mine));
    } catch (Exception e) {
      if (e instanceof InterruptedException) Thread.currentThread().interrupt();
      LOGGER.info("Fox watch connection failed: {}", e.getClass().getSimpleName());
    }
    synchronized (this) {
      connecting = false;
      if (opened != null && !stopped && mine == attempt) {
        socket = opened;
        findServer();
        return;
      }
      if (opened != null) opened.close(); // stopped meanwhile, or closed again at once
      scheduleReconnect();
    }
  }

  private void findServer() {
    socket.send(FoxWatchProtocol.findServer(room));
    // The share page asks again every 20 s until the manager answers.
    retry = timer.schedule(this::retryFindServer, RETRY_SECONDS, TimeUnit.SECONDS);
  }

  private synchronized void retryFindServer() {
    if (!stopped && socket != null && server == null) findServer();
  }

  /** The game's own server let us in neither with a yes nor with a no: try a new connection. */
  synchronized void enterAnew() {
    if (stopped || socket == null) return;
    Socket silent = socket;
    closed(attempt);
    silent.close();
  }

  private synchronized void received(int from, byte[] frame) {
    if (stopped || from != attempt || socket == null) return;
    FoxWatchProtocol.Packet p = FoxWatchProtocol.unpack(frame);
    if (p == null) return;
    try {
      handle(p);
    } catch (RuntimeException e) {
      LOGGER.info("Unreadable Fox message {}: {}", p.messageId(), e.toString());
    }
  }

  private void handle(FoxWatchProtocol.Packet p) {
    if (p.serverType() == FoxWatchProtocol.BROADCAST_MANAGER) {
      if (p.messageId() != FoxWatchProtocol.GET_SERVER_BY_SHARE) return;
      if (retry != null) retry.cancel(false);
      FoxWatchProtocol.ServerAnswer answer = FoxWatchProtocol.serverAnswer(p.body());
      if (answer.result() == FoxWatchProtocol.ROOM_NOT_FOUND) {
        listener.state(game.finished() ? State.FINISHED : State.NOT_FOUND);
        stopQuietly();
        return;
      }
      if (answer.result() != FoxWatchProtocol.OK || answer.server() == null) {
        retry = timer.schedule(this::retryFindServer, RETRY_SECONDS / 2, TimeUnit.SECONDS);
        return;
      }
      if (answer.summary() != null) game.title(answer.summary().title());
      server = answer.server();
      socket.send(FoxWatchProtocol.tempId(server));
      retry = timer.schedule(this::enterAnew, RETRY_SECONDS, TimeUnit.SECONDS);
      return;
    }
    if (server == null || p.serverType() != server.type()) return;
    switch (p.messageId()) {
      case FoxWatchProtocol.GET_TEMP_ID -> {
        touristId = FoxWatchProtocol.touristId(p.body());
        if (touristId >= 0) socket.send(FoxWatchProtocol.enterRoom(server, touristId, room));
      }
      case FoxWatchProtocol.ENTER_ROOM_NO_LOGIN -> {
        List<FoxWatchProtocol.Operation> ops = FoxWatchProtocol.enteredRoom(p.body());
        if (ops == null) {
          listener.state(State.NOT_FOUND);
          stopQuietly();
          return;
        }
        if (retry != null) retry.cancel(false);
        reconnects = 0;
        game.reset(ops);
        listener.game(game);
        if (game.finished()) {
          listener.state(State.FINISHED);
          stopQuietly();
        } else {
          listener.state(State.WATCHING);
          scheduleHeartbeat();
        }
      }
      case FoxWatchProtocol.OPERATION_NOTIFY -> {
        FoxWatchProtocol.Operation op = FoxWatchProtocol.operationNotify(p.body());
        if (op != null && game.apply(op)) {
          listener.game(game);
          if (game.finished()) {
            listener.state(State.FINISHED);
            stopQuietly();
          }
        }
      }
      case FoxWatchProtocol.RESET_NOTIFY -> {
        game.reset(FoxWatchProtocol.resetOperations(p.body()));
        listener.game(game);
      }
      case FoxWatchProtocol.CLOSE_NOTIFY -> {
        listener.state(game.finished() ? State.FINISHED : State.NOT_FOUND);
        stopQuietly();
      }
      default -> {}
    }
  }

  private void scheduleHeartbeat() {
    if (heartbeat != null) heartbeat.cancel(false);
    heartbeat =
        timer.scheduleAtFixedRate(
            this::sendHeartbeat, HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
  }

  private synchronized void sendHeartbeat() {
    if (stopped || socket == null || server == null || touristId < 0) return;
    socket.send(FoxWatchProtocol.heartBeat(server, touristId, ++heartbeatSeq));
  }

  private synchronized void closed(int from) {
    if (from != attempt) return; // an older connection
    attempt++;
    socket = null;
    cancelTimers();
    if (!connecting) scheduleReconnect(); // else connect() sees it closed and reconnects
  }

  private void scheduleReconnect() {
    if (stopped) return;
    long delay = reconnects == 0 ? FIRST_RECONNECT_SECONDS : RETRY_SECONDS;
    reconnects++;
    listener.state(State.RECONNECTING);
    timer.schedule(this::connect, delay, TimeUnit.SECONDS);
  }

  /** Ends the watch without announcing STOPPED (the listener got the reason already). */
  private void stopQuietly() {
    stopped = true;
    cancelTimers();
    if (socket != null) {
      socket.close();
      socket = null;
    }
    timer.shutdown();
  }

  private void cancelTimers() {
    if (heartbeat != null) heartbeat.cancel(false);
    if (retry != null) retry.cancel(false);
  }

  private static ScheduledExecutorService defaultTimer() {
    return Executors.newSingleThreadScheduledExecutor(
        r -> {
          Thread t = new Thread(r, "fox-live-watch");
          t.setDaemon(true);
          return t;
        });
  }

  /** The opened connection, or a failure; one that opens after the timeout is dropped at once. */
  static WebSocket inTime(CompletableFuture<WebSocket> opening, long timeout, TimeUnit unit)
      throws Exception {
    try {
      return opening.get(timeout, unit);
    } catch (TimeoutException | InterruptedException e) {
      opening.thenAccept(WebSocket::abort);
      throw e;
    }
  }

  /** Java's own WebSocket client, through the network proxy the user configured. */
  static Connector jdkConnector() {
    return (onMessage, onClosed) -> {
      HttpClient client =
          featurecat.lizzie.util.NetworkProxy.configure(HttpClient.newBuilder())
              .connectTimeout(Duration.ofSeconds(15))
              .build();
      WebSocket ws =
          inTime(
              client
                  .newWebSocketBuilder()
                  .buildAsync(
                      URI.create(FoxWatchProtocol.SERVER), new Collector(onMessage, onClosed)),
              CONNECT_SECONDS,
              TimeUnit.SECONDS);
      return new Socket() {
        @Override
        public void send(byte[] frame) {
          ws.sendBinary(ByteBuffer.wrap(frame), true);
        }

        @Override
        public void close() {
          ws.sendClose(WebSocket.NORMAL_CLOSURE, "").exceptionally(e -> null);
        }
      };
    };
  }

  /** Joins the parts of each binary message and reports the close once. */
  private static final class Collector implements WebSocket.Listener {
    private final Consumer<byte[]> onMessage;
    private final Runnable onClosed;
    private final ByteArrayOutputStream parts = new ByteArrayOutputStream();
    private boolean closed;

    Collector(Consumer<byte[]> onMessage, Runnable onClosed) {
      this.onMessage = onMessage;
      this.onClosed = onClosed;
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
      byte[] chunk = new byte[data.remaining()];
      data.get(chunk);
      parts.writeBytes(chunk);
      if (last) {
        byte[] message = parts.toByteArray();
        parts.reset();
        onMessage.accept(message);
      }
      ws.request(1);
      return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
      closeOnce();
      return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
      closeOnce();
    }

    private synchronized void closeOnce() {
      if (closed) return;
      closed = true;
      onClosed.run();
    }
  }
}
