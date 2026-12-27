package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;

class SealTest {
  private final Seal seal = new Seal("0b".repeat(32));

  /** The phone's test (mobile/test/meeting.test.mjs) has the same letter. */
  @Test
  void bothSidesCloseALetterTheSameWay() {
    byte[] closed = seal.close(Seal.From.PHONE, Seal.nonce(Seal.From.PHONE, 258), "书房 ok");
    assertEquals(
        "a46c4f495794fb9d274d997f6a25b19f0ecc25960f15d76976", HexFormat.of().formatHex(closed));
  }

  @Test
  void onlyTheWholeLetterOfTheRightWriterOpens() {
    byte[] nonce = Seal.nonce(Seal.From.PHONE, 1);
    byte[] closed = seal.close(Seal.From.PHONE, nonce, "hello");
    assertEquals("hello", seal.open(Seal.From.PHONE, nonce, closed));
    assertNull(seal.open(Seal.From.COMPUTER, nonce, closed), "sent back to its writer");
    assertNull(seal.open(Seal.From.PHONE, Seal.nonce(Seal.From.PHONE, 2), closed));
    assertNull(new Seal("0c".repeat(32)).open(Seal.From.PHONE, nonce, closed));
    assertNull(seal.open(Seal.From.PHONE, nonce, new byte[3]));
    closed[0] ^= 1;
    assertNull(seal.open(Seal.From.PHONE, nonce, closed));
  }
}
