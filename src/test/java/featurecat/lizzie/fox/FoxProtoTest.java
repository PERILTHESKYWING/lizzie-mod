package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/** Malformed protobuf input must fail with an exception the watcher catches, never hang. */
class FoxProtoTest {
  private static FoxProto.Reader reader(String hex) {
    return new FoxProto.Reader(HexFormat.of().parseHex(hex));
  }

  private static void skipAll(FoxProto.Reader r) {
    while (r.next()) r.skip();
  }

  @Test
  void negativeSkippedLengthIsRejectedInsteadOfLoopingForever() {
    // Field 15 (bytes) whose length is -6: skipping it used to jump back to its own tag.
    FoxProto.Reader r = reader("7afaffffff0f");
    assertTimeoutPreemptively(
        Duration.ofSeconds(10),
        () -> assertThrows(IllegalArgumentException.class, () -> skipAll(r)));
  }

  @Test
  void hugeSkippedLengthIsRejected() {
    // Length 0x7FFFFFFF after a few bytes overflowed the position to a negative index.
    FoxProto.Reader r = reader("0801" + "0801" + "7affffffff07" + "00");
    assertThrows(IllegalArgumentException.class, () -> skipAll(r));
  }

  @Test
  void hugeBytesLengthIsRejectedWithoutAllocating() {
    StringBuilder hex = new StringBuilder();
    for (int i = 0; i < 12; i++) hex.append("0801");
    hex.append("0af0ffffff07"); // field 1, bytes, length 0x7FFFFFF0
    FoxProto.Reader r = reader(hex.toString());
    for (int i = 0; i < 12; i++) {
      r.next();
      r.skip();
    }
    r.next();
    assertThrows(IllegalArgumentException.class, r::bytes);
  }

  @Test
  void wellFormedFieldsStillDecode() {
    FoxProto.Reader r =
        new FoxProto.Reader(
            new FoxProto.Writer().varint(1, -1).string(2, "黑").varint(3, 1L << 40).toByteArray());
    r.next();
    assertEquals(-1, r.int32());
    r.next();
    assertEquals("黑", r.string());
    r.next();
    assertEquals(1L << 40, r.varint());
  }
}
