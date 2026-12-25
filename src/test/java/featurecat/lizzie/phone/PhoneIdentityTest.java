package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhoneIdentityTest {
  @Test
  void theCodeSaysWhereThisComputerIsAndHowToKnowIt() throws Exception {
    PhoneIdentity identity = PhoneIdentity.create();
    String code =
        identity.code(
            41717,
            List.of(
                InetAddress.getByName("192.168.1.20"),
                InetAddress.getByName("::1"), // left out: the code has room for the short ones
                InetAddress.getByName("81.2.69.7")),
            "\u4e66\u623f");
    byte[] bytes = Base64.getUrlDecoder().decode(code);
    ByteBuffer in = ByteBuffer.wrap(bytes);
    assertEquals(1, in.get());
    assertEquals(41717, in.getShort() & 0xFFFF);
    byte[] fingerprint = new byte[32];
    in.get(fingerprint);
    assertArrayEquals(identity.fingerprint(), fingerprint);
    in.position(in.position() + 16);
    assertEquals(2, in.get());
    byte[] addresses = new byte[8];
    in.get(addresses);
    assertArrayEquals(new byte[] {(byte) 192, (byte) 168, 1, 20, 81, 2, 69, 7}, addresses);
    byte[] name = Arrays.copyOfRange(bytes, in.position(), bytes.length);
    assertEquals("\u4e66\u623f", new String(name, StandardCharsets.UTF_8));
  }

  @Test
  void aSavedIdentityIsTheSameOneAgain() throws Exception {
    PhoneIdentity identity = PhoneIdentity.create();
    PhoneIdentity again = PhoneIdentity.load(identity.save());
    assertEquals(identity.code(1, List.of(), "a"), again.code(1, List.of(), "a"));
    assertEquals(identity.password(), again.password());
    assertEquals(identity.key(), again.key());
    again.context();
    assertNotEquals(identity.key(), PhoneIdentity.create().key());
  }

  @Test
  void somethingElseIsNoIdentity() {
    for (String broken : List.of("", "a.b", "a.b.c", "AAAA.AAAA.AAAA", "!.!.!")) {
      assertThrows(GeneralSecurityException.class, () -> PhoneIdentity.load(broken), broken);
    }
  }
}
