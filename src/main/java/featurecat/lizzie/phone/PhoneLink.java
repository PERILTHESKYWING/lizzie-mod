package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The computer's end of the line to a paired phone. The app runs in the phone's browser on a secure
 * page, and the one thing such a page may open to a computer without a certificate of its own is a
 * WebRTC data channel: STUN to knock ({@link Stun}), DTLS to be alone ({@link Dtls}), SCTP for
 * whole messages ({@link Sctp}), all on one UDP port. The phone learned everything it needs from
 * the code on the screen, so there is no server in between. Where the phone's packets do not get
 * in, it leaves a note, and this side calls the phone ({@link Reception}).
 *
 * <p>One thread owns the port and all connections; answers from other threads are handed over to
 * it.
 */
public final class PhoneLink implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** A phone that is there says something every few seconds. */
  private static final long GONE = 20_000;

  private static final int MOST = 8;
  private static final long BEAT = 100;

  /** One phone's connection as the questions see it. */
  public interface Phone {
    /** Sends an answer; may be called from any thread, and does nothing once the phone is gone. */
    void send(JSONObject answer);

    boolean isGone();
  }

  /** Answers the phone's questions; called on the link's thread, so it must not wait. */
  @FunctionalInterface
  public interface Questions {
    void ask(JSONObject question, Phone phone);
  }

  /** What the link does for those who live on its thread. */
  interface Post {
    void transmit(byte[] data, InetSocketAddress to);

    void handOver(Runnable task);
  }

  /** A connection from its first knock on. */
  private final class Peer extends Talk {
    final InetSocketAddress address;
    final Dtls dtls;
    final Sctp sctp;
    long heard;

    Peer(InetSocketAddress address) throws SSLException {
      super(identity, questions);
      this.address = address;
      this.dtls = new Dtls(context, p -> transmit(p, address), p -> sctpIn(p));
      this.sctp = new Sctp(this::encrypt, this::piece, random);
    }

    private void sctpIn(byte[] packet) {
      sctp.receive(packet, now());
    }

    private void encrypt(byte[] packet) {
      try {
        dtls.send(packet);
      } catch (SSLException e) {
        LOG.debug("The connection to a phone broke", e);
        gone = true;
      }
    }

    @Override
    void handOver(Runnable task) {
      PhoneLink.this.handOver(task);
    }

    @Override
    void put(String text) {
      sctp.send(text, now());
    }

    @Override
    String way() {
      return "from " + address.getAddress().getHostAddress();
    }

    boolean isOver(long now) {
      return gone || dtls.isClosed() || sctp.isClosed() || now - heard > GONE;
    }
  }

  private final PhoneIdentity identity;
  private final Questions questions;
  private final Runnable changed;
  private final SecureRandom random = new SecureRandom();
  private final SSLContext context;
  private final Queue<Runnable> handed = new ConcurrentLinkedQueue<>();
  private final DatagramChannel channel;
  private final Selector selector;
  private final int port;
  private final Thread owner;
  private final ThreadPoolExecutor names =
      new ThreadPoolExecutor(
          4, 4, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), PhoneLink::name);
  private volatile int phones;
  private volatile boolean closed;

  // the link's own thread only
  private final Map<InetSocketAddress, Peer> peers = new HashMap<>();
  private final Reception reception;
  private final ByteBuffer packet = ByteBuffer.allocateDirect(4096);

  /**
   * Opens the port and starts to listen.
   *
   * @param port the port to open, 0 for any
   * @param changed called on the link's thread when a phone comes or goes
   */
  public PhoneLink(PhoneIdentity identity, int port, Questions questions, Runnable changed)
      throws IOException, GeneralSecurityException {
    this(identity, port, questions, changed, Outside.SERVERS);
  }

  /**
   * @param servers who tells this computer how it looks from outside
   */
  PhoneLink(
      PhoneIdentity identity, int port, Questions questions, Runnable changed, List<String> servers)
      throws IOException, GeneralSecurityException {
    this.identity = identity;
    this.questions = questions;
    this.changed = changed;
    this.context = identity.context();
    this.channel = DatagramChannel.open();
    Selector opened = null;
    try {
      channel.setOption(StandardSocketOptions.SO_RCVBUF, 1 << 20);
      channel.bind(new InetSocketAddress(port));
      channel.configureBlocking(false);
      opened = Selector.open();
      channel.register(opened, SelectionKey.OP_READ);
    } catch (IOException | RuntimeException e) {
      channel.close();
      if (opened != null) opened.close();
      throw e;
    }
    this.selector = opened;
    this.port = ((InetSocketAddress) channel.getLocalAddress()).getPort();
    names.allowCoreThreadTimeOut(true);
    Post post =
        new Post() {
          @Override
          public void transmit(byte[] data, InetSocketAddress to) {
            PhoneLink.this.transmit(data, to);
          }

          @Override
          public void handOver(Runnable task) {
            PhoneLink.this.handOver(task);
          }
        };
    this.reception = new Reception(identity, questions, post, servers, names, random);
    owner = new Thread(this::run, "phone-link");
    owner.setDaemon(true);
    owner.start();
  }

  public int port() {
    return port;
  }

  /** False once closed, or after the line broke. */
  boolean isOpen() {
    return !closed;
  }

  /** How many phones are connected. */
  public int phones() {
    return phones;
  }

  private static Thread name(Runnable task) {
    Thread thread = new Thread(task, "phone-names");
    thread.setDaemon(true);
    return thread;
  }

  /** Says where this computer is now, for the phones that call. */
  void place(Reception.Place place) {
    handOver(() -> reception.place(place));
  }

  /** Takes a note that a phone left at a meeting point. */
  void take(Meeting at, byte[] note) {
    handOver(() -> reception.take(at, note, now()));
  }

  private static long now() {
    return System.nanoTime() / 1_000_000;
  }

  private void handOver(Runnable task) {
    if (closed) return;
    handed.add(task);
    selector.wakeup();
  }

  private void run() {
    try {
      while (!closed) {
        selector.select(peers.isEmpty() && !reception.isBusy() ? 0 : BEAT);
        selector.selectedKeys().clear();
        Runnable task;
        while ((task = handed.poll()) != null) task.run();
        read();
        tick();
      }
    } catch (IOException | ClosedSelectorException e) {
      if (!closed) LOG.warn("The line for phones broke", e);
    } finally {
      for (Peer peer : peers.values()) end(peer);
      peers.clear();
      reception.close();
      names.shutdown();
      phones = 0;
      closed = true;
      try {
        selector.close();
        channel.close();
      } catch (IOException e) {
        LOG.debug("The port for phones did not close", e);
      }
      changed.run();
    }
  }

  private void read() throws IOException {
    for (int i = 0; i < 256; i++) {
      packet.clear();
      InetSocketAddress from;
      try {
        from = (InetSocketAddress) channel.receive(packet);
      } catch (SocketException e) {
        continue; // Windows reports a phone that left at the next packet from anyone
      }
      if (from == null) return;
      packet.flip();
      byte[] data = new byte[packet.remaining()];
      packet.get(data);
      if (data.length == 0) continue;
      try {
        take(data, from);
      } catch (RuntimeException e) {
        // one phone's trouble must not end the line for the others
        LOG.warn("A phone said something that could not be handled", e);
        Peer peer = peers.get(from);
        if (peer != null) peer.gone = true;
      }
    }
  }

  private void take(byte[] data, InetSocketAddress from) {
    long now = now();
    Peer peer = peers.get(from);
    if (Stun.isStun(data)) {
      byte[] answer = Stun.answer(data, identity.name(), identity.password(), from);
      if (answer == null) {
        reception.server(data);
        return;
      }
      if (peer == null) {
        reception.reached(Stun.caller(data));
        if ((peer = meet(from, now)) == null) return;
      }
      peer.heard = now;
      transmit(answer, from);
    } else if (peer != null && data[0] >= 20 && data[0] < 64) {
      try {
        peer.dtls.receive(data, now);
      } catch (SSLException e) {
        LOG.info("A phone could not connect: {}", e.getMessage());
        peer.gone = true;
      }
    }
  }

  private Peer meet(InetSocketAddress from, long now) {
    if (peers.size() >= MOST) {
      Peer oldest =
          peers.values().stream()
              .min(Comparator.comparing(Peer::isKnown).thenComparing(p -> p.heard))
              .orElseThrow();
      peers.remove(oldest.address);
      end(oldest);
    }
    try {
      Peer peer = new Peer(from);
      peers.put(from, peer);
      return peer;
    } catch (SSLException e) {
      LOG.warn("No connection to a phone is possible", e);
      return null;
    }
  }

  private void tick() {
    if (peers.isEmpty() && !reception.isBusy() && phones == 0) return;
    long now = now();
    reception.tick(now);
    List<Peer> over = new ArrayList<>();
    int here = reception.phones();
    for (Peer peer : peers.values()) {
      try {
        peer.dtls.tick(now);
      } catch (SSLException e) {
        peer.gone = true;
      }
      peer.sctp.tick(now);
      if (peer.isOver(now)) over.add(peer);
      else if (peer.isKnown()) here++;
    }
    for (Peer peer : over) {
      peers.remove(peer.address);
      end(peer);
    }
    if (here != phones) {
      phones = here;
      changed.run();
    }
  }

  private static void end(Peer peer) {
    if (!peer.dtls.isClosed()) peer.sctp.abort();
    peer.gone = true;
    peer.dtls.close();
  }

  private void transmit(byte[] data, InetSocketAddress to) {
    try {
      channel.send(ByteBuffer.wrap(data), to);
    } catch (IOException e) {
      LOG.debug("A packet for a phone was not sent", e);
    }
  }

  /** Says goodbye to the phones; the port is free again when this returns. */
  @Override
  public void close() {
    closed = true;
    selector.wakeup();
    if (Thread.currentThread() == owner) return;
    try {
      owner.join(2000);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** The addresses of this computer that a phone may reach it at, the likeliest first. */
  public static List<InetAddress> addresses() {
    return LocalAddresses.find();
  }
}
