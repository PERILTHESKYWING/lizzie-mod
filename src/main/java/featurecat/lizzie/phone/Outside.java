package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * How this computer's port looks from the internet: a public server says where a packet came from
 * (STUN). A phone that is not at home sends its first packet there. Lives on the link's thread.
 */
final class Outside {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  static final List<String> SERVERS =
      List.of("stun.l.google.com:19302", "stun.cloudflare.com:3478");

  /** Routers forget a way out that is not used within a minute or so. */
  private static final long FRESH = 30_000;

  private final List<String> servers;
  private final PhoneLink.Post post;
  private final Executor names;
  private final Random random;
  private final Runnable found;
  private final byte[] transaction = new byte[Stun.TRANSACTION];
  private final Set<InetSocketAddress> seen = new LinkedHashSet<>();
  private boolean asked;
  private long at;

  /**
   * @param names where names are looked up, which takes a while
   * @param found called when {@link #seen} has grown
   */
  Outside(
      List<String> servers, PhoneLink.Post post, Executor names, Random random, Runnable found) {
    this.servers = servers;
    this.post = post;
    this.names = names;
    this.random = random;
    this.found = found;
  }

  /** What the servers said last. */
  Set<InetSocketAddress> seen() {
    return seen;
  }

  /** Asks, unless that was just done. */
  void look(long now) {
    if (asked && now - at < FRESH) return;
    asked = true;
    at = now;
    seen.clear();
    random.nextBytes(transaction);
    byte[] question = Stun.question(transaction);
    for (String server : servers) names.execute(() -> ask(server, question));
  }

  private void ask(String server, byte[] question) {
    int colon = server.lastIndexOf(':');
    int port = Integer.parseInt(server.substring(colon + 1));
    try {
      for (InetAddress address : InetAddress.getAllByName(server.substring(0, colon))) {
        InetSocketAddress to = new InetSocketAddress(address, port);
        post.handOver(() -> post.transmit(question, to));
      }
    } catch (IOException e) {
      LOG.debug("{} is not found", server, e);
    }
  }

  /** Takes a server's answer. */
  void take(byte[] data) {
    InetSocketAddress address = Stun.seen(data, transaction);
    if (address != null && seen.add(address)) found.run();
  }
}
