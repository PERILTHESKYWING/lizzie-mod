package featurecat.lizzie.phone;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Consumer;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;

/**
 * The encryption of one phone's connection (DTLS, TLS for single packets), with this computer as
 * the server. Used by the link's own thread only.
 */
final class Dtls {
  /**
   * The longest packet taken from a phone. Browsers send up to 1225 bytes, not the 1200 agreed on.
   */
  private static final int LONGEST = 1500;

  /** An answer of the phone that is this late counts as lost during the greeting. */
  private static final long LATE = 700;

  private static final ByteBuffer NOTHING = ByteBuffer.allocate(0);

  private final SSLEngine engine;
  private final Consumer<byte[]> out;
  private final Consumer<byte[]> in;
  private long last;
  private boolean closed;

  /**
   * @param out takes the packets for the phone
   * @param in takes what the phone said
   */
  Dtls(SSLContext context, Consumer<byte[]> out, Consumer<byte[]> in) throws SSLException {
    this.engine = context.createSSLEngine();
    this.out = out;
    this.in = in;
    engine.setUseClientMode(false);
    SSLParameters parameters = engine.getSSLParameters();
    parameters.setMaximumPacketSize(LONGEST);
    engine.setSSLParameters(parameters);
    engine.beginHandshake();
  }

  boolean isClosed() {
    return closed;
  }

  /** A packet of the phone; one that makes no sense is dropped, as it may be anyone's. */
  void receive(byte[] packet, long now) throws SSLException {
    last = now;
    ByteBuffer data = ByteBuffer.wrap(packet);
    while (data.hasRemaining() && !closed) {
      SSLEngineResult result = unwrap(data);
      if (result.getStatus() == SSLEngineResult.Status.CLOSED) closed = true;
      int used = result.bytesConsumed();
      shake();
      if (used == 0) return;
    }
  }

  private SSLEngineResult unwrap(ByteBuffer data) throws SSLException {
    ByteBuffer said = ByteBuffer.allocate(engine.getSession().getApplicationBufferSize());
    SSLEngineResult result = engine.unwrap(data, said);
    if (said.position() > 0) in.accept(Arrays.copyOf(said.array(), said.position()));
    return result;
  }

  /** Goes on with the greeting until it needs the phone again. */
  private void shake() throws SSLException {
    while (!closed) {
      switch (engine.getHandshakeStatus()) {
        case NEED_TASK -> {
          Runnable task;
          while ((task = engine.getDelegatedTask()) != null) task.run();
        }
        case NEED_WRAP -> wrap(NOTHING.duplicate());
        case NEED_UNWRAP_AGAIN -> unwrap(NOTHING.duplicate());
        default -> {
          return;
        }
      }
    }
  }

  private void wrap(ByteBuffer data) throws SSLException {
    ByteBuffer packet = ByteBuffer.allocate(engine.getSession().getPacketBufferSize());
    SSLEngineResult result = engine.wrap(data, packet);
    if (packet.position() > 0) out.accept(Arrays.copyOf(packet.array(), packet.position()));
    if (result.getStatus() == SSLEngineResult.Status.CLOSED) closed = true;
  }

  void send(byte[] data) throws SSLException {
    if (!closed) wrap(ByteBuffer.wrap(data));
  }

  /** Says the last part of the greeting again when the phone has gone quiet in the middle of it. */
  void tick(long now) throws SSLException {
    if (closed || now - last < LATE) return;
    last = now;
    if (engine.getHandshakeStatus() == SSLEngineResult.HandshakeStatus.NEED_UNWRAP) {
      wrap(NOTHING.duplicate());
      shake();
    }
  }

  /** Tells the phone that this is the end. */
  void close() {
    if (closed) return;
    engine.closeOutbound();
    try {
      shake();
    } catch (SSLException e) {
      // the phone notices by itself
    }
    closed = true;
  }
}
