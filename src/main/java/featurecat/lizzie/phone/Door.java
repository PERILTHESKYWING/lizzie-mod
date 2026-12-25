package featurecat.lizzie.phone;

import java.io.IOException;
import java.net.InetAddress;

/** The way from the internet into the home's network. */
interface Door {
  /** Lets the port's packets through to this computer for an hour; asking again adds an hour. */
  void open(int port) throws IOException;

  void close(int port) throws IOException;

  /** The address the internet knows the home by, or null when it has none. */
  InetAddress address() throws IOException;

  /** Looks for the door of the network {@code self} is part of; null when there is none. */
  @FunctionalInterface
  interface Finder {
    Door find(InetAddress self) throws IOException;
  }
}
