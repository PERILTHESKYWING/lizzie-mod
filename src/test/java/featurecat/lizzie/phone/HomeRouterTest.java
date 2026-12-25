package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class HomeRouterTest {
  private static HomeRouter find(FakeRouter router, int wait) throws IOException {
    return HomeRouter.find(FakeRouter.HOME, List.of(router.address()), wait);
  }

  @Test
  void theRouterIsFoundAndLetsThePortThroughForAnHour() throws IOException {
    try (FakeRouter router = new FakeRouter()) {
      HomeRouter found = find(router, 5000);
      assertNotNull(found);
      assertEquals("81.2.69.7", found.address().getHostAddress());
      found.open(41717);
      String asked = router.asked.get(1);
      assertTrue(asked.startsWith("/control/wan AddPortMapping "), asked);
      assertTrue(asked.contains("<NewExternalPort>41717</NewExternalPort>"), asked);
      assertTrue(asked.contains("<NewInternalPort>41717</NewInternalPort>"), asked);
      assertTrue(asked.contains("<NewProtocol>UDP</NewProtocol>"), asked);
      assertTrue(asked.contains("<NewInternalClient>127.0.0.1</NewInternalClient>"), asked);
      assertTrue(asked.contains("<NewLeaseDuration>3600</NewLeaseDuration>"), asked);
      found.close(41717);
      assertTrue(router.asked.get(2).startsWith("/control/wan DeletePortMapping "));
    }
  }

  @Test
  void aRouterThatOnlyOpensForeverIsAskedForThat() throws IOException {
    try (FakeRouter router = new FakeRouter()) {
      router.refusals.put("AddPortMapping", 725);
      find(router, 5000).open(41717);
      assertEquals(2, router.asked.size());
      assertTrue(router.asked.get(1).contains("<NewLeaseDuration>0</NewLeaseDuration>"));
    }
  }

  @Test
  void aRefusalSaysWhy() throws IOException {
    try (FakeRouter router = new FakeRouter()) {
      router.refusals.put("AddPortMapping", 718);
      HomeRouter found = find(router, 5000);
      HomeRouter.Refused refused = assertThrows(HomeRouter.Refused.class, () -> found.open(41717));
      assertEquals(718, refused.code);
    }
  }

  @Test
  void nobodyCanSendThisComputerToAnotherMachine() throws IOException {
    try (FakeRouter router = new FakeRouter()) {
      router.location = "http://192.0.2.1/root.xml";
      assertNull(find(router, 200));
      router.location = "file:///etc/hosts";
      assertNull(find(router, 200));
    }
    URI page = URI.create("http://192.168.1.1:5000/root.xml");
    InetAddress self = InetAddress.getLoopbackAddress();
    assertNull(HomeRouter.read(page, FakeRouter.description("http://192.168.1.9/control"), self));
    assertNotNull(HomeRouter.read(page, FakeRouter.description("/control"), self));
  }

  @Test
  void aDescriptionMayNotPullInFiles() {
    String xml = "<!DOCTYPE root [<!ENTITY x SYSTEM \"file:///etc/hosts\">]><root>&x;</root>";
    URI page = URI.create("http://192.168.1.1/root.xml");
    assertThrows(
        IOException.class, () -> HomeRouter.read(page, xml, InetAddress.getLoopbackAddress()));
  }

  @Test
  void onlySomeAddressesLeadHomeFromOutside() throws IOException {
    for (String open : List.of("81.2.69.7", "100.63.0.1", "100.128.0.1", "172.32.0.1")) {
      assertTrue(HomeRouter.isPublic(HomeRouter.ipv4(open)), open);
    }
    for (String shut :
        List.of(
            "0.0.0.0",
            "10.1.2.3",
            "100.64.0.1",
            "100.127.255.1",
            "127.0.0.1",
            "169.254.3.4",
            "172.16.0.1",
            "192.168.1.1",
            "224.0.0.1")) {
      assertFalse(HomeRouter.isPublic(HomeRouter.ipv4(shut)), shut);
    }
    assertNull(HomeRouter.ipv4(""));
    assertNull(HomeRouter.ipv4("router.local"));
    assertNull(HomeRouter.ipv4("300.1.1.1"));
  }
}
