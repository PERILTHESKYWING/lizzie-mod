package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

class MqttTest {
  private static String hex(byte[] bytes) {
    return HexFormat.of().formatHex(bytes);
  }

  @Test
  void theWordsAreThoseOfTheStandard() {
    assertEquals("100e00044d51545404020" + "03c00026c7a", hex(Mqtt.hello("lz", 60)));
    assertEquals("8207000100026162" + "00", hex(Mqtt.listen("ab")));
    assertEquals("300600026162" + "0709", hex(Mqtt.publish("ab", new byte[] {7, 9})));
    assertEquals("c000", hex(Mqtt.stillThere()));
    // from 128 bytes on the length takes two
    assertEquals("30cc01", hex(Mqtt.publish("ab", new byte[200])).substring(0, 6));
  }

  @Test
  void packetsArePutTogetherHoweverTheyWereCut() throws IOException {
    byte[] note = new byte[300];
    note[299] = 5;
    byte[] first = Mqtt.publish("topic", note);
    byte[] both = new byte[first.length + 4];
    System.arraycopy(first, 0, both, 0, first.length);
    both[first.length] = 0x20;
    both[first.length + 1] = 2;
    for (int size : new int[] {1, 2, 7, both.length}) {
      Mqtt.Reader reader = new Mqtt.Reader();
      List<Mqtt.Packet> all = new ArrayList<>();
      for (int at = 0; at < both.length; at += size) {
        all.addAll(reader.read(ByteBuffer.wrap(both, at, Math.min(size, both.length - at))));
      }
      assertEquals(2, all.size());
      assertEquals(Mqtt.NOTE, all.get(0).kind());
      assertArrayEquals(note, all.get(0).note());
      assertTrue(all.get(1).isGranted());
    }
  }

  @Test
  void aRefusalAndNonsenseAreSeen() {
    assertFalse(new Mqtt.Packet(Mqtt.WELCOME, new byte[] {0, 5}).isGranted());
    assertFalse(new Mqtt.Packet(Mqtt.LISTENING, new byte[] {0, 1, (byte) 0x80}).isGranted());
    assertNull(new Mqtt.Packet(Mqtt.NOTE, new byte[] {0, 9, 1}).note());
    byte[] endless = {0x30, -1, -1, -1, -1, 1};
    assertThrows(IOException.class, () -> new Mqtt.Reader().read(ByteBuffer.wrap(endless)));
    byte[] huge = {0x30, -1, -1, 127};
    assertThrows(IOException.class, () -> new Mqtt.Reader().read(ByteBuffer.wrap(huge)));
  }
}
