package featurecat.lizzie.phone;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import org.json.JSONObject;

/** A phone's browser against the real line: it knocks, checks the certificate, and talks. */
final class FakePhone implements AutoCloseable {
  private static final ByteBuffer NOTHING = ByteBuffer.allocate(0);

  private final DatagramSocket socket = new DatagramSocket(0, InetAddress.getLoopbackAddress());
  private final InetSocketAddress home;
  private final PhoneIdentity identity;
  private final SSLEngine dtls;
  final SctpPhone sctp = new SctpPhone(this::encrypt);

  FakePhone(PhoneIdentity identity, int port) throws Exception {
    this.identity = identity;
    this.home = new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
    SSLContext context = SSLContext.getInstance("DTLS");
    context.init(null, new TrustManager[] {new Pinned(identity.fingerprint())}, null);
    dtls = context.createSSLEngine();
    dtls.setUseClientMode(true);
    SSLParameters parameters = dtls.getSSLParameters();
    parameters.setMaximumPacketSize(1200);
    dtls.setSSLParameters(parameters);
  }

  /** The certificate is the one in the code, or the phone hangs up. */
  private static final class Pinned extends X509ExtendedTrustManager {
    private final byte[] fingerprint;

    Pinned(byte[] fingerprint) {
      this.fingerprint = fingerprint;
    }

    private void check(X509Certificate[] chain) {
      try {
        byte[] shown = MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
        if (!Arrays.equals(shown, fingerprint)) throw new AssertionError("another computer");
      } catch (java.security.GeneralSecurityException e) {
        throw new AssertionError(e);
      }
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine) {
      check(chain);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String type) {
      check(chain);
    }

    @Override
    public void checkServerTrusted(X509Certificate[] chain, String type, java.net.Socket socket) {
      check(chain);
    }

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String type) {}

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine) {}

    @Override
    public void checkClientTrusted(X509Certificate[] chain, String type, java.net.Socket socket) {}

    @Override
    public X509Certificate[] getAcceptedIssuers() {
      return new X509Certificate[0];
    }
  }

  private void put(byte[] data) {
    try {
      socket.send(new DatagramPacket(data, data.length, home));
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** The next packet, or null when none comes in {@code wait} milliseconds. */
  private byte[] get(int wait) throws IOException {
    DatagramPacket packet = new DatagramPacket(new byte[4096], 4096);
    socket.setSoTimeout(wait);
    try {
      socket.receive(packet);
    } catch (SocketTimeoutException e) {
      return null;
    }
    return Arrays.copyOf(packet.getData(), packet.getLength());
  }

  /** Where the computer finds this phone. */
  int port() {
    return socket.getLocalPort();
  }

  /** Waits for the computer to knock here, signed with this phone's name and password. */
  boolean isCalled(String name, String password, int wait) throws IOException {
    byte[] knock = get(wait);
    return knock != null && Stun.answer(knock, name, password, home) != null;
  }

  /** A signed knock; true when somebody opened within {@code wait} milliseconds. */
  boolean knock(String password, int wait) throws IOException {
    put(request(identity.name(), password));
    byte[] answer = get(wait);
    // the computer may be knocking here at the same time
    while (answer != null && ByteBuffer.wrap(answer).getShort(0) == 1) answer = get(wait);
    return answer != null && ByteBuffer.wrap(answer).getShort(0) == 0x0101;
  }

  static byte[] request(String name, String password) {
    byte[] user = (name + ":phone").getBytes(StandardCharsets.UTF_8);
    int padded = user.length + 3 & ~3;
    ByteBuffer out = ByteBuffer.allocate(20 + 4 + padded + 24);
    out.putShort((short) 1).putShort((short) (4 + padded + 24)).putInt(0x2112A442);
    out.put("transaction!".getBytes(StandardCharsets.US_ASCII));
    out.putShort((short) 6).putShort((short) user.length).put(user).position(24 + padded);
    byte[] signature = Stun.sign(Arrays.copyOf(out.array(), out.position()), password);
    out.putShort((short) 8).putShort((short) 20).put(signature);
    return out.array();
  }

  /** Knocks, then goes through both greetings. */
  void connect() throws IOException {
    if (!knock(identity.password(), 5000)) throw new AssertionError("nobody opened");
    dtls.beginHandshake();
    shake();
    until(() -> dtls.getHandshakeStatus() == HandshakeStatus.NOT_HANDSHAKING);
    sctp.tick();
    until(() -> sctp.open);
  }

  private void shake() throws SSLException {
    while (true) {
      switch (dtls.getHandshakeStatus()) {
        case NEED_TASK -> dtls.getDelegatedTask().run();
        case NEED_WRAP -> wrap(NOTHING.duplicate());
        case NEED_UNWRAP_AGAIN -> unwrap(NOTHING.duplicate());
        default -> {
          return;
        }
      }
    }
  }

  private void wrap(ByteBuffer data) throws SSLException {
    ByteBuffer packet = ByteBuffer.allocate(dtls.getSession().getPacketBufferSize());
    dtls.wrap(data, packet);
    if (packet.position() > 0) put(Arrays.copyOf(packet.array(), packet.position()));
  }

  private int unwrap(ByteBuffer data) throws SSLException {
    ByteBuffer said = ByteBuffer.allocate(dtls.getSession().getApplicationBufferSize());
    int used = dtls.unwrap(data, said).bytesConsumed();
    if (said.position() > 0) sctp.receive(Arrays.copyOf(said.array(), said.position()));
    return used;
  }

  private void encrypt(byte[] packet) {
    try {
      wrap(ByteBuffer.wrap(packet));
    } catch (SSLException e) {
      throw new AssertionError(e);
    }
  }

  /** Listens until {@code done}, and fails when that takes longer than 20 seconds. */
  void until(BooleanSupplier done) throws IOException {
    long end = System.nanoTime() + 20_000_000_000L;
    while (!done.getAsBoolean()) {
      if (System.nanoTime() > end) throw new AssertionError("waited in vain");
      byte[] packet = get(200);
      if (packet == null) {
        if (dtls.getHandshakeStatus() == HandshakeStatus.NOT_HANDSHAKING) sctp.tick();
        continue;
      }
      if ((packet[0] & 0xC0) == 0 && packet[0] < 4) continue;
      ByteBuffer data = ByteBuffer.wrap(packet);
      while (data.hasRemaining() && unwrap(data) > 0) shake();
      shake();
    }
  }

  void say(JSONObject question) {
    sctp.send(question.toString());
  }

  /** Asks and waits for the answer with the same number. */
  JSONObject ask(JSONObject question) throws IOException {
    int before = sctp.heard.size();
    say(question);
    until(() -> sctp.heard.size() > before);
    return new JSONObject(sctp.heard.get(before));
  }

  @Override
  public void close() {
    socket.close();
  }
}
