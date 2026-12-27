package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LocalAddressesTest {
  private static List<InetAddress> of(String... names) throws UnknownHostException {
    List<InetAddress> all = new ArrayList<>();
    for (String name : names) all.add(InetAddress.getByName(name));
    return all;
  }

  @Test
  void aPrivateNetworkBetweenTheDevicesIsNeverCutOff() throws UnknownHostException {
    assertEquals(
        of("192.168.1.5", "100.101.2.3", "172.17.0.1", "172.18.0.1"),
        LocalAddresses.sorted(
            of("192.168.1.5", "172.17.0.1", "172.18.0.1", "172.19.0.1", "100.101.2.3")));
    assertEquals(List.of(), LocalAddresses.sorted(List.of()));
  }

  @Test
  void theNeighboursAreTheOthersOfTheSameHome() throws UnknownHostException {
    List<InetAddress> all = LocalAddresses.neighbours(InetAddress.getByName("192.168.1.20"));
    assertEquals(253, all.size());
    assertEquals(of("192.168.1.1", "192.168.1.2"), all.subList(0, 2));
    assertEquals(InetAddress.getByName("192.168.1.254"), all.get(252));
    // nobody knocks at strangers' doors
    for (String other : List.of("81.2.69.7", "100.101.2.3", "::1")) {
      assertEquals(List.of(), LocalAddresses.neighbours(InetAddress.getByName(other)));
    }
  }
}
