package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where this computer is on the networks it is part of. */
final class LocalAddresses {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** More only make the code on the screen harder to read. */
  private static final int MOST = 4;

  private LocalAddresses() {}

  /**
   * The address towards the internet first, then those of other networks (a private one between the
   * user's devices, such as Tailscale's, is one of them).
   */
  static List<InetAddress> find() {
    List<InetAddress> all = new ArrayList<>();
    outward(all);
    try {
      for (NetworkInterface card : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!card.isUp() || card.isLoopback()) continue;
        for (InetAddress address : Collections.list(card.getInetAddresses())) {
          boolean usable = address instanceof Inet4Address && !address.isLinkLocalAddress();
          if (usable && !all.contains(address)) all.add(address);
        }
      }
    } catch (SocketException e) {
      LOG.warn("The network cards of this computer cannot be listed", e);
    }
    return sorted(all);
  }

  /** Those of a private network between the user's devices come right after the first. */
  static List<InetAddress> sorted(List<InetAddress> all) {
    if (all.isEmpty()) return List.of();
    List<InetAddress> known = new ArrayList<>(all.subList(0, 1));
    List<InetAddress> others = all.subList(1, all.size());
    others.stream().filter(LocalAddresses::isTailnet).forEach(known::add);
    others.stream().filter(address -> !isTailnet(address)).forEach(known::add);
    return List.copyOf(known.subList(0, Math.min(MOST, known.size())));
  }

  /**
   * True for an address Tailscale gives a device: from the range that otherwise only providers use
   * between themselves and a router.
   */
  static boolean isTailnet(InetAddress address) {
    byte[] b = address.getAddress();
    return b.length == 4 && b[0] == 100 && (b[1] & 0xC0) == 64;
  }

  /** The others that may be on the same home network: those that differ in the last number only. */
  static List<InetAddress> neighbours(InetAddress own) {
    if (!(own instanceof Inet4Address) || !own.isSiteLocalAddress()) return List.of();
    List<InetAddress> all = new ArrayList<>();
    byte[] bytes = own.getAddress();
    for (int last = 1; last < 255; last++) {
      if (last == (own.getAddress()[3] & 0xFF)) continue;
      bytes[3] = (byte) last;
      try {
        all.add(InetAddress.getByAddress(bytes));
      } catch (UnknownHostException e) {
        throw new IllegalStateException(e);
      }
    }
    return all;
  }

  /** Choosing a way to an address sends nothing. */
  private static void outward(List<InetAddress> all) {
    try (DatagramSocket socket = new DatagramSocket()) {
      socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[] {8, 8, 8, 8}), 53));
      InetAddress own = socket.getLocalAddress();
      if (own instanceof Inet4Address && !own.isAnyLocalAddress() && !own.isLoopbackAddress()) {
        all.add(own);
      }
    } catch (IOException | java.io.UncheckedIOException e) {
      LOG.debug("This computer has no way to the internet", e);
    }
  }
}
